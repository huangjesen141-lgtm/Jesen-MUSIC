package com.mineradio.android.lyrics

import com.mineradio.android.data.LyricLine
import com.mineradio.android.data.LyricWord
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object LyricParser {
    fun parseBest(yrc: String, lrc: String, fallbackText: String): List<LyricLine> {
        val yrcLines = parseYrc(yrc)
        val lrcLines = parseLrc(lrc)
        val picked = yrcLines.ifEmpty { lrcLines }
        return withFallback(picked, fallbackText)
    }

    fun parseLrc(text: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        val tag = Regex("""\[(\d{1,2}):(\d{1,2})(?:\.(\d{1,3}))?]""")
        text.lineSequence().forEach { rawLine ->
            val matches = tag.findAll(rawLine).toList()
            if (matches.isEmpty()) return@forEach
            val lyricText = rawLine.replace(tag, "").trim()
            if (lyricText.isBlank()) return@forEach
            matches.forEach { match ->
                result += LyricLine(
                    time = tagTimeToSeconds(
                        match.groupValues[1],
                        match.groupValues[2],
                        match.groupValues.getOrNull(3).orEmpty(),
                    ),
                    duration = 0f,
                    text = lyricText,
                    source = "lrc",
                )
            }
        }
        return finalizeDurations(result)
    }

    fun parseYrc(text: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        val lineRegex = Regex("""^\[(\d+),(\d+)](.*)$""")
        val wordRegex = Regex("""\((\d+),(\d+),\d+\)([^()]*)""")
        text.lineSequence().forEach { rawLine ->
            val lineMatch = lineRegex.find(rawLine) ?: return@forEach
            val lineStartMs = lineMatch.groupValues[1].toLongOrNull() ?: 0L
            val lineDurMs = lineMatch.groupValues[2].toLongOrNull() ?: 0L
            val body = lineMatch.groupValues[3]
            val words = mutableListOf<LyricWord>()
            val full = StringBuilder()

            wordRegex.findAll(body).forEach { wordMatch ->
                val rawText = wordMatch.groupValues[3].replace(Regex("""\s+"""), " ")
                if (rawText.isBlank()) return@forEach
                val rawStart = wordMatch.groupValues[1].toLongOrNull() ?: 0L
                val rawDuration = wordMatch.groupValues[2].toLongOrNull() ?: 0L
                val absoluteStartMs = if (rawStart >= lineStartMs - 500L) rawStart else lineStartMs + rawStart
                val c0 = full.length
                full.append(rawText)
                words += LyricWord(
                    text = rawText,
                    start = absoluteStartMs / 1000f,
                    duration = max(0.06f, rawDuration / 1000f),
                    charStart = c0,
                    charEnd = full.length,
                )
            }

            var fullText = if (full.isNotEmpty()) {
                full.toString()
            } else {
                body.replace(Regex("""\(\d+,\d+,\d+\)"""), "").replace(Regex("""\s+"""), " ")
            }
            val leading = fullText.takeWhile { it.isWhitespace() }.length
            fullText = fullText.replace(Regex("""\s+"""), " ").trim()
            if (fullText.isBlank()) return@forEach

            val normalizedWords = words.mapNotNull { word ->
                val c0 = (word.charStart - leading).coerceIn(0, fullText.length)
                val c1 = (word.charEnd - leading).coerceIn(c0, fullText.length)
                if (c1 <= c0) null else word.copy(charStart = c0, charEnd = c1)
            }

            result += LyricLine(
                time = lineStartMs / 1000f,
                duration = lineDurMs / 1000f,
                text = fullText,
                words = normalizedWords,
                charCount = fullText.length.coerceAtLeast(1),
                source = if (normalizedWords.isNotEmpty()) "yrc-word" else "yrc-line",
            )
        }
        return finalizeDurations(result)
    }

    fun findCurrentIndex(lines: List<LyricLine>, now: Float): Int {
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].time <= now + 0.05f) idx = i else break
        }
        return idx
    }

    fun lineProgress(line: LyricLine?, nextLine: LyricLine?, nowSeconds: Float, duration: Float): Float {
        if (line == null) return 0f
        val now = nowSeconds + if (line.words.isNotEmpty()) 0.030f else 0.020f
        if (line.words.isNotEmpty() && line.charCount > 0) {
            var last = 0f
            line.words.forEach { word ->
                val start = word.start
                val end = word.start + max(0.08f, word.duration)
                if (now < start) return last.coerceIn(0f, 1f)
                val local = if (now >= end) 1f else ((now - start) / max(0.08f, end - start)).coerceIn(0f, 1f)
                val p = (word.charStart + (word.charEnd - word.charStart) * local) / line.charCount
                last = max(last, p)
                if (now < end) return last.coerceIn(0f, 1f)
            }
            return 1f
        }
        val nextTime = if (nextLine != null && nextLine.time > line.time) {
            nextLine.time
        } else {
            min(if (duration > 0f) duration else now + 4f, line.time + if (line.duration > 0f) line.duration else 4.8f)
        }
        val span = max(0.75f, nextTime - line.time)
        val raw = ((now - line.time) / span).coerceIn(0f, 1f)
        return raw * raw * (3f - 2f * raw)
    }

    private fun tagTimeToSeconds(min: String, sec: String, frac: String): Float {
        var value = (min.toIntOrNull() ?: 0) * 60f + (sec.toIntOrNull() ?: 0)
        if (frac.isNotBlank()) {
            value += (frac.toIntOrNull() ?: 0) / 10f.pow(min(3, frac.length).toFloat())
        }
        return value
    }

    private fun finalizeDurations(input: List<LyricLine>): List<LyricLine> {
        val sorted = input.sortedBy { it.time }
        return sorted.mapIndexed { index, line ->
            val next = sorted.getOrNull(index + 1)
            val inferred = if (next != null && next.time > line.time) next.time - line.time else 4.8f
            line.copy(
                duration = (if (line.duration > 0f) line.duration else inferred).coerceIn(0.45f, 12f),
                charCount = line.charCount.coerceAtLeast(line.text.length.coerceAtLeast(1)),
            )
        }
    }

    private fun withFallback(lines: List<LyricLine>, fallbackText: String): List<LyricLine> {
        val valid = lines.filter { it.text.isNotBlank() }
        if (valid.isNotEmpty() && !valid.all { isNoLyricText(it.text) }) return valid
        val fallback = fallbackText.trim()
        if (fallback.isBlank()) return emptyList()
        return listOf(
            LyricLine(
                time = 0f,
                duration = 9999f,
                text = fallback,
                charCount = fallback.length.coerceAtLeast(1),
                source = "fallback",
                fallback = true,
            ),
        )
    }

    private fun isNoLyricText(text: String): Boolean {
        val compact = text.replace(Regex("""\s+"""), "")
            .replace(Regex("""[，,。.!！?？、~～]"""), "")
        return compact.isBlank() ||
            compact == "纯音乐请欣赏" ||
            compact == "暂无歌词" ||
            compact == "暂无歌词敬请期待" ||
            compact == "此歌曲为没有填词的纯音乐请您欣赏"
    }
}
