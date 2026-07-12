package com.mineradio.android.player

/**
 * Preferred stream quality ladder (NetEase `level` values).
 * Aligns with Win: 臻音 / SQ / HQ / 标准 — request starts at preference and falls downward.
 */
enum class AudioQuality(
    val apiLevel: String,
    val shortLabel: String,
    val fullLabel: String,
    val hint: String,
) {
    HIRES("hires", "臻音", "高清臻音", "默认 / 细节优先"),
    LOSSLESS("lossless", "SQ", "无损 SQ", "FLAC 优先"),
    EXHIGH("exhigh", "HQ", "极高 HQ", "约 320kbps"),
    STANDARD("standard", "STD", "标准", "约 128kbps");

    companion object {
        val DEFAULT: AudioQuality = HIRES

        fun fromApiLevel(value: String?): AudioQuality {
            val normalized = value.orEmpty().lowercase().trim()
            return when (normalized) {
                "hires", "hi-res", "highres", "highest", "jymaster", "master", "svip" -> HIRES
                "lossless", "flac", "sq" -> LOSSLESS
                "exhigh", "high", "320k", "hq" -> EXHIGH
                "standard", "normal", "std" -> STANDARD
                else -> DEFAULT
            }
        }

        fun shortLabelOf(apiLevel: String?): String =
            fromApiLevel(apiLevel).shortLabel

        fun fullLabelOf(apiLevel: String?): String =
            fromApiLevel(apiLevel).fullLabel
    }
}
