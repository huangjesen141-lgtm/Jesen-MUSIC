package com.mineradio.android.data

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Direct mobile client for NetEase Cloud Music. No local/desktop backend is used. */
class MineradioApi(context: Context) {
    private val session = NeteaseSession(context)

    suspend fun search(keywords: String, limit: Int = 20): List<Song> {
        val body = eapi(
            "/api/cloudsearch/pc",
            JSONObject().put("s", keywords).put("type", 1).put("limit", limit).put("offset", 0).put("total", true),
        )
        val songs = body.optJSONObject("result")?.optJSONArray("songs") ?: JSONArray()
        return mapSongs(songs)
    }

    suspend fun songUrl(song: Song, quality: String = "hires"): SongUrlInfo {
        if (!song.provider.equals("netease", true)) {
            return SongUrlInfo(
                url = null,
                playable = false,
                trial = false,
                quality = "",
                restriction = PlaybackRestriction(
                    provider = song.provider,
                    category = "unsupported_provider",
                    message = "移动版暂不支持该音乐来源 · 当前仅网易云",
                ),
            )
        }
        // Local cookie presence only — avoid an extra account/get round-trip on every URL resolve.
        val loggedIn = session.cookies().containsKey("MUSIC_U")
        val levels = qualityLevels(quality)
        var trial: SongUrlInfo? = null
        var lastCode: Int? = null
        var lastFee: Int? = null
        for (level in levels) {
            val body = runCatching {
                eapi(
                    "/api/song/enhance/player/url/v1",
                    JSONObject().put("ids", "[${song.id}]").put("level", level).put("encodeType", "flac"),
                )
            }.getOrNull() ?: continue
            val data = body.optJSONArray("data")?.optJSONObject(0) ?: continue
            lastCode = data.optInt("code", body.optInt("code", 0)).takeIf { it != 0 }
            lastFee = data.optInt("fee", -1).takeIf { it >= 0 }
            val url = data.optString("url").takeIf { it.startsWith("http") } ?: continue
            val isTrial = data.optJSONObject("freeTrialInfo") != null
            val trialMsg = if (isTrial) {
                if (loggedIn) {
                    "当前账号仅可播放试听片段 · 完整播放可能需要会员"
                } else {
                    "未登录仅可播放试听片段 · 登录后可尝试完整音源"
                }
            } else {
                null
            }
            val info = SongUrlInfo(
                url = url,
                playable = true,
                trial = isTrial,
                quality = level,
                restriction = trialMsg?.let {
                    PlaybackRestriction(
                        category = "trial_only",
                        action = if (loggedIn) "vip" else "login",
                        message = it,
                    )
                },
            )
            if (!isTrial) return info
            if (trial == null) trial = info
        }
        if (trial != null) return trial
        val category = when {
            !loggedIn -> "login_required"
            lastFee == 1 || lastFee == 4 -> "vip_required"
            lastCode == 404 -> "copyright_unavailable"
            else -> "url_unavailable"
        }
        val message = when (category) {
            "login_required" -> "需要登录网易云后才能播放 · 请先扫码登录"
            "vip_required" -> "网易云歌曲需要会员权限才能播放"
            "copyright_unavailable" -> "网易云版权暂不可播"
            else -> "歌曲无可用播放地址，可能需要会员或存在版权限制"
        }
        return SongUrlInfo(
            url = null,
            playable = false,
            trial = false,
            quality = quality,
            restriction = PlaybackRestriction(category = category, action = category, message = message),
        )
    }

    suspend fun lyric(song: Song): LyricResponse {
        if (!song.provider.equals("netease", true)) return LyricResponse("", "", "", song.provider)
        val body = eapi(
            "/api/song/lyric/v1",
            JSONObject()
                .put("id", song.id).put("cp", false).put("tv", 0).put("lv", 0)
                .put("rv", 0).put("kv", 0).put("yv", 0).put("ytv", 0).put("yrv", 0),
        )
        return LyricResponse(
            lyric = body.optJSONObject("lrc")?.optString("lyric").orEmpty(),
            translatedLyric = body.optJSONObject("tlyric")?.optString("lyric").orEmpty(),
            yrc = body.optJSONObject("yrc")?.optString("lyric").orEmpty(),
            source = "netease-direct",
        )
    }

