package com.mineradio.android.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class DeepSeekClient(context: Context) {
    private val configStore = SecureAiConfigStore(context)
    private val client = OkHttpClient.Builder()
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun recommend(seedSongs: List<Song>, count: Int = 16): List<AiRecommendation> = withContext(Dispatchers.IO) {
        val config = configStore.load()
        val key = config.apiKey.trim()
        if (key.isBlank()) throw IOException("未配置 DeepSeek 密钥")
        val safeSeeds = seedSongs.distinctBy { "${it.name}|${it.artist}".lowercase() }.take(500)
        if (safeSeeds.size < 5) throw IOException("红心歌曲不足 5 首，暂时无法生成可靠推荐")
        val target = count.coerceIn(12, 20)
        val liked = JSONArray().apply {
            safeSeeds.forEach { song ->
                put(JSONObject().put("name", song.name.take(80)).put("artist", song.artist.take(80)))
            }
        }
        val system = listOf(
            "你是 Mineradio 的私人音乐推荐编辑，目标是准确理解用户长期口味，而不是简单复述热门歌曲。",
            "输入是我喜欢的音乐歌单有序样本；综合识别歌手、曲风、语言、年代、情绪、节奏和制作审美。",
            "只推荐真实发行且通常能在网易云音乐按歌名和歌手搜索到的歌曲，排除输入已有歌曲及重复版本。",
            "不要输出 Markdown、分析过程或 JSON 之外的任何文字。",
        ).joinToString("\n")
        val user = JSONObject()
            .put("task", "从 ${safeSeeds.size} 首红心歌曲中推荐 $target 首尚未收藏的新歌")
            .put("constraints", JSONArray(listOf(
                "必须恰好返回 $target 首",
                "约 70% 紧贴核心口味，约 30% 做相邻探索",
                "同一歌手最多 2 首",
                "reason 使用 18 到 45 个汉字的具体中文短句",
                "只返回 {\"tracks\":[{\"name\":\"歌名\",\"artist\":\"歌手\",\"reason\":\"理由\"}]}",
            )))
            .put("likedSongs", liked)
        val body = JSONObject()
            .put("model", config.model.ifBlank { DEFAULT_DEEPSEEK_MODEL })
            .put("temperature", 0.75)
            .put("max_tokens", 5000)
            .put("stream", false)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user.toString())))
        val request = Request.Builder()
            .url("https://api.deepseek.com/chat/completions")
            .header("Authorization", "Bearer $key")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("DeepSeek 请求失败 (${response.code})")
            val content = JSONObject(text).optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content").orEmpty()
            parseRecommendations(content, target)
        }
    }

    companion object {
        fun parseRecommendations(content: String, limit: Int = 16): List<AiRecommendation> {
            val start = content.indexOf('{')
            val end = content.lastIndexOf('}')
            if (start < 0 || end <= start) throw IOException("DeepSeek 返回内容无法解析")
            val tracks = runCatching { JSONObject(content.substring(start, end + 1)).optJSONArray("tracks") }
                .getOrNull() ?: throw IOException("DeepSeek 返回内容无法解析")
            val seen = hashSetOf<String>()
            return buildList {
                for (i in 0 until tracks.length()) {
                    val item = tracks.optJSONObject(i) ?: continue
                    val name = item.optString("name").trim().take(80)
                    val artist = item.optString("artist").trim().take(80)
                    val reason = item.optString("reason").trim().take(140)
                    val key = "$name|$artist".lowercase()
                    if (name.isNotBlank() && artist.isNotBlank() && seen.add(key)) {
                        add(AiRecommendation(name, artist, reason))
                    }
                    if (size >= limit.coerceIn(1, 30)) break
                }
            }.ifEmpty { throw IOException("DeepSeek 未返回有效推荐") }
        }
    }
}
