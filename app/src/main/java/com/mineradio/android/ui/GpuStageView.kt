package com.mineradio.android.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.opengl.EGL14
import android.opengl.GLES20 as GL
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.util.Log
import android.view.Choreographer
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.mineradio.android.data.RhythmMode
import com.mineradio.android.data.VisualPalette
import com.mineradio.android.player.AudioBeatAnalyzer
import com.mineradio.android.player.BeatSnapshot
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

internal const val COVER_SIDE = 128

/** The compositor scales this opaque square. No fullscreen framebuffer or depth attachment. */
internal class GpuStageView(context: Context) :
    GLSurfaceView(context), Choreographer.FrameCallback, LifecycleEventObserver {
    var hostLifecycle: Lifecycle? = null
    var onFallback: () -> Unit = {}
    private val controller = GpuStageController()
    private val clock = Choreographer.getInstance()
    private var resumed = false
    private var failed = false
    private var playing = false
    private var anchorUs = 0L
    private var anchorNs = 0L
    private var speed = 1f
    private val stage = StageRenderer {
        post {
            if (isAttachedToWindow && !failed) {
                failed = true
                schedule()
                onFallback()
            }
        }
    }

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        holder.setFormat(PixelFormat.RGBX_8888)
        holder.setFixedSize(384, 384)
        preserveEGLContextOnPause = false
        setRenderer(stage)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun bind(
        token: Long,
        cover: Bitmap?,
        palette: VisualPalette,
        mode: RhythmMode,
        playing: Boolean,
        positionUs: Long,
        positionAnchorNs: Long,
        playbackSpeed: Float,
    ) {
        this.playing = playing
        anchorUs = positionUs
        anchorNs = positionAnchorNs
        speed = playbackSpeed
        val old = stage.scene
        val changed = old.token != token || old.cover !== cover || old.palette != palette || old.mode != mode
        if (changed) stage.scene = Scene(token, cover, palette, mode)
        schedule(changed)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        hostLifecycle?.addObserver(this)
        schedule(true)
    }

    override fun onDetachedFromWindow() {
        hostLifecycle?.removeObserver(this)
        pauseStage()
        stage.scene = Scene()
        super.onDetachedFromWindow()
    }

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        when (event) {
            Lifecycle.Event.ON_RESUME -> {
                onResume()
                resumed = true
                schedule(true)
            }
            Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_DESTROY -> pauseStage()
            else -> Unit
        }
    }

    private fun pauseStage() {
        if (!resumed) return
        resumed = false
        schedule()
        queueEvent { stage.release() }
        onPause()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        schedule(visibility == VISIBLE)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (isAttachedToWindow) schedule(visibility == VISIBLE)
    }

    private fun schedule(dirty: Boolean = false) {
        val visible = resumed && !failed && isAttachedToWindow && isShown && windowVisibility == VISIBLE
        val action = controller.update(visible, playing, stage.scene.mode)
        when (action) {
            GpuStageController.Action.START -> {
                AudioBeatAnalyzer.shared.setAnalysisEnabled(true)
                clock.postFrameCallback(this)
            }
            GpuStageController.Action.STOP, GpuStageController.Action.STILL -> {
                clock.removeFrameCallback(this)
                AudioBeatAnalyzer.shared.setAnalysisEnabled(false)
                stage.positionUs = -1L
                if (action == GpuStageController.Action.STILL) requestRender()
            }
            GpuStageController.Action.NONE -> if (dirty && visible && !controller.running) requestRender()
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!controller.running) return
        if (controller.frameDue(frameTimeNanos)) {
            stage.positionUs = stagePositionUs(anchorUs, anchorNs, speed, frameTimeNanos)
            requestRender()
        }
        clock.postFrameCallback(this)
    }
}

// Only immutable scene changes cross threads. During playback a single volatile clock value changes.
private data class Scene(
    val token: Long = -1L,
    val cover: Bitmap? = null,
    val palette: VisualPalette = VisualPalette(),
    val mode: RhythmMode = RhythmMode.OFF,
)