    suspend fun loginStatus(): LoginStatus {
        val body = weapi("/api/w/nuser/account/get", JSONObject())
        val profile = body.optJSONObject("profile")
        val loggedIn = body.optInt("code") == 200 && profile != null && profile.optLong("userId") > 0
        return LoginStatus(
            loggedIn = loggedIn,
            nickname = profile?.optString("nickname").orEmpty(),
            avatar = profile?.optString("avatarUrl").orEmpty(),
            vipLabel = if (loggedIn) "网易云" else "",
            message = body.optString("message"),
        )
    }

    suspend fun createLoginQr(): LoginQr {
        val body = eapi("/api/login/qrcode/unikey", JSONObject().put("type", 3))
        val key = body.optString("unikey").ifBlank { body.optJSONObject("data")?.optString("unikey").orEmpty() }
        require(key.isNotBlank()) { "未能创建网易云登录二维码" }
        val url = "https://music.163.com/login?codekey=$key"
        return LoginQr(key = key, imageDataUri = qrDataUri(url), url = url)
    }

    suspend fun checkLoginQr(key: String): LoginStatus {
        val body = eapi("/api/login/qrcode/client/login", JSONObject().put("key", key).put("type", 3))
        val code = body.optInt("code")
        val message = body.optString("message")
        return when (code) {
            803 -> loginStatus().copy(loggedIn = true, message = message, qrExpired = false)
            // 800 = unikey expired; keep polling would only burn battery/network.
            800 -> LoginStatus(
                loggedIn = false,
                message = message.ifBlank { "二维码已过期" },
                qrExpired = true,
            )
            else -> LoginStatus(loggedIn = false, message = message, qrExpired = false)
        }
    }

