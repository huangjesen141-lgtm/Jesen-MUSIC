package com.mineradio.android.gesture

/**
 * Portrait front-camera hand state for cover lattice coupling (Win `cam:gesture` mobile form).
 *
 * Coordinates: [palmX]/[palmY] in **screen-normalized** space (0..1),
 * X already mirrored so moving hand left pushes lattice left.
 */
data class HandGestureSnapshot(
    val active: Boolean = false,
    val palmX: Float = 0.5f,
    val palmY: Float = 0.5f,
    /** 0 = fist / closed, 1 = open palm. */
    val open: Float = 0f,
    /** 0 = no pinch, 1 = thumb-index pinched. */
    val pinch: Float = 0f,
    /** Human-readable status for HUD. */
    val label: String = "关闭",
    val tracking: Boolean = false,
) {
    companion object {
        val OFF = HandGestureSnapshot()
    }
}
