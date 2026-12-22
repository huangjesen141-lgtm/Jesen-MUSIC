package com.mineradio.android.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class NetworkSecurityConfigTest {
    @Test
    fun onlyPublicNetEaseCdnIsExemptFromCleartextBan() {
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val main = File("src/main")
        val app = builder.parse(main.resolve("AndroidManifest.xml")).getElementsByTagName("application").item(0) as Element
        assertEquals("@xml/network_security_config", app.getAttribute("android:networkSecurityConfig"))
        val xml = builder.parse(main.resolve("res/xml/network_security_config.xml"))
        val base = xml.getElementsByTagName("base-config").item(0) as Element
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        val rules = xml.getElementsByTagName("domain-config")
        assertEquals(1, rules.length)
        val exception = rules.item(0) as Element
        assertEquals("true", exception.getAttribute("cleartextTrafficPermitted"))
        val domains = exception.getElementsByTagName("domain")
        assertEquals(1, domains.length)
        val domain = domains.item(0) as Element
        assertEquals("music.126.net", domain.textContent.trim())
        assertEquals("true", domain.getAttribute("includeSubdomains"))
    }
}
