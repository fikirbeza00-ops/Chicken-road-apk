
package com.example.chickenroadobserver

data class Roi(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun clamp() = Roi(
        left.coerceIn(0f, 1f),
        top.coerceIn(0f, 1f),
        right.coerceIn(0f, 1f),
        bottom.coerceIn(0f, 1f)
    )
}

object LaneConfig {

    // Initial estimate of the next lane.
    // Must be calibrated on the actual game screen.
    val nextLane = Roi(
        left = 0.34f,
        top = 0.24f,
        right = 0.50f,
        bottom = 0.82f
    )

    const val SWITCH_AT_PROGRESS = 0.50f

    const val STRATEGY1_TARGET_MS = 35L
    const val STRATEGY2_TARGET_MS = 30L
}
