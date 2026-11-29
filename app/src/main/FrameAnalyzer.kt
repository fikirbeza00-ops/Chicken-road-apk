
package com.example.chickenroadobserver

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

enum class Phase {
    STRATEGY_1_ANY_CANDIDATE,
    STRATEGY_2_RED_ONLY
}

data class Detection(
    val phase: Phase,
    val candidateFound: Boolean,
    val redFound: Boolean,
    val confidence: Float,
    val processingMs: Long,
    val message: String
)

class FrameAnalyzer {

    fun analyze(
        bitmap: Bitmap,
        progress: Float
    ): Detection {

        val started = System.nanoTime()

        val roi = LaneConfig.nextLane.clamp()

        val x0 = (bitmap.width * roi.left)
            .toInt().coerceIn(0, bitmap.width - 1)

        val x1 = (bitmap.width * roi.right)
            .toInt().coerceIn(x0 + 1, bitmap.width)

        val y0 = (bitmap.height * roi.top)
            .toInt().coerceIn(0, bitmap.height - 1)

        val y1 = (bitmap.height * roi.bottom)
            .toInt().coerceIn(y0 + 1, bitmap.height)

        var sampled = 0
        var red = 0
        var saturated = 0

        val step = max(
            2,
            min(bitmap.width, bitmap.height) / 240
        )

        var y = y0

        while (y < y1) {

            var x = x0

            while (x < x1) {

                val c = bitmap.getPixel(x, y)

                val r = (c shr 16) and 255
                val g = (c shr 8) and 255
                val b = c and 255

                val mx = max(r, max(g, b))
                val mn = min(r, min(g, b))
                val delta = mx - mn

                sampled++

                // Red vehicle color candidate
                if (
                    r > 115 &&
                    r > g * 1.35 &&
                    r > b * 1.25 &&
                    delta > 55
                ) {
                    red++
                }

                if (mx > 105 && delta > 65) {
                    saturated++
                }

                x += step
            }

            y += step
        }

        val redRatio =
            if (sampled == 0) 0f
            else red.toFloat() / sampled

        val colorRatio =
            if (sampled == 0) 0f
            else saturated.toFloat() / sampled

        val phase =
            if (progress < LaneConfig.SWITCH_AT_PROGRESS)
                Phase.STRATEGY_1_ANY_CANDIDATE
            else
                Phase.STRATEGY_2_RED_ONLY

        val redFound = redRatio >= 0.012f
        val candidate = colorRatio >= 0.035f

        val found =
            if (phase == Phase.STRATEGY_1_ANY_CANDIDATE)
                candidate
            else
                redFound

        val elapsed =
            (System.nanoTime() - started) / 1_000_000L

        val label = when (phase) {

            Phase.STRATEGY_1_ANY_CANDIDATE ->
                "Strategy 1: next-lane visual candidate"

            Phase.STRATEGY_2_RED_ONLY ->
                "Strategy 2: red-pixel candidate in next lane"
        }

        return Detection(
            phase = phase,
            candidateFound = found,
            redFound = redFound,
            confidence = if (
                phase == Phase.STRATEGY_2_RED_ONLY
            ) redRatio else colorRatio,
            processingMs = elapsed,
            message = if (found)
                "$label detected — inspect manually"
            else
                "$label not detected"
        )
    }
}
