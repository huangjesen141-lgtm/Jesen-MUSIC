package com.mineradio.android.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JSON round-trip for mobile visual DIY settings (no Android Context). */
class VisualFxStoreTest {
    @Test
    fun encodeDecodePreservesFields() {
        val original = VisualFxSettings(
            preset = VisualPreset.STARFIELD,
            quality = VisualQuality.MEDIUM,
            colorMode = VisualColorMode.PURPLE,
            particlesEnabled = true,
            bloomEnabled = false,
            lyricGlowEnabled = true,
            cinemaShake = true,
            edgeHighlight = true,
            intensity = 1.05f,
        )
        val restored = VisualFxStore.decode(VisualFxStore.encode(original))
        assertEquals(original.preset, restored.preset)
        assertEquals(original.quality, restored.quality)
        assertEquals(original.colorMode, restored.colorMode)
        assertEquals(original.particlesEnabled, restored.particlesEnabled)
        assertEquals(original.bloomEnabled, restored.bloomEnabled)
        assertEquals(original.lyricGlowEnabled, restored.lyricGlowEnabled)
        assertEquals(original.cinemaShake, restored.cinemaShake)
        assertEquals(original.edgeHighlight, restored.edgeHighlight)
        assertEquals(original.intensity, restored.intensity, 0.001f)
    }

    @Test
    fun decodeUnknownIdsFallsBackToDefaults() {
        val raw = JSONObject()
            .put("preset", "unknown-preset")
            .put("quality", "ultra")
            .put("colorMode", "???")
            .put("intensity", 9.0)
        val settings = VisualFxStore.decode(raw)
        assertEquals(VisualPreset.NEON, settings.preset)
        assertEquals(VisualQuality.MEDIUM, settings.quality)
        assertEquals(VisualColorMode.AUTO, settings.colorMode)
        assertEquals(1.2f, settings.intensity, 0.001f) // clamped
    }

    @Test
    fun withPresetDefaultsCinemaEnablesShakeAndGold() {
        val next = VisualFxSettings.DEFAULT.withPresetDefaults(VisualPreset.CINEMA)
        assertEquals(VisualPreset.CINEMA, next.preset)
        assertTrue(next.cinemaShake)
        assertTrue(next.edgeHighlight)
        assertEquals(VisualColorMode.GOLD, next.colorMode)
    }

    @Test
    fun withPresetDefaultsMinimalDisablesParticles() {
        val next = VisualFxSettings.DEFAULT.withPresetDefaults(VisualPreset.MINIMAL)
        assertFalse(next.particlesEnabled)
        assertFalse(next.bloomEnabled)
        assertTrue(next.lyricGlowEnabled)
    }

    @Test
    fun fixedPaletteAutoIsNullOthersNonNull() {
        assertEquals(null, fixedPalette(VisualColorMode.AUTO))
        assertTrue(fixedPalette(VisualColorMode.GOLD) != null)
        assertTrue(fixedPalette(VisualColorMode.NEON) != null)
    }

    @Test
    fun qualityGridMatchesContract() {
        assertEquals(80, VisualQuality.LOW.coverGrid)
        assertEquals(104, VisualQuality.MEDIUM.coverGrid)
        assertEquals(120, VisualQuality.HIGH.coverGrid)
        // High must stay well under the old 168² thrash budget.
        assertTrue(VisualQuality.HIGH.coverGrid * VisualQuality.HIGH.coverGrid < 168 * 168)
    }
}
