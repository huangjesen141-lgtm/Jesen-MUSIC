package com.mineradio.android.ui

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mineradio.android.player.MineradioUiState

/**
 * Stage shell: heavy raster work lives in [StageRenderView] (Choreographer, no Compose
 * recomposition per frame). Only lyric text stays in Compose.
 */
@Composable
fun LyricsStage(state: MineradioUiState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val coverUrl = state.currentSong?.cover
    val quality = state.visualFx.quality
    var coverBitmap by remember(coverUrl, quality.coverSourceSize) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(coverUrl, quality.coverSourceSize) {
        if (coverUrl.isNullOrBlank()) {
            coverBitmap = null
            return@LaunchedEffect
        }
        val loader = ImageLoader(context)
        val req = ImageRequest.Builder(context)
            .data(coverUrl)
            .allowHardware(false)
            .size(quality.coverSourceSize)
            .build()
        val result = loader.execute(req)
        coverBitmap = if (result is SuccessResult) {
            (result.drawable as? BitmapDrawable)?.bitmap
        } else {
            null
        }
    }

    val beat = state.beatPulse.coerceIn(0f, 1.35f)
    val primary = Color(state.palette.primary)
    val highlight = Color(state.palette.highlight)
    val glow = Color(state.palette.glow)

    Box(modifier) {
        AndroidView(
            factory = { ctx -> StageRenderView(ctx) },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                view.bind(
                    coverBitmap = coverBitmap,
                    coverUrl = coverUrl,
                    settings = state.visualFx,
                    primaryArgb = state.palette.primary,
                    secondaryArgb = state.palette.secondary,
                    highlightArgb = state.palette.highlight,
                    glowArgb = state.palette.glow,
                    lyricProgress = state.lyricProgress,
                    playbackTimeSec = state.playback.time,
                    playing = state.playback.playing,
                )
            },
        )
        LyricTextLayer(
            state = state,
            primary = primary,
            highlight = highlight,
            glow = glow,
            beat = beat * state.visualFx.clampedIntensity,
            lyricGlowEnabled = state.visualFx.lyricGlowEnabled,
            cinemaOffset = if (state.visualFx.cinemaShake) {
                Offset(
                    x = kotlin.math.sin(state.playback.time * 2.4f + beat * 3f) * (2.2f + beat * 3.5f),
                    y = kotlin.math.cos(state.playback.time * 1.8f) * (1.6f + beat * 2.0f),
                )
            } else {
                Offset.Zero
            },
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun LyricTextLayer(
    state: MineradioUiState,
    primary: Color,
    highlight: Color,
    glow: Color,
    beat: Float,
    lyricGlowEnabled: Boolean,
    cinemaOffset: Offset,
    modifier: Modifier = Modifier,
) {
    val line = state.currentLyric?.text ?: state.currentSong?.name ?: "Jesen'MUSIC"
    val display = LyricDisplay(
        key = "${state.currentSong?.id.orEmpty()}:${state.lyricIndex}:$line",
        text = line,
    )
    val progressByLine = remember { mutableStateMapOf<String, Float>() }
    SideEffect {
        progressByLine[display.key] = state.lyricProgress
        if (progressByLine.size > 8) {
            progressByLine.keys.filter { it != display.key }.take(progressByLine.size - 8).forEach(progressByLine::remove)
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .offset {
                IntOffset(
                    x = (cinemaOffset.x / 3f).toInt(),
                    y = (cinemaOffset.y / 3f).toInt(),
                )
            }
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = display,
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
            transitionSpec = { desktopStyleLyricTransition() },
            label = "stageLyricChange",
        ) {
            LyricDisplayLine(
                text = it.text,
                progress = progressByLine[it.key] ?: 0f,
                primary = primary,
                highlight = highlight,
                glow = glow,
                beat = if (it.key == display.key) beat else 0f,
                lyricGlowEnabled = lyricGlowEnabled,
            )
        }
    }
}

private data class LyricDisplay(
    val key: String,
    val text: String,
)

private fun desktopStyleLyricTransition(): ContentTransform {
    val enter = fadeIn(tween(320, delayMillis = 120, easing = FastOutSlowInEasing)) +
        slideInVertically(tween(440, delayMillis = 120, easing = FastOutSlowInEasing)) { it } +
        scaleIn(tween(440, delayMillis = 120, easing = FastOutSlowInEasing), initialScale = 0.88f)
    val exit = fadeOut(tween(220, easing = FastOutSlowInEasing)) +
        slideOutVertically(tween(300, easing = FastOutSlowInEasing)) { -it } +
        scaleOut(tween(300, easing = FastOutSlowInEasing), targetScale = 0.92f)
    return enter.togetherWith(exit)
}

@Composable
private fun LyricDisplayLine(
    text: String,
    progress: Float,
    primary: Color,
    highlight: Color,
    glow: Color,
    beat: Float,
    lyricGlowEnabled: Boolean,
) {
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 115, easing = LinearEasing),
        label = "lyricProgress",
    )
    val smoothBeat by animateFloatAsState(
        targetValue = beat,
        animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
        label = "lyricBeat",
    )
    val textMeasurer = rememberTextMeasurer(cacheSize = 16)
    val textSize = when {
        text.length > 42 -> 32.sp
        text.length > 26 -> 36.sp
        else -> 42.sp
    }
    val glowAlpha = if (lyricGlowEnabled) 0.58f else 0.18f
    val hiGlowAlpha = if (lyricGlowEnabled) 0.82f else 0.28f
    val baseStyle = TextStyle(
        color = primary,
        fontSize = textSize,
        fontWeight = FontWeight.Black,
        shadow = Shadow(
            color = glow.copy(alpha = glowAlpha),
            offset = Offset.Zero,
            blurRadius = if (lyricGlowEnabled) 20f else 8f,
        ),
    )
    val baseLayout = remember(text, baseStyle) {
        textMeasurer.measure(
            text = AnnotatedString(text),
            style = baseStyle,
            softWrap = false,
            maxLines = 1,
        )
    }
    val highlightStyle = remember(text, textSize, highlight, glow, lyricGlowEnabled) {
        baseStyle.copy(
            brush = Brush.horizontalGradient(listOf(highlight, glow, Color.White)),
            shadow = Shadow(
                color = highlight.copy(alpha = hiGlowAlpha),
                offset = Offset.Zero,
                blurRadius = if (lyricGlowEnabled) 28f else 10f,
            ),
        )
    }
    val highlightLayout = remember(text, highlightStyle) {
        textMeasurer.measure(
            text = AnnotatedString(text),
            style = highlightStyle,
            softWrap = false,
            maxLines = 1,
        )
    }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(112.dp),
    ) {
        val edge = 12.dp.toPx()
        val textWidth = baseLayout.size.width.toFloat()
        val textHeight = baseLayout.size.height.toFloat()
        val x = lyricHorizontalOffset(size.width, textWidth, smoothProgress, edge)
        val y = (size.height - textHeight) / 2f - 8.dp.toPx() - smoothBeat * 10.dp.toPx()
        clipRect(left = edge, top = 0f, right = size.width - edge, bottom = size.height) {
            drawText(baseLayout, topLeft = Offset(x, y))
            val highlightRight = lyricHighlightRight(x, textWidth, smoothProgress, size.width, edge)
            if (highlightRight > edge) {
                clipRect(left = edge, top = 0f, right = highlightRight, bottom = size.height) {
                    drawText(highlightLayout, topLeft = Offset(x, y))
                }
            }
        }
    }
}
