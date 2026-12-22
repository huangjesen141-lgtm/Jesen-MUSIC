package com.mineradio.android.ui

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import com.mineradio.android.data.MineradioApi.Companion.normalizeImageUrl
import com.mineradio.android.lyrics.LyricParser
import com.mineradio.android.player.MineradioUiState
import com.mineradio.android.player.shouldAnimateStage
import com.mineradio.android.player.stageVisible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.min

@Composable
fun LyricsStage(state: MineradioUiState, modifier: Modifier = Modifier) {
    val song = state.currentSong ?: return
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val active = state.shouldAnimateStage(lifecycleState == Lifecycle.State.RESUMED)
    val requests = remember { CoverRequests() }
    val token = remember(song.provider, song.id, song.cover) { requests.begin() }
    var cover by remember(token) { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(token) {
        val coverUrl = normalizeImageUrl(song.cover)
        if (coverUrl.isBlank()) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(coverUrl)
            .size(COVER_SIDE, COVER_SIDE)
            .scale(Scale.FIT)
            .precision(Precision.EXACT)
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return@LaunchedEffect
        val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        val square = withContext(Dispatchers.Default) { squareArtwork(bitmap) }
        if (isActive && requests.accepts(token)) cover = square
    }

    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        val square = Modifier.fillMaxWidth().aspectRatio(1f)
        if (failed) {
            FallbackArtwork(cover, Color(state.palette.secondary), square)
        } else {
            key(lifecycle) {
                AndroidView(
                    factory = { ctx ->
                        GpuStageView(ctx).apply {
                            hostLifecycle = lifecycle
                            onFallback = { failed = true }
                        }
                    },
                    modifier = square,
                    update = { view ->
                        view.bind(
                            token, cover, state.palette, state.rhythmMode, active,
                            state.positionUs, state.positionAnchorNs, state.playbackSpeed,
                        )
                    },
                )
            }
        }
        if (state.stageVisible(lifecycleState == Lifecycle.State.RESUMED)) {
            LyricTextLayer(state, active)
        }
    }
}

// Coil normally delivers an upload-ready square. Convert unusual aspect ratios/configs once.
private fun squareArtwork(source: Bitmap): Bitmap {
    if (source.width == COVER_SIDE && source.height == COVER_SIDE && source.config == Bitmap.Config.ARGB_8888) {
        return source
    }
    val side = min(source.width, source.height)
    val x = (source.width - side) / 2
    val y = (source.height - side) / 2
    val target = Bitmap.createBitmap(COVER_SIDE, COVER_SIDE, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(target).drawBitmap(
        source,
        android.graphics.Rect(x, y, x + side, y + side),
        android.graphics.Rect(0, 0, COVER_SIDE, COVER_SIDE),
        android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG),
    )
    return target
}

@Composable
private fun FallbackArtwork(cover: Bitmap?, accent: Color, modifier: Modifier = Modifier) {
    Box(modifier.background(accent.copy(alpha = 0.22f))) {
        if (cover != null) {
            Image(remember(cover) { cover.asImageBitmap() }, null, Modifier.fillMaxSize(), alpha = 0.58f)
        }
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x66000000), Color.Black))))
    }
}

@Composable
private fun LyricTextLayer(state: MineradioUiState, active: Boolean) {
    val line = state.currentLyric?.text ?: state.currentSong?.name.orEmpty()
    val display = remember(state.currentSong?.id, state.lyricIndex, line) {
        LyricDisplay(state.currentSong?.id, state.lyricIndex, line)
    }
    AnimatedContent(
        targetState = display,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
        label = "stageLyricChange",
    ) { item ->
        LyricDisplayLine(item.text, state, active && item == display, item == display)
    }
}

private data class LyricDisplay(val songId: String?, val index: Int, val text: String)

@Composable
private fun LyricDisplayLine(text: String, state: MineradioUiState, active: Boolean, current: Boolean) {
    // Only the draw phase reads the frame clock. Pauses and seeks use the latest exact anchor.
    var frameNs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(active) {
        if (active) while (isActive) withFrameNanos { frameNs = it }
    }
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val layout = remember(measurer, text, state.palette) {
        val size = when {
            text.length > 42 -> 32.sp
            text.length > 26 -> 36.sp
            else -> 42.sp
        }
        measurer.measure(
            text = AnnotatedString(text),
            style = TextStyle(
                color = Color(state.palette.primary),
                fontSize = size,
                fontWeight = FontWeight.Black,
                shadow = Shadow(Color.Black.copy(alpha = 0.95f), Offset.Zero, 14f),
            ),
            softWrap = false,
            maxLines = 1,
        )
    }
    val highlight = remember(state.palette, layout) {
        Brush.horizontalGradient(
            listOf(Color(state.palette.highlight), Color(state.palette.glow), Color.White),
            endX = layout.size.width.toFloat().coerceAtLeast(1f),
        )
    }
    Canvas(Modifier.fillMaxWidth().height(112.dp)) {
        val nowUs = if (active) {
            stagePositionUs(state.positionUs, state.positionAnchorNs, state.playbackSpeed, frameNs)
        } else -1L
        val progress = when {
            !current -> 1f
            nowUs < 0L -> state.lyricProgress
            else -> LyricParser.lineProgress(
                state.currentLyric, state.nextLyric, nowUs / 1_000_000f, state.playback.duration,
            )
        }
        val edge = min(12.dp.toPx(), size.width * 0.5f)
        val width = layout.size.width.toFloat()
        val x = lyricHorizontalOffset(size.width, width, progress, edge)
        val origin = Offset(x, (size.height - layout.size.height) / 2f - 8.dp.toPx())
        clipRect(left = edge, right = size.width - edge) {
            drawText(layout, topLeft = origin)
            val right = lyricHighlightRight(x, width, progress, size.width, edge)
            if (right > edge) clipRect(left = edge, right = right) {
                drawText(layout, brush = highlight, topLeft = origin)
            }
        }
    }
}
