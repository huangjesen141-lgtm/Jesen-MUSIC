package com.mineradio.android.player

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** Disk cache for offline beatmaps (Win `/api/beatmap/cache` lite). */
internal class BeatMapCache(context: Context) {
    private val dir = File(context.applicationContext.filesDir, "beatmaps").also { it.mkdirs() }

    fun load(key: String): BeatMap? {
        val file = fileFor(key) ?: return null
        if (!file.isFile) return null
        return runCatching {
            val o = JSONObject(file.readText())
            decode(o)
        }.getOrNull()
    }

    fun save(map: BeatMap) {
        if (map.frameCount < 8) return
        val file = fileFor(map.key) ?: return
        runCatching {
            file.writeText(encode(map).toString())
            trimOld(keep = 48)
        }
    }

    private fun fileFor(key: String): File? {
        if (key.isBlank()) return null
        val hash = sha1(key).take(24)
        val label = key.replace(Regex("[^a-zA-Z0-9_.-]"), "_").take(40).ifBlank { "bm" }
        return File(dir, "$label-$hash.json")
    }

    private fun trimOld(keep: Int) {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") } ?: return
        if (files.size <= keep) return
        files.sortedByDescending { it.lastModified() }
            .drop(keep)
            .forEach { it.delete() }
    }

    companion object {
        fun encode(map: BeatMap): JSONObject =
            JSONObject()
                .put("v", 1)
                .put("key", map.key)
                .put("hop", map.hopSec.toDouble())
                .put("dur", map.durationSec.toDouble())
                .put("bpm", map.bpm.toDouble())
                .put("src", map.source)
                .put("e", floatArrayJson(map.energy))
                .put("b", floatArrayJson(map.bass))
                .put("k", floatArrayJson(map.kicks))
                .put("ks", floatArrayJson(map.kickStrength))

        fun decode(o: JSONObject): BeatMap {
            val energy = jsonFloatArray(o.optJSONArray("e"))
            val bass = jsonFloatArray(o.optJSONArray("b"))
            return BeatMap(
                key = o.optString("key"),
                hopSec = o.optDouble("hop", 0.02).toFloat().coerceAtLeast(0.008f),
                energy = energy,
                bass = bass,
                kicks = jsonFloatArray(o.optJSONArray("k")),
                kickStrength = jsonFloatArray(o.optJSONArray("ks")),
                durationSec = o.optDouble("dur", 0.0).toFloat(),
                bpm = o.optDouble("bpm", 0.0).toFloat(),
                source = o.optString("src", "cache"),
            )
        }

        private fun floatArrayJson(arr: FloatArray): JSONArray {
            val j = JSONArray()
            // Quantize to 3 decimals to keep cache small.
            for (v in arr) j.put((Math.round(v * 1000f) / 1000.0))
            return j
        }

        private fun jsonFloatArray(arr: JSONArray?): FloatArray {
            if (arr == null || arr.length() == 0) return FloatArray(0)
            return FloatArray(arr.length()) { i -> arr.optDouble(i, 0.0).toFloat() }
        }

        private fun sha1(text: String): String {
            val md = MessageDigest.getInstance("SHA-1")
            val bytes = md.digest(text.toByteArray())
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
