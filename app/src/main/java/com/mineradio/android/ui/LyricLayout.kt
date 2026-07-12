package com.mineradio.android.ui

internal fun lyricHorizontalOffset(
    viewportWidth: Float,
    textWidth: Float,
    progress: Float,
    edgeInset: Float,
): Float {
    val available = (viewportWidth - edgeInset * 2f).coerceAtLeast(0f)
    if (textWidth <= available) return (viewportWidth - textWidth) / 2f
    val normalized = ((progress.coerceIn(0f, 1f) - 0.08f) / 0.84f).coerceIn(0f, 1f)
    val eased = normalized * normalized * (3f - 2f * normalized)
    val start = edgeInset
    val end = viewportWidth - edgeInset - textWidth
    return start + (end - start) * eased
}

internal fun lyricHighlightRight(
    textOffset: Float,
    textWidth: Float,
    progress: Float,
    viewportWidth: Float,
    edgeInset: Float,
): Float = (textOffset + textWidth * progress.coerceIn(0f, 1f))
    .coerceIn(edgeInset, viewportWidth - edgeInset)
