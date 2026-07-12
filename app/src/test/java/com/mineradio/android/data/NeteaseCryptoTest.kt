package com.mineradio.android.data

import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class NeteaseCryptoTest {
    private val path = "/api/cloudsearch/pc"
    private val payload = """{"s":"周杰伦","type":1,"limit":2,"offset":0,"total":true,"header":{"osver":"14","deviceId":"testdevice","os":"android","appver":"8.20.20.231215173437","versioncode":"140","buildver":"1700000000","resolution":"1080x2400","__csrf":"","channel":"xiaomi","requestId":"1700000000000_0001"}}"""

    @Test
    fun eapiMatchesOfficialNodeImplementationVector() {
        assertEquals(EXPECTED, NeteaseCrypto.eapi(path, payload).getValue("params"))
    }

    @Test
    fun directEncryptedSearchReachesNeteaseWithoutMineradioBackend() {
        requireLiveNetwork()
        val body = postEapi(path, payload)
        assertTrue(body, body.contains("\"songs\""))
        assertTrue(body, body.contains("周杰伦"))
    }

    @Test
    fun directSongUrlAndWordLyricEndpointsRespond() {
        requireLiveNetwork()
        val header = payload.substringAfter("\"header\":").dropLast(1)
        val urlPayload = """{"ids":"[5257138]","level":"standard","encodeType":"flac","header":$header}"""
        val urlBody = postEapi("/api/song/enhance/player/url/v1", urlPayload)
        assertTrue(urlBody, urlBody.contains("\"data\""))

        val lyricPayload = """{"id":"5257138","cp":false,"tv":0,"lv":0,"rv":0,"kv":0,"yv":0,"ytv":0,"yrv":0,"header":$header}"""
        val lyricBody = postEapi("/api/song/lyric/v1", lyricPayload)
        assertTrue(lyricBody, lyricBody.contains("\"lrc\"") || lyricBody.contains("\"yrc\""))
    }

    @Test
    fun directWeapiAccountEndpointRespondsWithoutDesktopBackend() {
        requireLiveNetwork()
        val form = NeteaseCrypto.weapi("""{"csrf_token":""}""")
        val request = Request.Builder()
            .url("https://music.163.com/weapi/w/nuser/account/get")
            .post(FormBody.Builder().apply { form.forEach { (k, v) -> add(k, v) } }.build())
            .header("User-Agent", "Mozilla/5.0")
            .header("Referer", "https://music.163.com")
            .build()
        OkHttpClient().newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            assertTrue("HTTP ${response.code}: $body", response.isSuccessful)
            assertTrue(body, body.contains("\"code\""))
        }
    }

    @Test
    fun directQrLoginKeyEndpointResponds() {
        requireLiveNetwork()
        val header = payload.substringAfter("\"header\":").dropLast(1)
        val body = postEapi("/api/login/qrcode/unikey", """{"type":3,"header":$header}""")
        assertTrue(body, body.contains("\"unikey\""))
    }

    private fun postEapi(apiPath: String, json: String): String {
        val encrypted = NeteaseCrypto.eapi(apiPath, json).getValue("params")
        val request = Request.Builder()
            .url("https://interface.music.163.com/eapi/${apiPath.removePrefix("/api/")}")
            .post(FormBody.Builder().add("params", encrypted).build())
            .header("User-Agent", "NeteaseMusic/9.1.65;Dalvik/2.1.0 (Linux; U; Android 14)")
            .build()
        return OkHttpClient().newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            assertTrue("HTTP ${response.code}: $body", response.isSuccessful)
            body
        }
    }

    private fun requireLiveNetwork() {
        assumeTrue("Set MINERADIO_LIVE_TEST=1 to run live NetEase integration checks", System.getenv("MINERADIO_LIVE_TEST") == "1")
    }

    companion object {
        private const val EXPECTED = "2B5D64177AA6460FBAA3DCB1285E28954BBB4F7556E09B0FB25750F12398BB5061D31369B8FFA4BFF59E3B4A9103C9EFC4A9F27F2EB9646649834AF9158B1E0FEBFA3964E919E351E2A3C14BF6D237BCDC6D9CB0EDF0E411235E1DD89CCE6DCF0522C9F7516869850F877180C53CF4528E961620E00BFDC62B58D0832E16BD56554780677296222A90563B9B93A5C8D8E9F0AA8D8E2AD8949CC6F046ABD5443F09D74CAF82A36F6A0BEA66AB0366A08962402933D76D87F0670D10C53663D596FAE058D6B9FFF7D625B9735FA215E876764EC08C408D7EA7019A93FB1849726CF520F9FF078FA0EA439C4AACC9D88882A009D18C350D15B4C4AD24141B46F85A7C9B690E577C77F1728B503AA6A9230413D64E50D98E6841F1A5E85C9242ED7A8A7FDD5278B428B7014E745923E1C2B5AAFADAB2C3B139E26073577D03C71AC59A5216C8CCB1F8801857914071EF5FB238BE92A88CBEA2493521CEA395EB55CABD6581D7CCDE3C02BFCB934724267E27"
    }
}
