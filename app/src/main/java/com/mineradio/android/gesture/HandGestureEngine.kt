package com.mineradio.android.gesture

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Front camera + MediaPipe Hands → [HandGestureSnapshot] for the stage.
 * Portrait-first: front lens, throttled analysis, no full-screen preview UI.
 */
object HandGestureEngine {
    private const val TAG = "HandGesture"
    private const val MODEL = "hand_landmarker.task"

    private val latest = AtomicReference(HandGestureSnapshot.OFF)
    private val running = AtomicBoolean(false)
    private val analyzeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "hand-gesture-analyze").apply { isDaemon = true }
    }

    @Volatile private var landmarker: HandLandmarker? = null
    @Volatile private var cameraProvider: ProcessCameraProvider? = null
    @Volatile private var boundOwner: LifecycleOwner? = null
    @Volatile private var frameIndex = 0L
    private var smoothX = 0.5f
    private var smoothY = 0.5f
    private var smoothOpen = 0f
    private var smoothPinch = 0f
    private var lostFrames = 0
    private var lastTs = 0L

    fun snapshot(): HandGestureSnapshot = latest.get()

    fun isRunning(): Boolean = running.get()

    fun start(context: Context, lifecycleOwner: LifecycleOwner) {
        if (running.getAndSet(true)) {
            if (boundOwner !== lifecycleOwner) {
                stopCameraOnly()
                boundOwner = lifecycleOwner
                bindCamera(context.applicationContext, lifecycleOwner)
            }
            return
        }
        boundOwner = lifecycleOwner
        val app = context.applicationContext
        analyzeExecutor.execute {
            try {
                ensureLandmarker(app)
                ContextCompat.getMainExecutor(app).execute {
                    if (!running.get()) return@execute
                    bindCamera(app, lifecycleOwner)
                }
                latest.set(
                    HandGestureSnapshot(
                        active = true,
                        label = "将手移入镜头",
                        tracking = false,
                    ),
                )
            } catch (t: Throwable) {
                Log.e(TAG, "start failed", t)
                running.set(false)
                latest.set(HandGestureSnapshot(label = "手势启动失败"))
            }
        }
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        stopCameraOnly()
        try {
            landmarker?.close()
        } catch (_: Exception) {
        }
        landmarker = null
        cameraProvider = null
        boundOwner = null
        frameIndex = 0L
        lostFrames = 0
        latest.set(HandGestureSnapshot.OFF)
    }

    private fun stopCameraOnly() {
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
        }
    }

    private fun ensureLandmarker(context: Context) {
        if (landmarker != null) return
        fun build(delegate: Delegate): HandLandmarker {
            val base = BaseOptions.builder()
                .setModelAssetPath(MODEL)
                .setDelegate(delegate)
                .build()
            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(base)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(1)
                .setMinHandDetectionConfidence(0.45f)
                .setMinHandPresenceConfidence(0.45f)
                .setMinTrackingConfidence(0.45f)
                .setResultListener { result, _ -> onResult(result) }
                .setErrorListener { e -> Log.w(TAG, "landmarker: ${e.message}") }
                .build()
            return HandLandmarker.createFromOptions(context, options)
        }
        landmarker = try {
            build(Delegate.GPU)
        } catch (t: Throwable) {
            Log.w(TAG, "GPU delegate failed, using CPU", t)
            build(Delegate.CPU)
        }
    }

    private fun bindCamera(context: Context, owner: LifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!running.get()) return@addListener
            try {
                val provider = future.get()
                cameraProvider = provider
                provider.unbindAll()
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setTargetResolution(android.util.Size(320, 480))
                    .build()
                analysis.setAnalyzer(analyzeExecutor) { image -> analyzeFrame(image) }
                provider.bindToLifecycle(
                    owner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    analysis,
                )
                Log.i(TAG, "front camera bound (portrait gesture)")
            } catch (t: Throwable) {
                Log.e(TAG, "bindCamera failed", t)
                latest.set(HandGestureSnapshot(active = true, label = "无法打开前置摄像头"))
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun analyzeFrame(image: ImageProxy) {
        val marker = landmarker
        if (!running.get() || marker == null) {
            image.close()
            return
        }
        frameIndex++
        // ~12–15 fps analysis — enough for lattice coupling, saves heat/battery.
        if (frameIndex % 2L != 0L) {
            image.close()
            return
        }
        try {
            val bitmap = imageProxyToBitmap(image) ?: return
            val mpImage: MPImage = BitmapImageBuilder(bitmap).build()
            var ts = System.currentTimeMillis()
            if (ts <= lastTs) ts = lastTs + 1
            lastTs = ts
            marker.detectAsync(mpImage, ts)
        } catch (t: Throwable) {
            Log.w(TAG, "analyzeFrame", t)
        } finally {
            image.close()
        }
    }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
        return try {
            val plane = image.planes[0]
            val buffer: ByteBuffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val width = image.width
            val height = image.height
            val rowPadding = rowStride - pixelStride * width
            val bitmap = if (rowPadding == 0) {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                    buffer.rewind()
                    it.copyPixelsFromBuffer(buffer)
                }
            } else {
                // Strided rows: pack tightly.
                val src = ByteArray(buffer.remaining())
                buffer.get(src)
                val packed = IntArray(width * height)
                var offset = 0
                var i = 0
                for (y in 0 until height) {
                    var x = 0
                    while (x < width) {
                        // CameraX OUTPUT_IMAGE_FORMAT_RGBA_8888 is R,G,B,A.
                        val r = src[offset].toInt() and 0xFF
                        val g = src[offset + 1].toInt() and 0xFF
                        val b = src[offset + 2].toInt() and 0xFF
                        val a = src[offset + 3].toInt() and 0xFF
                        packed[i++] = (a shl 24) or (r shl 16) or (g shl 8) or b
                        offset += pixelStride
                        x++
                    }
                    offset += rowPadding
                }
                Bitmap.createBitmap(packed, width, height, Bitmap.Config.ARGB_8888)
            }
            // Apply rotation so landmarks match upright portrait.
            val rotation = image.imageInfo.rotationDegrees
            if (rotation == 0) bitmap else {
                val m = android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true).also {
                    if (it !== bitmap) bitmap.recycle()
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "imageProxyToBitmap", t)
            null
        }
    }

    private fun onResult(result: HandLandmarkerResult) {
        val hands = result.landmarks()
        if (hands.isNullOrEmpty() || hands[0].isEmpty()) {
            lostFrames++
            if (lostFrames > 2) {
                smoothOpen *= 0.78f
                smoothPinch *= 0.78f
                latest.set(
                    HandGestureSnapshot(
                        active = true,
                        palmX = smoothX,
                        palmY = smoothY,
                        open = smoothOpen,
                        pinch = smoothPinch,
                        label = "寻找手势…",
                        tracking = false,
                    ),
                )
            }
            return
        }
        lostFrames = 0
        val lm = hands[0]
        // MediaPipe: x right, y down. Front cam UX: mirror X so hand left → stage left.
        fun lx(i: Int) = 1f - lm[i].x()
        fun ly(i: Int) = lm[i].y()

        val xs = FloatArray(21) { lx(it) }
        val ys = FloatArray(21) { ly(it) }
        val metrics = HandGestureMath.evaluate(xs, ys)

        // Fast enough to preserve a short gesture, while the render loop fills gaps between detections.
        smoothX += (metrics.palmX - smoothX) * 0.52f
        smoothY += (metrics.palmY - smoothY) * 0.52f
        smoothOpen += (metrics.open - smoothOpen) * 0.56f
        smoothPinch += (metrics.pinch - smoothPinch) * 0.56f

        val label = when {
            smoothPinch > 0.64f -> "捏合 · 旋转点阵"
            smoothOpen < 0.42f -> "握拳 · 收束点阵"
            smoothOpen > 0.58f -> "手掌 · 推开点阵"
            else -> "手势跟踪中"
        }

        latest.set(
            HandGestureSnapshot(
                active = true,
                palmX = smoothX.coerceIn(0f, 1f),
                palmY = smoothY.coerceIn(0f, 1f),
                open = smoothOpen.coerceIn(0f, 1f),
                pinch = smoothPinch.coerceIn(0f, 1f),
                label = label,
                tracking = true,
            ),
        )
    }
}
