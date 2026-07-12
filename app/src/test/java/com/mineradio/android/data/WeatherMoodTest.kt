package com.mineradio.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherMoodTest {
    @Test
    fun rainCodeProducesRainMoodAndSeeds() {
        val mood = WeatherMood.fromWeather(
            weatherCode = 61,
            temperature = 18.0,
            apparentTemperature = 17.0,
            precipitation = 1.2,
            humidity = 80.0,
            windSpeed = 5.0,
            isDay = 1,
            hour = 14,
        )
        assertEquals("rain", mood.key)
        assertTrue(mood.title.contains("雨"))
        val seeds = WeatherMood.seedQueries(mood)
        assertTrue(seeds.any { it.contains("雨") || it.contains("陈奕迅") })
    }

    @Test
    fun nightClearBecomesNightMood() {
        val mood = WeatherMood.fromWeather(
            weatherCode = 0,
            temperature = 22.0,
            apparentTemperature = 22.0,
            precipitation = 0.0,
            humidity = 50.0,
            windSpeed = 3.0,
            isDay = 0,
            hour = 22,
        )
        assertTrue(mood.key.contains("night"))
        assertEquals("夜色电台", mood.title)
    }

    @Test
    fun weatherLabelMapsCommonCodes() {
        assertEquals("晴", WeatherMood.weatherLabel(0))
        assertEquals("雨", WeatherMood.weatherLabel(63))
        assertEquals("雷暴", WeatherMood.weatherLabel(95))
    }
}