private class StageRenderer(private val onFailure: () -> Unit) : GLSurfaceView.Renderer {
    @Volatile var scene = Scene()
    @Volatile var positionUs = -1L
    private val beat = BeatSnapshot()
    private val quad = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        // Invert V once for Android bitmap rows.
        put(floatArrayOf(-1f, -1f, 0f, 1f, 1f, -1f, 1f, 1f, -1f, 1f, 0f, 0f, 1f, 1f, 1f, 0f))
        position(0)
    }
    private val texture = IntArray(1)
    private val status = IntArray(1)
    private var uploadedToken = -1L
    private var program = 0
    private var hasCover = 0
    private var primary = 0
    private var secondary = 0
    private var glow = 0
    private var pulse = 0
    private var bass = 0
    private var energy = 0
    private var gain = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // Previous handles belong to a lost EGL context and must never be reused.
        program = 0
        texture[0] = 0
        uploadedToken = -1L
        try {
            program = GL.glCreateProgram()
            check(program != 0)
            attach(GL.GL_VERTEX_SHADER, StageShaders.VERTEX)
            attach(GL.GL_FRAGMENT_SHADER, StageShaders.FRAGMENT)
            GL.glBindAttribLocation(program, 0, "aPosition")
            GL.glBindAttribLocation(program, 1, "aUv")
            GL.glLinkProgram(program)
            GL.glGetProgramiv(program, GL.GL_LINK_STATUS, status, 0)
            check(status[0] != 0) { GL.glGetProgramInfoLog(program) }
            GL.glUseProgram(program)
            hasCover = uniform("uHasCover")
            primary = uniform("uPrimary")
            secondary = uniform("uSecondary")
            glow = uniform("uGlow")
            pulse = uniform("uPulse")
            bass = uniform("uBass")
            energy = uniform("uEnergy")
            gain = uniform("uRhythmGain")
            GL.glUniform1i(uniform("uCover"), 0)
            GL.glActiveTexture(GL.GL_TEXTURE0)
            GL.glGenTextures(1, texture, 0)
            GL.glBindTexture(GL.GL_TEXTURE_2D, texture[0])
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MIN_FILTER, GL.GL_LINEAR)
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MAG_FILTER, GL.GL_LINEAR)
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_WRAP_S, GL.GL_CLAMP_TO_EDGE)
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_WRAP_T, GL.GL_CLAMP_TO_EDGE)
            GL.glTexImage2D(
                GL.GL_TEXTURE_2D, 0, GL.GL_RGBA, COVER_SIDE, COVER_SIDE, 0, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, null,
            )
            for (index in 0..1) {
                quad.position(index * 2)
                GL.glEnableVertexAttribArray(index)
                GL.glVertexAttribPointer(index, 2, GL.GL_FLOAT, false, 16, quad)
            }
            check(GL.glGetError() == GL.GL_NO_ERROR)
        } catch (failure: RuntimeException) {
            Log.w("GpuStage", "Stage initialization failed", failure)
            release()
            onFailure()
        }
    }

    private fun attach(type: Int, source: String) {
        val shader = GL.glCreateShader(type)
        check(shader != 0)
        try {
            GL.glShaderSource(shader, source)
            GL.glCompileShader(shader)
            GL.glGetShaderiv(shader, GL.GL_COMPILE_STATUS, status, 0)
            check(status[0] != 0) { GL.glGetShaderInfoLog(shader) }
            GL.glAttachShader(program, shader)
        } finally {
            GL.glDeleteShader(shader)
        }
    }

    private fun uniform(name: String) = GL.glGetUniformLocation(program, name).also { check(it >= 0) { name } }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GL.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (program == 0) return
        val current = scene
        val bitmap = current.cover
        if (bitmap != null && current.token != uploadedToken) {
            try {
                GLUtils.texSubImage2D(GL.GL_TEXTURE_2D, 0, 0, 0, bitmap)
                check(GL.glGetError() == GL.GL_NO_ERROR)
                uploadedToken = current.token
            } catch (failure: RuntimeException) {
                Log.w("GpuStage", "Artwork upload failed", failure)
                release()
                onFailure()
                return
            }
        }
        val position = positionUs
        if (position >= 0 && current.mode != RhythmMode.OFF) {
            AudioBeatAnalyzer.shared.sampleInto(position, beat)
        } else {
            beat.clear()
        }
        GL.glUniform1f(hasCover, if (bitmap == null) 0f else 1f)
        GL.glUniform1f(pulse, beat.pulse)
        GL.glUniform1f(bass, beat.bass)
        GL.glUniform1f(energy, beat.energy)
        GL.glUniform1f(gain, current.mode.gain)
        color(primary, current.palette.primary)
        color(secondary, current.palette.secondary)
        color(glow, current.palette.glow)
        GL.glDrawArrays(GL.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun color(location: Int, argb: Long) {
        GL.glUniform3f(location, ((argb shr 16) and 255) / 255f, ((argb shr 8) and 255) / 255f, (argb and 255) / 255f)
    }

    fun release() {
        if (EGL14.eglGetCurrentContext() != EGL14.EGL_NO_CONTEXT) {
            if (texture[0] != 0) GL.glDeleteTextures(1, texture, 0)
            if (program != 0) {
                GL.glUseProgram(0)
                GL.glDeleteProgram(program)
            }
        }
        texture[0] = 0
        program = 0
        uploadedToken = -1L
    }
}
