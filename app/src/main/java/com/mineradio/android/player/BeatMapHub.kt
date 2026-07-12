package com.mineradio.android.player

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicReference

/**
 * Process-scoped beatmap coordinator: cache → offline pre-analysis → progressive fill.
 */
object BeatMapHub {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val current = AtomicReference<BeatMap?>(null)
    private val progressive = BeatFrameBuffer()
    private var analyzeJob: Job? = null
    private var activeKey: String? = null
    private var cache: BeatMapCache? = null
    @Volatile private var ready = false

    fun ensureInitialized(context: Context) {
        if (cache == null) {
            synchronized(this) {
                if (cache == null) cache = BeatMapCache(context.applicationContext)
            }
        }
    }

    fun currentMap(): BeatMap? = current.get()

    fun isReady(): Boolean = ready && current.get() != null

    fun sample(timeSec: Float): BeatDrive {
        val map = current.get() ?: return BeatDrive.IDLE
        return map.sample(timeSec)
    }

    /**
     * Begin analysis for [key] using [url]. Cache hits apply immediately;
     * otherwise offline decode runs and progressive live frames fill the gap.
     */
    fun request(context: Context, key: String, url: String) {
        ensureInitialized(context)
        if (key.isBlank() || url.isBlank()) return
        if (activeKey == key && (ready || analyzeJob?.isActive == true)) return

        analyzeJob?.cancel()
        activeKey = key
        ready = false
        progressive.clear()
        current.set(null)

        val cached = cache?.load(key)
        if (cached != null && cached.frameCount >= 16) {
            current.set(cached)
            ready = true
            return
        }

        analyzeJob = scope.launch {
            val map = BeatMapOfflineAnalyzer.analyze(key, url)
            mutex.withLock {
                if (activeKey != key) return@withLock
                if (map != null && map.frameCount >= 16) {
                    current.set(map)
                    ready = true
                    cache?.save(map)
                } else {
                    // Fall back to whatever progressive capture we have so far.
                    promoteProgressive(key, source = "progressive", markReady = true)
                }
            }
        }
    }

    fun clear() {
        analyzeJob?.cancel()
        activeKey = null
        ready = false
        progressive.clear()
        current.set(null)
    }

    /** Live PCM hop frame — builds progressive map when offline not ready. */
    fun pushLiveFrame(rms: Float, bass: Float) {
        if (ready) return
        val key = activeKey ?: return
        progressive.push(rms, bass)
        // Promote every ~2s of audio so stage can already kick.
        if (progressive.frameCount > 0 && progressive.frameCount % 100 == 0) {
            promoteProgressive(key, source = "progressive")
        }
    }

    private fun promoteProgressive(key: String, source: String, markReady: Boolean = false) {
        val (hit, low) = progressive.toEnergyArrays()
        // Builder expects low + hit; progressive stores energy as hit-ish and bass as low.
        if (hit.size < 24) return
        val map = BeatMapBuilder.build(
            key = key,
            lowEnergy = low,
            hitEnergy = hit,
            hopSec = progressive.hopSec,
            source = source,
        )
        if (map.frameCount >= 24) {
            current.set(map)
            if (markReady || source == "offline") ready = true
        }
    }
}
