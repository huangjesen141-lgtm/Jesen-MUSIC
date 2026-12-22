package com.mineradio.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Open-Meteo weather + NetEase search seeds — mirrors Win `/api/weather/radio` without the desktop server.
 */
class WeatherRadioClient(
    private val http: OkHttpClient = sharedClient,
) {
    suspend fun buildRadio(
        search: suspend (String, Int) -> List<Song>,
        city: String = DEFAULT_CITY,
        lat: Double? = null,
        lon: Double? = null,
    ): Pair<WeatherSnapshot, List<Song>> = withContext(Dispatchers.IO) {
        val weather = runCatching { fetchWeather(city, lat, lon) }
            .getOrElse { fallbackWeather(city) }
        val seeds = WeatherMood.seedQueries(
            WeatherMood.Mood(
                key = weather.moodKey,
                title = weather.moodTitle,
                tagline = weather.moodTagline,
                keywords = weather.seedQueries,
            ),
        )
        val songs = collectSongs(search, seeds, weather.seedQueries)
        weather to songs
    }

    private suspend fun collectSongs(
        search: suspend (String, Int) -> List<Song>,
        seeds: List<String>,
        keywords: List<String>,
    ): List<Song> = coroutineScope {
        val queries = (seeds.take(4) + keywords.take(2)).distinct().take(6)
        val batches = queries.map { q ->
            async {
                runCatching { search(q, 6) }.getOrDefault(emptyList())
            }
        }.awaitAll()
        val seen = linkedSetOf<String>()
        buildList {
            batches.flatten().forEach { song ->
                val key = "${song.provider}:${song.id}"
                if (song.id.isNotBlank() && seen.add(key) && !isLowSignal(song)) {
                    add(song)
                }
            }
        }.take(18)
    }

    private fun fetchWeather(city: String, lat: Double?, lon: Double?): WeatherSnapshot {
        val location = if (lat != null && lon != null) {
            Location(city.ifBlank { "当前位置" }, lat, lon)
        } else {
            geocode(city.ifBlank { DEFAULT_CITY })
        }
        val url = HttpUrlBuilder(FORECAST_URL)
            .add("latitude", location.latitude.toString())
            .add("longitude", location.longitude.toString())
            .add(
                "current",
                "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation," +
                    "weather_code,cloud_cover,wind_speed_10m",
            )
            .add("forecast_days", "1")
            .add("timezone", "auto")
            .build()
        val body = getJson(url)
        val cur = body.optJSONObject("current") ?: JSONObject()
        val code = cur.optInt("weather_code").takeIf { cur.has("weather_code") }
        val temp = cur.optDouble("temperature_2m").takeIf { cur.has("temperature_2m") }
        val apparent = cur.optDouble("apparent_temperature").takeIf { cur.has("apparent_temperature") }
        val precip = cur.optDouble("precipitation").takeIf { cur.has("precipitation") }
        val humidity = cur.optDouble("relative_humidity_2m").takeIf { cur.has("relative_humidity_2m") }
        val wind = cur.optDouble("wind_speed_10m").takeIf { cur.has("wind_speed_10m") }
        val isDay = cur.optInt("is_day").takeIf { cur.has("is_day") }
        val mood = WeatherMood.fromWeather(code, temp, apparent, precip, humidity, wind, isDay)
        return WeatherSnapshot(
            locationName = location.name,
            label = WeatherMood.weatherLabel(code),
            temperature = temp,
            isDay = isDay?.let { it == 1 },
            moodKey = mood.key,
            moodTitle = mood.title,
            moodTagline = mood.tagline,
            seedQueries = mood.keywords,
            fallback = false,
        )
    }

    private fun geocode(city: String): Location {
        val url = HttpUrlBuilder(GEOCODE_URL)
            .add("name", city)
            .add("count", "1")
            .add("language", "zh")
            .add("format", "json")
            .build()
        val body = getJson(url)
        val first = body.optJSONArray("results")?.optJSONObject(0)
            ?: return Location(DEFAULT_CITY, DEFAULT_LAT, DEFAULT_LON)
        return Location(
            name = first.optString("name").ifBlank { city },
            latitude = first.optDouble("latitude", DEFAULT_LAT),
            longitude = first.optDouble("longitude", DEFAULT_LON),
        )
    }

    private fun fallbackWeather(city: String): WeatherSnapshot {
        val mood = WeatherMood.fromWeather(null, null, null, null, null, null, null)
        return WeatherSnapshot(
            locationName = city.ifBlank { DEFAULT_CITY },
            label = "天气暂不可用",
            temperature = null,
            isDay = null,
            moodKey = "fallback",
            moodTitle = "临时电台",
            moodTagline = "天气暂时没有回来，先放一组稳妥的歌",
            seedQueries = mood.keywords,
            fallback = true,
        )
    }

    private fun getJson(url: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("天气服务请求失败 (${response.code})")
            return runCatching { JSONObject(text) }.getOrElse { throw IOException("天气数据无效") }
        }
    }

    private fun isLowSignal(song: Song): Boolean {
        val text = "${song.name} ${song.artist}".lowercase()
        if (text.isBlank()) return true
        return LOW_SIGNAL.any { it.containsMatchIn(text) }
    }

    private data class Location(val name: String, val latitude: Double, val longitude: Double)

    /** Tiny query builder to avoid pulling android.net.Uri into unit tests. */
    private class HttpUrlBuilder(base: String) {
        private val parts = mutableListOf<String>()
        private val root = base
        fun add(key: String, value: String): HttpUrlBuilder {
            parts += "${encode(key)}=${encode(value)}"
            return this
        }
        fun build(): String = if (parts.isEmpty()) root else "$root?${parts.joinToString("&")}"
        private fun encode(value: String): String =
            java.net.URLEncoder.encode(value, Charsets.UTF_8.name())
    }

    companion object {
        private const val DEFAULT_CITY = "上海"
        private const val DEFAULT_LAT = 31.2304
        private const val DEFAULT_LON = 121.4737
        private const val GEOCODE_URL = "https://geocoding-api.open-meteo.com/v1/search"
        private const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
        private const val USER_AGENT = "MineradioAndroid/0.1"
        private val LOW_SIGNAL = listOf(
            Regex("suno|udio|人工智能|生成歌曲|ai歌曲|虚拟歌手|测试音频"),
            Regex("翻自|翻唱|cover|remix|伴奏|纯音乐|白噪音|助眠|asmr"),
        )
        private val sharedClient = OkHttpClient.Builder()
            .followSslRedirects(false)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
