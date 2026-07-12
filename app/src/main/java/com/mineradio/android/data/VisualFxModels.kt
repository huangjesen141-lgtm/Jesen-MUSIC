package com.mineradio.android.data

/**
 * Mobile-facing visual DIY state (Win fx-panel / preset-grid subset).
 * Desktop-only items (3D shelf, wallpaper WorkerW, desktop lyrics window) are omitted.
 */
enum class VisualPreset(
    val id: String,
    val displayName: String,
    val description: String,
) {
    NEON("neon", "霓虹舞台", "高能点阵 · 氛围粒子"),
    CINEMA("cinema", "黑金电影", "暖金光晕 · 轻微镜头"),
    STARFIELD("starfield", "星河粒子", "深空尘埃 · 慢流"),
    VINYL("vinyl", "唱片封面", "圆形点阵 · 低旋"),
    MINIMAL("minimal", "极简歌词", "干净舞台 · 弱特效"),
    ;

    companion object {
        fun fromId(raw: String?): VisualPreset =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: NEON
    }
}

/**
 * Cover lattice density + ambient particle budget.
 * Tuned for mobile GPU/CPU: HIGH used to be 168² (~28k dots) and tanked frame time;
 * lattice is also rasterized into a smaller buffer then scaled up.
 */
enum class VisualQuality(
    val id: String,
    val displayName: String,
    val coverGrid: Int,
    val particleCount: Int,
    val coverSourceSize: Int,
    /** Offscreen lattice raster size (px). Smaller = more FPS, slightly softer dots. */
    val latticeBufferPx: Int,
) {
    // Densities stay under the old 168² thrash budget; soft LEDs fill gaps like Win SILK.
    LOW("low", "流畅", coverGrid = 80, particleCount = 36, coverSourceSize = 416, latticeBufferPx = 480),
    MEDIUM("medium", "均衡", coverGrid = 104, particleCount = 64, coverSourceSize = 544, latticeBufferPx = 600),
    HIGH("high", "细腻", coverGrid = 120, particleCount = 90, coverSourceSize = 640, latticeBufferPx = 700),
    ;

    companion object {
        fun fromId(raw: String?): VisualQuality =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

/**
 * Palette source for stage colors.
 * [AUTO] keeps song-hash hues; others pin a fixed swatch set (Win color picker lite).
 */
enum class VisualColorMode(
    val id: String,
    val displayName: String,
) {
    AUTO("auto", "随曲"),
    NEON("neon", "霓虹"),
    GOLD("gold", "黑金"),
    PURPLE("purple", "紫电"),
    ROSE("rose", "玫瑰"),
    CYAN("cyan", "青珀"),
    ;

    companion object {
        fun fromId(raw: String?): VisualColorMode =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

data class VisualFxSettings(
    val preset: VisualPreset = VisualPreset.NEON,
    val quality: VisualQuality = VisualQuality.MEDIUM,
    val colorMode: VisualColorMode = VisualColorMode.AUTO,
    val particlesEnabled: Boolean = true,
    val bloomEnabled: Boolean = true,
    val lyricGlowEnabled: Boolean = true,
    val cinemaShake: Boolean = false,
    val edgeHighlight: Boolean = false,
    /**
     * Portrait front-camera hand gestures → cover lattice
     * (Win `cam:gesture` mobile form; default off for privacy/battery).
     */
    val cameraGesture: Boolean = false,
    /** Overall motion / glow strength 0.3..1.2 */
    val intensity: Float = 0.85f,
) {
    val clampedIntensity: Float get() = intensity.coerceIn(0.3f, 1.2f)

    fun withPresetDefaults(preset: VisualPreset): VisualFxSettings = when (preset) {
        VisualPreset.NEON -> copy(
            preset = preset,
            particlesEnabled = true,
            bloomEnabled = true,
            lyricGlowEnabled = true,
            cinemaShake = false,
            edgeHighlight = false,
            intensity = 0.85f,
            colorMode = if (colorMode == VisualColorMode.AUTO) VisualColorMode.AUTO else colorMode,
        )
        VisualPreset.CINEMA -> copy(
            preset = preset,
            particlesEnabled = true,
            bloomEnabled = true,
            lyricGlowEnabled = true,
            cinemaShake = true,
            edgeHighlight = true,
            intensity = 0.78f,
            colorMode = if (colorMode == VisualColorMode.AUTO) VisualColorMode.GOLD else colorMode,
        )
        VisualPreset.STARFIELD -> copy(
            preset = preset,
            particlesEnabled = true,
            bloomEnabled = true,
            lyricGlowEnabled = true,
            cinemaShake = false,
            edgeHighlight = false,
            intensity = 1.0f,
            colorMode = if (colorMode == VisualColorMode.AUTO) VisualColorMode.PURPLE else colorMode,
        )
        VisualPreset.VINYL -> copy(
            preset = preset,
            particlesEnabled = false,
            bloomEnabled = false,
            lyricGlowEnabled = true,
            cinemaShake = false,
            edgeHighlight = true,
            intensity = 0.72f,
        )
        VisualPreset.MINIMAL -> copy(
            preset = preset,
            particlesEnabled = false,
            bloomEnabled = false,
            lyricGlowEnabled = true,
            cinemaShake = false,
            edgeHighlight = false,
            intensity = 0.55f,
        )
    }

    companion object {
        val DEFAULT = VisualFxSettings()
    }
}

/** Fixed swatches for non-auto color modes. */
fun fixedPalette(mode: VisualColorMode): VisualPalette? = when (mode) {
    VisualColorMode.AUTO -> null
    VisualColorMode.NEON -> VisualPalette(
        primary = 0xFFF6FDFF,
        secondary = 0xFF00F5D4,
        highlight = 0xFFFF4FD8,
        glow = 0xFF7CFFEF,
    )
    VisualColorMode.GOLD -> VisualPalette(
        primary = 0xFFFFF6E8,
        secondary = 0xFFC9A227,
        highlight = 0xFFFFD56A,
        glow = 0xFFE8B84A,
    )
    VisualColorMode.PURPLE -> VisualPalette(
        primary = 0xFFF4F0FF,
        secondary = 0xFF9B7CFF,
        highlight = 0xFFE0A0FF,
        glow = 0xFF6E8CFF,
    )
    VisualColorMode.ROSE -> VisualPalette(
        primary = 0xFFFFF0F4,
        secondary = 0xFFFF7A9A,
        highlight = 0xFFFFB4C8,
        glow = 0xFFFF6B8A,
    )
    VisualColorMode.CYAN -> VisualPalette(
        primary = 0xFFF0FCFF,
        secondary = 0xFF5AD4FF,
        highlight = 0xFFA8F0FF,
        glow = 0xFF3DFFE0,
    )
}
