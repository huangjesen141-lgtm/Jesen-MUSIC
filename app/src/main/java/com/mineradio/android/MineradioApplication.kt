package com.mineradio.android

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

class MineradioApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        CoroutineScope(Dispatchers.IO).launch {
            // Old installs may still have offline analysis files. Retry next launch on I/O failure.
            runCatching { removeLegacyBeatCache(filesDir) }
        }
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient { OkHttpClient.Builder().followSslRedirects(false).build() }
        .memoryCache {
            MemoryCache.Builder(this@MineradioApplication)
                .maxSizeBytes(14 * 1024 * 1024)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(64L * 1024 * 1024)
                .build()
        }
        .crossfade(120)
        .build()
}

/** Only walk the old directory. Neither the root nor nested links may redirect deletion. */
internal fun removeLegacyBeatCache(filesDir: File) {
    val legacy = filesDir.toPath().resolve("beatmaps")
    if (!Files.isDirectory(legacy, LinkOption.NOFOLLOW_LINKS)) return
    Files.walkFileTree(legacy, object : SimpleFileVisitor<Path>() {
        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            Files.deleteIfExists(file)
            return FileVisitResult.CONTINUE
        }

        override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
            if (exc != null) throw exc
            Files.deleteIfExists(dir)
            return FileVisitResult.CONTINUE
        }
    })
}
