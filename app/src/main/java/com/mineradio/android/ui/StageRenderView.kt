package com.mineradio.android.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.Choreographer
import android.view.View
import com.mineradio.android.data.VisualFxSettings
import com.mineradio.android.data.VisualPreset
import com.mineradio.android.data.VisualQuality
import com.mineradio.android.gesture.HandGestureEngine
import com.mineradio.android.gesture.HandGestureSnapshot
import com.mineradio.android.player.AudioBeatAnalyzer
import com.mineradio.android.player.BeatDrive
import com.mineradio.android.player.BeatMapHub
import com.mineradio.android.player.PlayerHolder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Full-screen stage rasterizer outside Compose recomposition.
 * Draws on the Choreographer clock and samples beat live each frame so UI state
 * copies at 10 Hz cannot drag the lattice below 60 fps.
 */
class StageRenderView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs), Choreographer.FrameCallback {

    private val choreographer = Choreographer.getInstance()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val blitPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val softDotPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        isAntiAlias = false
        isFilterBitmap = true
    }
    private val clipPath = Path()
    private val softDotRect = RectF()
    /** Soft LED sprite matching Win `makeDotTexture()` (radial white glow, not hard discs). */
    private val softDotSprite: Bitmap = makeSoftDotTexture(40)

    private var running = false
    private var timeSec = 0f
    private var lastFrameNs = 0L

    // Smoothed drive — analyzer samples are coarser than the display clock.
    private var beat = 0f
    private var bass = 0f
    private var energy = 0f

    private var fx: VisualFxSettings = VisualFxSettings.DEFAULT
    private var primary = Color.WHITE
    private var secondary = 0xFF8FE9FF.toInt()
    private var highlight = 0xFFFFF0B8.toInt()
    private var glow = 0xFF9CFFDF.toInt()
    private var lyricProgress = 0f
    private var playbackTimeSec = 0f
    private var playing = false
    private var intensity = 0.85f

    private var field: CoverDotField? = null
    private var coverKey: String? = null
    private var gridUsed = 0

    // Low-res lattice buffer — GPU scales up; CPU draws far fewer pixels of overdraw.
    private var latticeBmp: Bitmap? = null
    private var latticeCanvas: Canvas? = null
    private var latticeSide = 0

    private var particleSeeds: FloatArray = FloatArray(0)
    private var particleLanes: FloatArray = FloatArray(0)
    private var particleDepths: FloatArray = FloatArray(0)
    private var particleSizes: FloatArray = FloatArray(0)

    // Smoothed hand gesture drive (local push/gather — not permanent center hole).
    private var handX = 0.5f
    private var handY = 0.5f
    private var handOpen = 0f
    private var handPinch = 0f
    private var handTracking = false
    private var handPresence = 0f
    private var handRot = 0f
    private var frameDeltaSec = 1f / 60f

    fun bind(
        coverBitmap: Bitmap?,
        coverUrl: String?,
        settings: VisualFxSettings,
        primaryArgb: Long,
        secondaryArgb: Long,
        highlightArgb: Long,
        glowArgb: Long,
        lyricProgress: Float,
        playbackTimeSec: Float,
        playing: Boolean,
    ) {
        fx = settings
        intensity = settings.clampedIntensity
        primary = (primaryArgb and 0xFFFFFFFFL).toInt()
        secondary = (secondaryArgb and 0xFFFFFFFFL).toInt()
        highlight = (highlightArgb and 0xFFFFFFFFL).toInt()
        glow = (glowArgb and 0xFFFFFFFFL).toInt()
        this.lyricProgress = lyricProgress.coerceIn(0f, 1f)
        this.playbackTimeSec = playbackTimeSec
        this.playing = playing
        ensureParticles(settings)
        val key = "${coverUrl.orEmpty()}|${settings.quality.coverGrid}"
        if (key != coverKey || field == null) {
            coverKey = key
            field = coverBitmap?.let { sampleCoverDots(it, settings.quality.coverGrid) }
            gridUsed = settings.quality.coverGrid
        }
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startFrames()
    }

    override fun onDetachedFromWindow() {
        stopFrames()
        latticeBmp?.recycle()
        latticeBmp = null
        latticeCanvas = null
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) startFrames() else stopFrames()
    }

    private fun startFrames() {
        if (running || !isAttachedToWindow || visibility != VISIBLE) return
        running = true
        lastFrameNs = 0L
        choreographer.postFrameCallback(this)
    }

    private fun stopFrames() {
        if (!running) return
        running = false
        choreographer.removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        if (lastFrameNs != 0L) {
            val dt = ((frameTimeNanos - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            frameDeltaSec = dt
            timeSec += dt
        }
        lastFrameNs = frameTimeNanos
        sampleDrive()
        sampleHand()
        invalidate()
        choreographer.postFrameCallback(this)
    }

    private fun sampleDrive() {
        val analyzed = AudioBeatAnalyzer.snapshot()
        val map = if (playing) BeatMapHub.sample(playbackTimeSec) else BeatDrive.IDLE
        val liveOn = playing && analyzed.active
        val targetBeat = if (liveOn || map.fromMap) {
            max(
                if (liveOn) max(analyzed.pulse, analyzed.bass * 0.78f + analyzed.energy * 0.28f) else 0f,
                map.pulse,
            )
        } else 0f
        val targetBass = if (liveOn || map.fromMap) {
            max(if (liveOn) analyzed.bass else 0f, map.bass)
        } else 0f
        val targetEnergy = if (liveOn || map.fromMap) {
            max(if (liveOn) analyzed.energy else 0f, map.energy)
        } else 0f
        // Critically damped-ish follow so kicks pop without 10 Hz stair-steps.
        beat += (targetBeat.coerceIn(0f, 1.35f) * intensity - beat) * 0.42f
        bass += (targetBass.coerceIn(0f, 1.1f) * intensity - bass) * 0.38f
        energy += (targetEnergy.coerceIn(0f, 1.1f) * intensity - energy) * 0.34f
        // Advance playback estimate between 100 ms UI polls for map sampling.
        if (playing) {
            val p = PlayerHolder.get()
            if (p != null && p.isPlaying) {
                playbackTimeSec = (p.currentPosition.coerceAtLeast(0L) / 1000f)
            }
        }
    }

    private fun sampleHand() {
        if (!fx.cameraGesture) {
            handTracking = false
            handPresence *= 0.82f
            handOpen *= 0.9f
            handPinch *= 0.9f
            return
        }
        val g: HandGestureSnapshot = HandGestureEngine.snapshot()
        if (!g.active) {
            handTracking = false
            return
        }
        handPresence += ((if (g.tracking) 1f else 0f) - handPresence) *
            (if (g.tracking) 0.44f else 0.14f)
        handTracking = handPresence > 0.025f
        handX += (g.palmX - handX) * 0.46f
        handY += (g.palmY - handY) * 0.46f
        handOpen += (g.open - handOpen) * 0.48f
        handPinch += (g.pinch - handPinch) * 0.48f
        // Frame-rate-independent rotation; a real pinch now produces an unmistakable response.
        val pinchDrive = ((handPinch - 0.56f) / 0.36f).coerceIn(0f, 1f)
        if (g.tracking && pinchDrive > 0f) {
            handRot += frameDeltaSec * 1.45f * pinchDrive
        } else {
            handRot *= 0.965f
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        canvas.drawColor(Color.BLACK)
        drawBackground(canvas, w, h)
        drawCoverLattice(canvas, w, h)
        drawScrim(canvas, w, h)
        if (fx.particlesEnabled && particleSeeds.isNotEmpty()) {
            drawParticles(canvas, w, h)
        }
        if (fx.bloomEnabled) {
            drawBloom(canvas, w, h)
        }
        if (fx.edgeHighlight) {
            drawEdge(canvas, w, h)
        }
    }

    private fun drawBackground(canvas: Canvas, w: Float, h: Float) {
        val preset = fx.preset
        val cx = w * (0.48f + sin(timeSec * 0.23f) * 0.08f)
        val cy = h * (0.42f + cos(timeSec * 0.19f) * 0.06f)
        val baseGlow = when (preset) {
            VisualPreset.MINIMAL -> 0.08f + beat * 0.04f
            VisualPreset.CINEMA -> 0.16f + beat * 0.14f
            VisualPreset.STARFIELD -> 0.14f + beat * 0.10f
            else -> 0.22f + beat * 0.16f
        } * intensity
        val radius = max(w, h) * (0.62f + beat * 0.10f)
        fillPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(
                withAlpha(glow, baseGlow),
                withAlpha(secondary, (0.06f + beat * 0.04f) * intensity),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, fillPaint)
        fillPaint.shader = null
    }

    private fun drawCoverLattice(canvas: Canvas, w: Float, h: Float) {
        val dots = field ?: return
        val preset = fx.preset
        val quality = fx.quality
        val fullSide = when (preset) {
            VisualPreset.VINYL -> min(w * 0.78f, h * 0.62f)
            VisualPreset.MINIMAL -> min(w * 0.88f, h * 0.72f)
            VisualPreset.STARFIELD -> min(w * 0.92f, h * 0.78f)
            else -> min(w * 0.995f, h * 0.90f)
        }
        val cinemaX = if (fx.cinemaShake) sin(timeSec * 2.4f + beat * 3f) * (2.2f + beat * 3.5f) else 0f
        val cinemaY = if (fx.cinemaShake) cos(timeSec * 1.8f + bass * 2f) * (1.6f + bass * 2.8f) else 0f
        val left = (w - fullSide) * 0.5f + cinemaX
        val top = when (preset) {
            VisualPreset.VINYL -> (h - fullSide) * 0.40f + cinemaY
            VisualPreset.MINIMAL -> (h - fullSide) * 0.38f + cinemaY
            else -> (h - fullSide) * 0.36f + cinemaY
        }

        // Rasterize lattice into a moderate buffer, then blit scaled (big CPU win on 1K+ screens).
        val targetBuf = min(quality.latticeBufferPx, fullSide.toInt().coerceAtLeast(64))
        ensureLatticeBuffer(targetBuf)
        val buf = latticeBmp ?: return
        val bufCanvas = latticeCanvas ?: return
        val scale = targetBuf / fullSide
        val bufSide = targetBuf.toFloat()

        buf.eraseColor(Color.TRANSPARENT)
        drawDotsInto(bufCanvas, dots, bufSide, preset, quality)

        canvas.save()
        if (preset == VisualPreset.VINYL) {
            clipPath.reset()
            clipPath.addCircle(left + fullSide * 0.5f, top + fullSide * 0.5f, fullSide * 0.5f, Path.Direction.CW)
            canvas.clipPath(clipPath)
        }
        canvas.drawBitmap(buf, null, android.graphics.RectF(left, top, left + fullSide, top + fullSide), blitPaint)
        if (fx.edgeHighlight && preset == VisualPreset.VINYL) {
            strokePaint.color = withAlpha(highlight, 0.22f + beat * 0.18f)
            strokePaint.strokeWidth = 2.2f + beat * 1.8f
            canvas.drawCircle(left + fullSide * 0.5f, top + fullSide * 0.5f, fullSide * 0.5f - 1.5f, strokePaint)
        }
        canvas.restore()
    }

    /**
     * Cover lattice aligned with Win preset 0 **SILK**:
     * - Points stay on a fixed XY grid (no radial expansion — that opened a black hole at center)
     * - Beat / bass drive **size + brightness** (Win `gl_PointSize` / color boost)
     * - Optional micro silk offset is continuous noise, not center-out kick
     * - Soft LED sprite matches Win `makeDotTexture()`
     */
    private fun drawDotsInto(
        canvas: Canvas,
        dots: CoverDotField,
        side: Float,
        preset: VisualPreset,
        quality: VisualQuality,
    ) {
        val motion = when (preset) {
            VisualPreset.MINIMAL -> 0.42f
            VisualPreset.CINEMA -> 0.85f
            VisualPreset.STARFIELD -> 1.0f
            VisualPreset.VINYL -> 0.9f
            VisualPreset.NEON -> 1.0f
        }
        // Win-scale: only a whisper of whole-plane breath — large XY scale tears a center void.
        val breath = 1f + (bass * 0.010f + beat * 0.014f) * motion
        val center = side * 0.5f
        val grid = quality.coverGrid.coerceAtLeast(8)
        val dotStep = side / grid
        // Near-touching LEDs (Win dense lattice). Soft sprite extends slightly past radius.
        val baseRadius = dotStep * when (preset) {
            VisualPreset.MINIMAL -> 0.40f
            VisualPreset.STARFIELD -> 0.42f
            else -> 0.46f
        }
        val sizePulse = 1f + (beat * 0.10f + energy * 0.05f + bass * 0.04f) * motion
        val silkAmt = side * (0.0018f + energy * 0.0035f) * motion
        val silkPhase = timeSec
        val brightnessBoost = (0.08f + beat * 0.22f + bass * 0.10f) * motion
        val dim = when (preset) {
            VisualPreset.STARFIELD -> 0.78f
            VisualPreset.MINIMAL -> 0.90f
            VisualPreset.CINEMA -> 0.84f
            else -> 1f
        }
        val br = (1f + brightnessBoost * 0.48f).coerceAtMost(1.28f)
        val circular = preset == VisualPreset.VINYL
        // Vinyl spin + optional hand-pinch rotation (gesture).
        val spin = (if (preset == VisualPreset.VINYL) timeSec * 0.06f else 0f) +
            (if (fx.cameraGesture) handRot else 0f)
        val cosS = cos(spin)
        val sinS = sin(spin)
        // Hand in lattice-normalized space (-0.5..0.5), mapped from full-screen 0..1.
        // Palm is typically in upper-mid of front camera; map into cover field.
        val hx = (handX - 0.5f).coerceIn(-0.55f, 0.55f)
        val hy = ((handY - 0.42f) * 1.15f).coerceIn(-0.55f, 0.55f)
        val openDrive = ((handOpen - 0.54f) / 0.34f).coerceIn(0f, 1f) * handPresence
        val fistDrive = ((0.46f - handOpen) / 0.34f).coerceIn(0f, 1f) * handPresence
        // Stronger mobile-scale response: roughly 3x the old peak displacement, with a wider field.
        val pushAmt = if (fx.cameraGesture) openDrive * side * 0.18f else 0f
        val gatherStrength = if (fx.cameraGesture) fistDrive * 0.72f else 0f
        val count = dots.count
        val nxArr = dots.nx
        val nyArr = dots.ny
        val argb = dots.argb
        val lumArr = dots.luminance
        val paint = softDotPaint
        val sprite = softDotSprite
        var i = 0
        while (i < count) {
            var nx = nxArr[i]
            var ny = nyArr[i]
            if (spin != 0f) {
                val rx = nx * cosS - ny * sinS
                val ry = nx * sinS + ny * cosS
                nx = rx
                ny = ry
            }
            if (circular) {
                val dist2 = nx * nx + ny * ny
                if (dist2 > 0.25f) {
                    i++
                    continue
                }
            }
            val rim = max(abs(nx), abs(ny)) * 2f
            val dist = if (circular) sqrt(nx * nx + ny * ny) * 2f else rim
            val rimFade = if (circular) {
                1f - ((dist - 0.88f) / 0.12f).coerceIn(0f, 1f)
            } else {
                1f - ((rim - 0.94f) / 0.07f).coerceIn(0f, 1f)
            }
            if (rimFade <= 0.02f) {
                i++
                continue
            }
            // Fixed lattice + continuous silk (Win mid/treble noise), never permanent center hole.
            val silk = sin(nx * 14.5f + silkPhase * 1.15f) * cos(ny * 13.2f - silkPhase * 0.88f)
            var x = center + nx * side * breath + silk * silkAmt
            var y = center + ny * side * breath + silk * silkAmt * 0.85f
            // Local hand field: influence falls off with distance² so lattice heals when hand moves.
            if (pushAmt > 0.01f || gatherStrength > 0.001f) {
                val dx = nx - hx
                val dy = ny - hy
                val d2 = dx * dx + dy * dy
                val falloff = exp(-d2 * 5.2f)
                val len = sqrt(d2).coerceAtLeast(1e-4f)
                val ux = dx / len
                val uy = dy / len
                // Center ramp avoids a discontinuity exactly under the palm indicator.
                val centerRamp = (len / 0.075f).coerceIn(0f, 1f)
                x += ux * pushAmt * falloff * centerRamp
                y += uy * pushAmt * falloff * centerRamp
                // Proportional pull visibly compresses the patch without dots crossing the palm.
                x -= dx * side * gatherStrength * falloff
                y -= dy * side * gatherStrength * falloff
            }
            val lum = lumArr[i]
            val handGlow = if (handTracking) {
                val dx = nx - hx
                val dy = ny - hy
                exp(-(dx * dx + dy * dy) * 5.5f) *
                    (0.16f + openDrive * 0.24f + fistDrive * 0.16f)
            } else 0f
            val alpha = ((0.55f + lum * 0.42f + brightnessBoost * (0.35f + lum * 0.45f) + handGlow) * rimFade * dim)
                .coerceIn(0.10f, 0.99f)
            val radius = (baseRadius * (0.92f + lum * 0.10f) * sizePulse * (1f + handGlow * 0.35f))
                .coerceAtLeast(0.55f)
            val base = argb[i]
            val r = (((base ushr 16) and 0xFF) * br).toInt().coerceIn(0, 255)
            val g = (((base ushr 8) and 0xFF) * br).toInt().coerceIn(0, 255)
            val b = ((base and 0xFF) * br).toInt().coerceIn(0, 255)
            paint.colorFilter = PorterDuffColorFilter(
                Color.argb((alpha * 255f).toInt().coerceIn(0, 255), r, g, b),
                PorterDuff.Mode.SRC_IN,
            )
            softDotRect.set(x - radius, y - radius, x + radius, y + radius)
            canvas.drawBitmap(sprite, null, softDotRect, paint)
            i++
        }
        paint.colorFilter = null
        // Palm indicator when tracking (helps user aim in portrait).
        if (fx.cameraGesture && handTracking) {
            val px = center + hx * side
            val py = center + hy * side
            fillPaint.color = withAlpha(highlight, (0.18f + openDrive * 0.30f) * handPresence)
            canvas.drawCircle(px, py, side * (0.04f + openDrive * 0.045f), fillPaint)
            strokePaint.color = withAlpha(glow, (0.42f + fistDrive * 0.34f) * handPresence)
            strokePaint.strokeWidth = 2f + fistDrive * 2.2f
            canvas.drawCircle(px, py, side * (0.065f + fistDrive * 0.025f), strokePaint)
        }
    }

    /** Win `makeDotTexture`: soft radial LED, not a hard disc. */
    private fun makeSoftDotTexture(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val mid = size * 0.5f
        p.shader = RadialGradient(
            mid, mid, mid,
            intArrayOf(
                0xF5FFFFFF.toInt(),
                0xC7FFFFFF.toInt(),
                0x38FFFFFF,
                0x00FFFFFF,
            ),
            floatArrayOf(0f, 0.42f, 0.72f, 1f),
            Shader.TileMode.CLAMP,
        )
        c.drawCircle(mid, mid, mid, p)
        return bmp
    }

    private fun drawScrim(canvas: Canvas, w: Float, h: Float) {
        val colors = when (fx.preset) {
            VisualPreset.MINIMAL -> intArrayOf(0x8C000000.toInt(), 0x47000000, 0x59000000, 0xC7000000.toInt())
            VisualPreset.STARFIELD -> intArrayOf(0x94000000.toInt(), 0x2E000000, 0x47000000, 0xCC000000.toInt())
            VisualPreset.CINEMA -> intArrayOf(0x85000000.toInt(), 0x2E1A1208, 0x47000000, 0xC7000000.toInt())
            else -> intArrayOf(0x75000000, 0x1F000000, 0x33000000, 0xB8000000.toInt())
        }
        fillPaint.shader = android.graphics.LinearGradient(
            0f, 0f, 0f, h, colors, floatArrayOf(0f, 0.35f, 0.62f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, fillPaint)
        fillPaint.shader = null
    }

    private fun drawParticles(canvas: Canvas, w: Float, h: Float) {
        val preset = fx.preset
        val speedMul = when (preset) {
            VisualPreset.STARFIELD -> 0.55f
            VisualPreset.CINEMA -> 0.7f
            else -> 1f
        }
        val sizeMul = when (preset) {
            VisualPreset.STARFIELD -> 0.7f
            VisualPreset.CINEMA -> 0.85f
            else -> 1f
        }
        val n = particleSeeds.size
        var i = 0
        while (i < n) {
            val seed = particleSeeds[i]
            val lane = particleLanes[i]
            val depth = particleDepths[i]
            val pSize = particleSizes[i]
            val flow = (lane + timeSec * (0.014f + depth * 0.028f) * speedMul) % 1f
            val wave = sin((flow * PI * 2f + seed).toFloat())
            val x = w * flow
            val y = h * (0.18f + depth * 0.62f) + wave * h * 0.035f
            val twinkle = (0.5f + 0.5f * sin(timeSec * (0.55f + depth * 0.9f) + seed)).coerceIn(0f, 1f)
            val radius = pSize * (0.85f + twinkle * 1.1f + beat * 1.15f) * sizeMul
            val color = when {
                twinkle > 0.78f -> highlight
                depth > 0.58f -> glow
                else -> secondary
            }
            fillPaint.color = withAlpha(
                color,
                ((0.05f + twinkle * 0.18f + beat * 0.08f) * intensity).coerceIn(0f, 0.42f),
            )
            canvas.drawCircle(x, y, radius, fillPaint)
            i++
        }
    }

    private fun drawBloom(canvas: Canvas, w: Float, h: Float) {
        val p = lyricProgress.coerceIn(0f, 1f)
        val cx = w * p
        val cy = h * (0.48f - beat * 0.018f)
        val r = 220f + beat * 180f
        fillPaint.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(
                withAlpha(highlight, (0.18f + beat * 0.12f) * intensity),
                withAlpha(glow, (0.08f + beat * 0.08f) * intensity),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.4f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, fillPaint)
        fillPaint.shader = null
    }

    private fun drawEdge(canvas: Canvas, w: Float, h: Float) {
        val a = (0.10f + beat * 0.08f) * intensity
        fillPaint.shader = android.graphics.LinearGradient(
            0f, 0f, w, 0f,
            intArrayOf(withAlpha(highlight, a), Color.TRANSPARENT, Color.TRANSPARENT, withAlpha(glow, a * 0.85f)),
            floatArrayOf(0f, 0.18f, 0.82f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, fillPaint)
        fillPaint.shader = null
    }

    private fun ensureParticles(settings: VisualFxSettings) {
        val budget = if (settings.particlesEnabled) settings.quality.particleCount else 0
        if (particleSeeds.size == budget) return
        particleSeeds = FloatArray(budget)
        particleLanes = FloatArray(budget)
        particleDepths = FloatArray(budget)
        particleSizes = FloatArray(budget)
        for (i in 0 until budget) {
            val seed = (i + 1) * 17.17f
            particleSeeds[i] = seed
            particleLanes[i] = random01(seed)
            particleDepths[i] = random01(seed * 2.7f)
            particleSizes[i] = 0.35f + random01(seed * 5.1f) * 0.95f
        }
    }

    private fun ensureLatticeBuffer(side: Int) {
        if (latticeSide == side && latticeBmp != null && !latticeBmp!!.isRecycled) return
        latticeBmp?.recycle()
        latticeBmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        latticeCanvas = Canvas(latticeBmp!!)
        latticeSide = side
    }

    private class CoverDotField(
        val count: Int,
        val nx: FloatArray,
        val ny: FloatArray,
        val argb: IntArray,
        val luminance: FloatArray,
    )

    private fun sampleCoverDots(bitmap: Bitmap, grid: Int): CoverDotField? {
        if (bitmap.width <= 0 || bitmap.height <= 0 || grid <= 0) return null
        val n = grid * grid
        val nx = FloatArray(n)
        val ny = FloatArray(n)
        val argb = IntArray(n)
        val luminance = FloatArray(n)
        val maxX = (bitmap.width - 1).toFloat()
        val maxY = (bitmap.height - 1).toFloat()
        val rgbTmp = FloatArray(3)
        var i = 0
        for (gy in 0 until grid) {
            val vv = (gy + 0.5f) / grid
            val fy = vv * maxY
            for (gx in 0 until grid) {
                val uu = (gx + 0.5f) / grid
                val fx = uu * maxX
                sampleBilinearRgb(bitmap, fx, fy, rgbTmp)
                val sr = rgbTmp[0]
                val sg = rgbTmp[1]
                val sb = rgbTmp[2]
                val lum = (sr * 0.299f + sg * 0.587f + sb * 0.114f).coerceIn(0f, 1f)
                fun boosted(c: Float): Float =
                    (0.04f + c.coerceIn(0f, 1f).pow(0.74f) * 1.16f).coerceIn(0f, 1f)
                val r = (boosted(sr) * 255f).toInt().coerceIn(0, 255)
                val g = (boosted(sg) * 255f).toInt().coerceIn(0, 255)
                val b = (boosted(sb) * 255f).toInt().coerceIn(0, 255)
                nx[i] = uu - 0.5f
                ny[i] = vv - 0.5f
                argb[i] = Color.rgb(r, g, b)
                luminance[i] = lum
                i++
            }
        }
        return CoverDotField(n, nx, ny, argb, luminance)
    }

    private fun sampleBilinearRgb(bitmap: Bitmap, fx: Float, fy: Float, out: FloatArray) {
        val maxX = bitmap.width - 1
        val maxY = bitmap.height - 1
        val x0 = fx.toInt().coerceIn(0, maxX)
        val y0 = fy.toInt().coerceIn(0, maxY)
        val x1 = (x0 + 1).coerceAtMost(maxX)
        val y1 = (y0 + 1).coerceAtMost(maxY)
        val tx = (fx - x0).coerceIn(0f, 1f)
        val ty = (fy - y0).coerceIn(0f, 1f)
        val c00 = bitmap.getPixel(x0, y0)
        val c10 = bitmap.getPixel(x1, y0)
        val c01 = bitmap.getPixel(x0, y1)
        val c11 = bitmap.getPixel(x1, y1)
        fun ch(c: Int, shift: Int): Float = ((c ushr shift) and 0xFF) / 255f
        fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
        for (s in 0..2) {
            val shift = 16 - s * 8
            val top = mix(ch(c00, shift), ch(c10, shift), tx)
            val bot = mix(ch(c01, shift), ch(c11, shift), tx)
            out[s] = mix(top, bot, ty)
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        return (a shl 24) or (color and 0x00FFFFFF)
    }

    private fun random01(seed: Float): Float =
        abs(sin(seed * 9283.173f) * 43758.5453f) % 1f
}