    suspend fun userPlaylists(limit: Int = 60): List<Playlist> {
        val account = weapi("/api/w/nuser/account/get", JSONObject())
        val uid = account.optJSONObject("profile")?.optLong("userId") ?: 0L
        if (uid <= 0L) return emptyList()
        val body = weapi(
            "/api/user/playlist",
            JSONObject().put("uid", uid).put("limit", limit).put("offset", 0).put("includeVideo", true),
        )
        val list = body.optJSONArray("playlist") ?: JSONArray()
        return buildList {
            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: continue
                add(
                    Playlist(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        cover = item.optString("coverImgUrl"),
                        trackCount = item.optInt("trackCount"),
                        specialType = item.optInt("specialType"),
                        subscribed = item.optBoolean("subscribed"),
                    ),
                )
            }
        }
    }

    /** Clears local cookie jar. Best-effort remote logout (Win `/api/logout`). */
    suspend fun logout() {
        runCatching { weapi("/api/logout", JSONObject()) }
        session.clear()
    }

    /** Unordered liked-song id set (Win `/api/song/like/check` via likelist). */
    suspend fun likedSongIds(): Set<String> {
        val account = weapi("/api/w/nuser/account/get", JSONObject())
        val uid = account.optJSONObject("profile")?.optLong("userId") ?: 0L
        if (uid <= 0L) return emptySet()
        val body = weapi("/api/song/like/get", JSONObject().put("uid", uid))
        val ids = body.optJSONArray("ids") ?: return emptySet()
        return buildSet {
            for (i in 0 until ids.length()) {
                val raw = ids.opt(i)
                val id = when (raw) {
                    is Number -> raw.toLong().toString()
                    is String -> raw
                    else -> ids.optString(i)
                }
                if (id.isNotBlank() && id != "0") add(id)
            }
        }
    }

    /**
     * Heart / un-heart a track (Win `/api/song/like` → NetEase `/api/radio/like`).
     * [like]=true likes; false cancels.
     */
    suspend fun setSongLiked(songId: String, like: Boolean) {
        require(songId.isNotBlank()) { "缺少歌曲 id" }
        val body = weapi(
            "/api/radio/like",
            JSONObject()
                .put("alg", "itembased")
                .put("trackId", songId)
                .put("like", like)
                .put("time", "3"),
        )
        val code = body.optInt("code", 200)
        if (code != 200) {
            throw IOException(body.optString("message").ifBlank { body.optString("msg").ifBlank { "红心操作失败 ($code)" } })
        }
    }

    /** Create a user playlist (Win `/api/playlist/create`). */
    suspend fun createPlaylist(name: String, privacy: Int = 0): Playlist {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "请输入歌单名称" }
        val body = weapi(
            "/api/playlist/create",
            JSONObject()
                .put("name", trimmed)
                .put("privacy", privacy.toString())
                .put("type", "NORMAL"),
        )
        val pl = body.optJSONObject("playlist") ?: body.optJSONObject("data")
            ?: throw IOException(body.optString("message").ifBlank { "创建歌单失败" })
        return Playlist(
            id = pl.optString("id").ifBlank { pl.optLong("id").takeIf { it > 0L }?.toString().orEmpty() },
            name = pl.optString("name").ifBlank { trimmed },
            cover = pl.optString("coverImgUrl"),
            trackCount = pl.optInt("trackCount"),
            specialType = pl.optInt("specialType"),
            subscribed = false,
        ).also { require(it.id.isNotBlank()) { "创建歌单失败：无 id" } }
    }

    /**
     * Add or remove tracks on a playlist (Win `/api/playlist/add-song`).
     * [op] is `add` or `del`. Retries once with doubled ids on NetEase code 512.
     */
    suspend fun manipulatePlaylistTracks(playlistId: String, songIds: List<String>, op: String = "add") {
        require(playlistId.isNotBlank()) { "缺少歌单 id" }
        val ids = songIds.map { it.trim() }.filter { it.isNotBlank() }
        require(ids.isNotEmpty()) { "缺少歌曲 id" }
        fun payload(trackIds: List<String>) = JSONObject()
            .put("op", op)
            .put("pid", playlistId)
            .put("trackIds", JSONArray(trackIds).toString())
            .put("imme", "true")

        // NetEase may return body code 512 (cloud-disk conflict); Win retries with doubled ids.
        val first = weapi("/api/playlist/manipulate/tracks", payload(ids), extraSuccessCodes = setOf(512))
        val code = first.optInt("code", 200)
        if (code == 200) return
        if (code == 512) {
            val retry = weapi("/api/playlist/manipulate/tracks", payload(ids + ids), extraSuccessCodes = setOf(512))
            if (retry.optInt("code", 200) == 200) return
            throw IOException(
                retry.optString("message").ifBlank {
                    retry.optString("msg").ifBlank { "收藏失败 (${retry.optInt("code")})" }
                },
            )
        }
        throw IOException(first.optString("message").ifBlank { first.optString("msg").ifBlank { "收藏失败 ($code)" } })
    }

    suspend fun addSongToPlaylist(playlistId: String, songId: String) =
        manipulatePlaylistTracks(playlistId, listOf(songId), op = "add")

    /** Song detail by id (fills cover/artist when list rows are sparse). */
    suspend fun songDetail(songId: String): Song? {
        if (songId.isBlank()) return null
        val records = JSONArray().put(JSONObject().put("id", songId.toLongOrNull() ?: return null))
        val detail = eapi("/api/v3/song/detail", JSONObject().put("c", records.toString()))
        return mapSongs(detail.optJSONArray("songs") ?: JSONArray()).firstOrNull()
    }

    /** Reads the account's special "liked music" playlist, preserving its order. */
    suspend fun likedSongs(limit: Int = 500): List<Song> {
        val account = weapi("/api/w/nuser/account/get", JSONObject())
        val uid = account.optJSONObject("profile")?.optLong("userId") ?: 0L
        if (uid <= 0L) throw IOException("请先登录网易云")
        val body = weapi(
            "/api/user/playlist",
            JSONObject().put("uid", uid).put("limit", 100).put("offset", 0).put("includeVideo", false),
        )
        val list = body.optJSONArray("playlist") ?: JSONArray()
        var likedId = ""
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            if (item.optInt("specialType") == 5 || item.optJSONObject("creator")?.optLong("userId") == uid && i == 0) {
                likedId = item.optString("id")
                break
            }
        }
        if (likedId.isBlank()) throw IOException("未找到“我喜欢的音乐”歌单")
        return playlistTracks(likedId).take(limit.coerceIn(5, 500))
    }

    suspend fun playlistTracks(playlistId: String): List<Song> {
        val body = eapi(
            "/api/v6/playlist/detail",
            JSONObject().put("id", playlistId).put("n", 100000).put("s", 0),
        )
        val playlist = body.optJSONObject("playlist") ?: return emptyList()
        val direct = playlist.optJSONArray("tracks") ?: JSONArray()
        if (direct.length() > 0) return mapSongs(direct)
        val ids = playlist.optJSONArray("trackIds") ?: return emptyList()
        val records = JSONArray()
        for (i in 0 until ids.length().coerceAtMost(500)) {
            records.put(JSONObject().put("id", ids.optJSONObject(i)?.optLong("id") ?: continue))
        }
        val detail = eapi("/api/v3/song/detail", JSONObject().put("c", records.toString()))
        return mapSongs(detail.optJSONArray("songs") ?: JSONArray())
    }

    /**
     * 每日推荐歌曲 — Win `recommend_songs` / `/api/v3/discovery/recommend/songs` (requires login).
     */
    suspend fun dailyRecommendSongs(limit: Int = 12): List<Song> {
        val body = weapi("/api/v3/discovery/recommend/songs", JSONObject())
        val data = body.optJSONObject("data")
        val raw = data?.optJSONArray("dailySongs")
            ?: data?.optJSONArray("recommend")
            ?: body.optJSONArray("recommend")
            ?: JSONArray()
        return mapSongs(raw).take(limit.coerceAtLeast(1))
    }

    /**
     * 私人 FM — NetEase `/api/v1/radio/get` (requires login). Returns a short rolling batch.
     */
    suspend fun personalFmSongs(limit: Int = 12): List<Song> {
        val body = weapi("/api/v1/radio/get", JSONObject())
        val raw = body.optJSONArray("data") ?: body.optJSONArray("songs") ?: JSONArray()
        return mapSongs(raw).take(limit.coerceAtLeast(1))
    }

    /**
     * Discover playlists: private recommend resources + personalized public playlists (Win home rail).
     */
    suspend fun discoverPlaylists(limit: Int = 10): List<Playlist> {
        val private = runCatching {
            val body = weapi("/api/v1/discovery/recommend/resource", JSONObject())
            mapPlaylists(
                body.optJSONArray("recommend") ?: body.optJSONArray("data") ?: JSONArray(),
            )
        }.getOrDefault(emptyList())
        val public = runCatching {
            val body = weapi(
                "/api/personalized/playlist",
                JSONObject().put("limit", 8).put("total", true).put("n", 1000),
            )
            mapPlaylists(body.optJSONArray("result") ?: body.optJSONArray("data") ?: JSONArray())
        }.getOrDefault(emptyList())
        val seen = linkedSetOf<String>()
        return (private + public).filter { pl ->
            pl.id.isNotBlank() && pl.name.isNotBlank() && seen.add(pl.id)
        }.take(limit.coerceAtLeast(1))
    }

    /**
     * Aggregated home discover payload (Win `/api/discover/home` subset, no podcasts).
     */
    suspend fun loadHomeDiscover(): HomeDiscover {
        val status = loginStatus()
        if (!status.loggedIn) {
            return HomeDiscover(loggedIn = false, loaded = true)
        }
        val daily = runCatching { dailyRecommendSongs(12) }.getOrDefault(emptyList())
        val fm = runCatching { personalFmSongs(12) }.getOrDefault(emptyList())
        val playlists = runCatching { discoverPlaylists(10) }.getOrDefault(emptyList())
        return HomeDiscover(
            loggedIn = true,
            dailySongs = daily,
            privateFmSongs = fm,
            recommendPlaylists = playlists,
            loaded = true,
        )
    }

    private suspend fun eapi(path: String, data: JSONObject, extraSuccessCodes: Set<Int> = emptySet()): JSONObject {
        val header = clientHeader()
        data.put("header", header)
        return post(
            url = "$INTERFACE_DOMAIN/eapi/${path.removePrefix("/api/")}",
            form = NeteaseCrypto.eapi(path, data.toString()),
            cookieHeader = headerToCookie(header),
            referer = null,
            extraSuccessCodes = extraSuccessCodes,
        )
    }

    private suspend fun weapi(path: String, data: JSONObject, extraSuccessCodes: Set<Int> = emptySet()): JSONObject {
        data.put("csrf_token", session.cookies()["__csrf"].orEmpty())
        return post(
            url = "$WEB_DOMAIN/weapi/${path.removePrefix("/api/")}",
            form = NeteaseCrypto.weapi(data.toString()),
            cookieHeader = fullCookieHeader(),
            referer = WEB_DOMAIN,
            extraSuccessCodes = extraSuccessCodes,
        )
    }

    private suspend fun post(
        url: String,
        form: Map<String, String>,
        cookieHeader: String,
        referer: String?,
        extraSuccessCodes: Set<Int> = emptySet(),
    ): JSONObject =
        withContext(Dispatchers.IO) {
            val formBody = FormBody.Builder().apply { form.forEach { (key, value) -> add(key, value) } }.build()
            val request = Request.Builder().url(url).post(formBody)
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .header("Cookie", cookieHeader)
                .apply { if (referer != null) header("Referer", referer) }
                .build()
            sharedClient.newCall(request).execute().use { response ->
                session.saveResponseCookies(response.request.url, response.headers)
                val text = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(text) }.getOrElse { throw IOException("网易云返回了无效数据") }
                val code = json.optInt("code", response.code)
                val okCodes = SUCCESS_CODES + extraSuccessCodes
                if (!response.isSuccessful || (code !in okCodes && code >= 400)) {
                    throw IOException(json.optString("message").ifBlank { json.optString("msg").ifBlank { "网易云请求失败 ($code)" } })
                }
                json
            }
        }

    private fun clientHeader(): JSONObject {
        val cookies = session.cookies()
        return JSONObject()
            .put("osver", "14")
            .put("deviceId", session.deviceId)
            .put("os", "android")
            .put("appver", "8.20.20.231215173437")
            .put("versioncode", "140")
            .put("buildver", (System.currentTimeMillis() / 1000).toString())
            .put("resolution", "1080x2400")
            .put("__csrf", cookies["__csrf"].orEmpty())
            .put("channel", "xiaomi")
            .put("requestId", "${System.currentTimeMillis()}_${(0..9999).random().toString().padStart(4, '0')}")
            .apply {
                cookies["MUSIC_U"]?.let { put("MUSIC_U", it) }
                cookies["MUSIC_A"]?.let { put("MUSIC_A", it) }
            }
    }

    private fun headerToCookie(header: JSONObject): String = header.keys().asSequence().joinToString("; ") { key ->
        "$key=${header.optString(key)}"
    }

    private fun fullCookieHeader(): String {
        val base = linkedMapOf(
            "os" to "pc",
            "appver" to "3.1.17.204416",
            "channel" to "netease",
            "deviceId" to session.deviceId,
            "__remember_me" to "true",
        )
        base.putAll(session.cookies())
        return base.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun mapSongs(array: JSONArray): List<Song> = buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            // Some radio/recommend payloads nest the track under "song" / "resource".
            val track = item.optJSONObject("song")
                ?: item.optJSONObject("resource")
                ?: item
            val id = track.optString("id").ifBlank {
                track.optLong("id").takeIf { it > 0L }?.toString().orEmpty()
            }
            if (id.isBlank()) continue
            val artists = track.optJSONArray("ar") ?: track.optJSONArray("artists") ?: JSONArray()
            val artist = buildList {
                for (j in 0 until artists.length()) artists.optJSONObject(j)?.optString("name")?.takeIf(String::isNotBlank)?.let(::add)
            }.joinToString(" / ")
            val album = track.optJSONObject("al") ?: track.optJSONObject("album")
            val cover = album?.optString("picUrl").orEmpty()
                .ifBlank { track.optString("albumPicUrl") }
                .ifBlank { track.optString("picUrl") }
            add(Song(id, track.optString("name"), artist, cover, "netease"))
        }
    }

    private fun mapPlaylists(array: JSONArray): List<Playlist> = buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optString("id").ifBlank {
                item.optLong("id").takeIf { it > 0L }?.toString().orEmpty()
            }.ifBlank {
                item.optString("resourceId")
            }
            if (id.isBlank()) continue
            val cover = item.optString("picUrl")
                .ifBlank { item.optString("coverImgUrl") }
                .ifBlank { item.optString("coverUrl") }
            add(
                Playlist(
                    id = id,
                    name = item.optString("name").ifBlank { item.optString("title") },
                    cover = cover,
                    trackCount = item.optInt("trackCount").takeIf { it > 0 }
                        ?: item.optInt("songCount"),
                ),
            )
        }
    }

    private fun qualityLevels(requested: String): List<String> {
        val all = listOf("hires", "lossless", "exhigh", "standard")
        val normalized = requested.lowercase().takeIf { it in all } ?: "hires"
        return all.drop(all.indexOf(normalized))
    }

    private fun qrDataUri(text: String): String {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 720, 720)
        val pixels = IntArray(matrix.width * matrix.height)
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            pixels[y * matrix.width + x] = if (matrix[x, y]) 0xFF050505.toInt() else 0xFFFFFFFF.toInt()
        }
        val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        return "data:image/png;base64,${Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)}"
    }

    companion object {
        private const val WEB_DOMAIN = "https://music.163.com"
        private const val INTERFACE_DOMAIN = "https://interface.music.163.com"
        private const val USER_AGENT = "NeteaseMusic/9.1.65.240927161425(9001065);Dalvik/2.1.0 (Linux; U; Android 14)"
        private val SUCCESS_CODES = setOf(200, 201, 302, 800, 801, 802, 803)
        private val sharedClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }
}
