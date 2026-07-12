package com.mineradio.android.player

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Offline decode of a stream URL → energy frames → [BeatMap].
 * Uses MediaExtractor + MediaCodec (no extra native deps).
 */
object BeatMapOfflineAnalyzer {
    private const val MAX_ANALYZE_SEC = 8f * 60f
    private const val HOP_SEC = BeatFrameBuffer.DEFAULT_HOP_SEC
    private const val TIMEOUT_US = 8_000L

    suspend fun analyze(
        key: String,
        url: String,
        maxSec: Float = MAX_ANALYZE_SEC,
    ): BeatMap? = withContext(Dispatchers.IO) {
        if (url.isBlank() || key.isBlank()) return@withContext null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(
                url,
                mapOf(
                    "User-Agent" to USER_AGENT,
                    "Referer" to "https://music.163.com/",
                ),
            )
            val track = selectAudioTrack(extractor) ?: return@withContext null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext null
            if (!mime.startsWith("audio/")) return@withContext null

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val sampleRate = format.intOr(MediaFormat.KEY_SAMPLE_RATE, 44_100)
            val channelCount = format.intOr(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceIn(1, 8)
            val hopSamples = max(64, (sampleRate * HOP_SEC).toInt())
            val maxSamples = (sampleRate * maxSec.coerceIn(30f, MAX_ANALYZE_SEC)).toLong()

            val lowBuf = ArrayList<Float>( (maxSec / HOP_SEC).toInt() + 8 )
            val hitBuf = ArrayList<Float>( lowBuf.size )

            var lowPass = 0f
            var frameSum = 0.0
            var framePeak = 0f
            var frameCount = 0
            var totalSamples = 0L
            var inputDone = false
            var outputDone = false
            val bufferInfo = MediaCodec.BufferInfo()

            while (!outputDone && coroutineContext.isActive) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)
                        if (inBuf == null) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            inBuf.clear()
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime
                                codec.queueInputBuffer(inIndex, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                    outIndex >= 0 -> {
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                        val outBuf = codec.getOutputBuffer(outIndex)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.order(ByteOrder.nativeOrder())
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val pcmEncoding = currentPcmEncoding(codec)
                            val samplesInChunk = when (pcmEncoding) {
                                ENCODING_PCM_FLOAT -> bufferInfo.size / (4 * channelCount)
                                else -> bufferInfo.size / (2 * channelCount)
                            }
                            var i = 0
                            while (i < samplesInChunk && totalSamples < maxSamples) {
                                val mono = when (pcmEncoding) {
                                    ENCODING_PCM_FLOAT -> {
                                        var sum = 0f
                                        repeat(channelCount) { sum += outBuf.float }
                                        sum / channelCount
                                    }
                                    else -> {
                                        var sum = 0f
                                        repeat(channelCount) { sum += outBuf.short / 32768f }
                                        sum / channelCount
                                    }
                                }
                                // One-pole lowpass ~ bass emphasis + full-band peak.
                                lowPass += (mono - lowPass) * 0.08f
                                val low = abs(lowPass)
                                frameSum += mono * mono
                                if (low > framePeak) framePeak = low
                                // also track absolute peak of raw for hit
                                val peak = abs(mono)
                                if (peak > framePeak) framePeak = max(framePeak, peak * 0.85f + low * 0.15f)
                                frameCount++
                                totalSamples++
                                if (frameCount >= hopSamples) {
                                    val rms = sqrt(frameSum / frameCount).toFloat()
                                    lowBuf += lowPassEnergy(framePeak, rms)
                                    hitBuf += rms
                                    frameSum = 0.0
                                    framePeak = 0f
                                    frameCount = 0
                                }
                                i++
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (totalSamples >= maxSamples) {
                            outputDone = true
                        }
                    }
                }
                ensureActive()
            }
            if (frameCount > 8) {
                val rms = sqrt(frameSum / frameCount).toFloat()
                lowBuf += lowPassEnergy(framePeak, rms)
                hitBuf += rms
            }
            if (lowBuf.size < 16) return@withContext null
            val low = lowBuf.toFloatArray()
            val hit = hitBuf.toFloatArray()
            BeatMapBuilder.build(
                key = key,
                lowEnergy = low,
                hitEnergy = hit,
                hopSec = HOP_SEC,
                source = "offline",
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun lowPassEnergy(peak: Float, rms: Float): Float =
        (peak * 0.55f + rms * 0.45f).coerceAtLeast(0f)

    private fun selectAudioTrack(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return null
    }

    private fun MediaFormat.intOr(key: String, default: Int): Int =
        if (containsKey(key)) getInteger(key) else default

    private fun currentPcmEncoding(codec: MediaCodec): Int {
        return try {
            val fmt = codec.outputFormat
            if (Build.VERSION.SDK_INT >= 24 && fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                fmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                ENCODING_PCM_16BIT
            }
        } catch (_: Exception) {
            ENCODING_PCM_16BIT
        }
    }

    // Mirror android.media.AudioFormat constants without hard dependency edge cases.
    private const val ENCODING_PCM_16BIT = 2
    private const val ENCODING_PCM_FLOAT = 4

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
}
