package com.mineradio.android.data

import java.util.Calendar

/**
 * Pure weather → mood mapping, ported from Win `buildWeatherMood` / `weatherRadioSeedQueries`
 * so unit tests can cover radio seed selection without network.
 */
object WeatherMood {
    data class Mood(
        val key: String,
        val title: String,
        val tagline: String,
        val keywords: List<String>,
    )

    fun fromWeather(
        weatherCode: Int?,
        temperature: Double?,
        apparentTemperature: Double?,
        precipitation: Double?,
        humidity: Double?,
        windSpeed: Double?,
        isDay: Int?,
        hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    ): Mood {
        val code = weatherCode ?: -1
        val rain = precipitation ?: 0.0
        val hum = humidity ?: 0.0
        val wind = windSpeed ?: 0.0
        val feels = apparentTemperature ?: temperature
        val night = isDay == 0 || hour < 6 || hour >= 20
        val morning = hour in 5..10
        val dusk = hour in 17..19
        val isRain = rain > 0 || code in RAIN_CODES
        val isSnow = code in SNOW_CODES
        val isCloud = code in CLOUD_CODES
        val isStorm = code in STORM_CODES

        var mood = Mood(
            key = "clear",
            title = "晴朗电台",
            tagline = "让节奏亮一点，像窗边的光",
            keywords = listOf("轻快 华语", "city pop", "indie pop", "chill pop", "阳光 歌单"),
        )
        when {
            isStorm -> mood = Mood(
                key = "storm",
                title = "雷雨电台",
                tagline = "低频更厚，适合把世界关小一点",
                keywords = listOf("暗色 R&B", "trip hop", "夜晚 电子", "氛围 摇滚", "雨夜 歌单"),
            )
            isRain -> mood = Mood(
                key = "rain",
                title = "雨天电台",
                tagline = "留一点潮湿的空间给旋律",
                keywords = listOf("雨天 R&B", "lofi rainy", "华语 慢歌", "dream pop", "雨夜 歌单"),
            )
            isSnow || (feels != null && feels <= 3) -> mood = Mood(
                key = "snow",
                title = "冷空气电台",
                tagline = "干净、慢速、带一点冬天的颗粒感",
                keywords = listOf("冬天 民谣", "ambient piano", "日系 冬天", "indie folk", "安静 歌单"),
            )
            (feels != null && feels >= 31) || hum >= 78 -> mood = Mood(
                key = "humid",
                title = "闷热电台",
                tagline = "降低密度，留出一点呼吸",
                keywords = listOf("夏日 chill", "bossa nova", "city pop 夏天", "轻电子", "海边 歌单"),
            )
            isCloud -> mood = Mood(
                key = "cloudy",
                title = "阴天电台",
                tagline = "不急着明亮，先让声音变软",
                keywords = listOf("阴天 华语", "indie rock mellow", "neo soul", "chillhop", "独立 民谣"),
            )
        }

        when {
            night -> {
                val key = mood.key + "-night"
                val title = if (mood.key.startsWith("clear")) "夜色电台" else mood.title.replace("电台", "夜听")
                mood = mood.copy(
                    key = key,
                    title = title,
                    tagline = "音量放低一点，让夜色参与编曲",
                    keywords = (listOf("夜晚 R&B", "late night jazz", "ambient", "lofi sleep", "夜跑 歌单") + mood.keywords)
                        .distinct()
                        .take(7),
                )
            }
            morning -> {
                mood = mood.copy(
                    title = if (mood.key.startsWith("rain")) "雨晨电台" else "早晨电台",
                    keywords = (listOf("早晨 通勤", "morning acoustic", "清晨 indie", "轻快 华语") + mood.keywords)
                        .distinct()
                        .take(7),
                )
            }
            dusk -> {
                mood = mood.copy(
                    title = if (mood.key.startsWith("rain")) "黄昏雨声" else "黄昏电台",
                    keywords = (listOf("黄昏 city pop", "日落 歌单", "落日飞车", "soul pop") + mood.keywords)
                        .distinct()
                        .take(7),
                )
            }
        }

        if (wind >= 28) {
            mood = mood.copy(
                keywords = (listOf("公路 摇滚", "windy day playlist") + mood.keywords).distinct().take(7),
            )
        }
        return mood
    }

    fun seedQueries(mood: Mood): List<String> {
        val key = mood.key
        return when {
            key.contains("rain") || key.contains("storm") -> listOf(
                "陈奕迅 阴天快乐", "周杰伦 雨下一整晚", "孙燕姿 遇见", "林宥嘉 说谎", "毛不易 消愁",
            )
            key.contains("snow") || key.contains("cloudy") -> listOf(
                "陈奕迅 好久不见", "莫文蔚 阴天", "李健 贝加尔湖畔", "朴树 平凡之路", "蔡健雅 达尔文",
            )
            key.contains("humid") -> listOf(
                "落日飞车 My Jinji", "告五人 爱人错过", "夏日入侵企画 想去海边", "陈绮贞 旅行的意义", "王若琳 Lost in Paradise",
            )
            key.contains("night") -> listOf(
                "方大同 特别的人", "陶喆 爱很简单", "Frank Ocean Pink + White", "林忆莲 夜太黑", "Norah Jones Don't Know Why",
            )
            else -> listOf("孙燕姿 天黑黑", "周杰伦 晴天", "五月天 温柔", "陈奕迅 稳稳的幸福", "王菲")
        }
    }

    fun weatherLabel(code: Int?): String = when (code) {
        0 -> "晴"
        1, 2 -> "多云"
        3 -> "阴"
        45, 48 -> "雾"
        in 51..57 -> "毛毛雨"
        in 61..67 -> "雨"
        in 71..77 -> "雪"
        in 80..82 -> "阵雨"
        in 85..86 -> "阵雪"
        in 95..99 -> "雷暴"
        else -> "天气"
    }

    private val RAIN_CODES = setOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99)
    private val SNOW_CODES = setOf(71, 73, 75, 77, 85, 86)
    private val CLOUD_CODES = setOf(2, 3, 45, 48)
    private val STORM_CODES = setOf(95, 96, 99)
}
