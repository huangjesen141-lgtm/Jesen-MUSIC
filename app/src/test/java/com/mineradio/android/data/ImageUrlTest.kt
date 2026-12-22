package com.mineradio.android.data

import com.mineradio.android.data.MineradioApi.Companion.normalizeImageUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class ImageUrlTest {
    @Test
    fun upgradesImageUrlsAndPreservesSignatures() {
        val suffix = "p2.music.126.net/fX_V-LW5cytW_tgutF-u_Q==/109951164577122003.jpg?token=a%2Fb+X#t"
        for (scheme in listOf("http:", "HTTP:", "hTtP:", "https:", "HTTPS:", "")) {
            assertEquals("https://$suffix", normalizeImageUrl("  $scheme//$suffix  "))
        }
        assertEquals("https://other.example/abc", normalizeImageUrl("http://other.example/abc"))
    }

    @Test
    fun emptyAndNonNetworkValuesCannotBecomeArtwork() {
        for (value in listOf(null, "", "  ", "null", "file:///private", "content://local/a")) {
            assertEquals("", normalizeImageUrl(value))
        }
    }
}
