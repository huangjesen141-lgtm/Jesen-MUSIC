package com.mineradio.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LegacyBeatCacheTest {
    @get:Rule val sandbox = TemporaryFolder()

    @Test
    fun deletesOnlyLegacyDirectoryAndToleratesRepeatedLaunches() {
        val root = sandbox.root
        val history = sandbox.newFile("listen_history.json").apply { writeText("history") }
        val account = sandbox.newFolder("account").resolve("session").apply { writeText("login") }
        val sibling = sandbox.newFolder("beatmaps-backup").resolve("ai").apply { writeText("settings") }
        val legacy = sandbox.newFolder("beatmaps")
        legacy.resolve("song.json").writeText("test")
        sandbox.newFolder("beatmaps", "nested").resolve("old.json").writeText("test")
        repeat(2) { removeLegacyBeatCache(root) }
        assertFalse(legacy.exists())
        assertEquals("history", history.readText())
        assertEquals("login", account.readText())
        assertEquals("settings", sibling.readText())
    }

    @Test
    fun skipsRegularFileWithSameName() {
        val file = sandbox.newFile("beatmaps").apply { writeText("keep") }
        removeLegacyBeatCache(sandbox.root)
        assertEquals("keep", file.readText())
    }
}
