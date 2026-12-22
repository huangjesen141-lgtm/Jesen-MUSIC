package com.mineradio.android.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import com.mineradio.android.data.MineradioApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

internal const val SESSION_ART_SIDE = 384

/** SystemUI cannot open remote artwork URIs. Supply a small embedded front cover instead. */
internal suspend fun sessionArtwork(context: Context, cover: String): ByteArray? {
    val url = MineradioApi.normalizeImageUrl(cover)
    if (url.isBlank()) return null
    val request = ImageRequest.Builder(context)
        .data(url)
        .size(SESSION_ART_SIDE, SESSION_ART_SIDE)
        .scale(Scale.FIT)
        .precision(Precision.EXACT)
        .allowHardware(false)
        .build()
    val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
    val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return null
    return withContext(Dispatchers.Default) {
        val bytes = ByteArrayOutputStream()
        if (bitmap.compress(Bitmap.CompressFormat.JPEG, 85, bytes) && bytes.size() in 1..192 * 1024) {
            bytes.toByteArray()
        } else null
    }
}
