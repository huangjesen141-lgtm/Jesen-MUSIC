package com.mineradio.android.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class VisualFxStoreTest {
    @Test
    fun missingUnknownAndCorruptSettingsDefaultToVivid() {
        for (raw in listOf(null, "", "{", "[]", "{}", """{"rhythmMode":"unknown"}""", """{"rhythmMode":42}""")) {
            assertEquals(RhythmMode.VIVID, VisualFxStore.decode(raw))
        }
    }

    @Test
    fun roundTripStoresOnlyModeId() {
        for (mode in RhythmMode.entries) {
            val json = VisualFxStore.encode(mode)
            assertEquals(1, json.length())
            assertEquals(mode.id, json.getString("rhythmMode"))
            assertEquals(mode, VisualFxStore.decode(json.toString()))
        }
    }

    @Test
    fun legacyFieldsAreIgnoredAndNeverWrittenBack() {
        val legacy = JSONObject(
            """{"preset":"vinyl","quality":"high","colorMode":"gold","particles":true,
                "camGesture":true,"bloom":true,"lyricGlow":true,"cinema":true,"edge":true,"intensity":1.1}""",
        )
        assertEquals(RhythmMode.VIVID, VisualFxStore.decode(legacy.toString()))
        legacy.put("rhythmMode", "off")
        val mode = VisualFxStore.decode(legacy.toString())
        assertEquals(RhythmMode.OFF, mode)
        assertEquals("""{"rhythmMode":"off"}""", VisualFxStore.encode(mode).toString())
    }
}
