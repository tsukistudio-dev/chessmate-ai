package com.tsukistudio.chessmate.vision

data class BoardRect(
    val x: Int,
    val y: Int,
    val size: Int,
    val score: Double,
    /** True when the top-left square is the light one. */
    val lightTopLeft: Boolean
)

/**
 * Finds the chessboard in a screenshot.
 *
 * A chessboard is the one large region whose 8x8 grid alternates bright and dark. So instead of
 * template-matching a particular site's layout, the detector scores candidate squares by how
 * strongly their 64 cells alternate, then refines around the best candidate. That works for any
 * board theme, any piece set and any site, as long as the board is roughly axis-aligned on screen.
 */
class BoardDetector(
    private val minSizeFraction: Double = 0.30,
    private val minScore: Double = 0.42
) {

    fun detect(img: GrayImage): BoardRect? {
        val factor = maxOf(1, minOf(img.width, img.height) / 400)
        val small = GrayImage.downscale(img, factor)
        val sampler = Sampler(small)
        val limit = minOf(small.width, small.height)
        val minSize = (limit * minSizeFraction).toInt().coerceAtLeast(24)

        var best = scan(sampler, small.width, small.height, minSize, limit - 1, 12, 12, null)
        if (best == null) return null

        // Refine twice around the winner: +-12 at step 4, then +-4 at step 1.
        best = scan(sampler, small.width, small.height, minSize, limit - 1, 4, 4, best)
        best = scan(sampler, small.width, small.height, minSize, limit - 1, 1, 1, best)

        val refined = best ?: return null
        if (refined.score < minScore) return null
        return BoardRect(
            x = refined.x * factor,
            y = refined.y * factor,
            size = refined.size * factor,
            score = refined.score,
            lightTopLeft = refined.lightTopLeft
        )
    }

    private fun scan(
        sampler: Sampler,
        width: Int,
        height: Int,
        minSize: Int,
        maxSize: Int,
        step: Int,
        sizeStep: Int,
        around: BoardRect?
    ): BoardRect? {
        var best: BoardRect? = null
        var bestScore = 0.0

        val xRange: IntProgression
        val yRange: IntProgression
        val sRange: IntProgression
        if (around != null) {
            xRange = (around.x - 12 * step).coerceAtLeast(0)..(around.x + 12 * step).coerceAtMost(width - minSize) step step
            yRange = (around.y - 12 * step).coerceAtLeast(0)..(around.y + 12 * step).coerceAtMost(height - minSize) step step
            sRange = (around.size - 12 * step).coerceAtLeast(minSize)..(around.size + 12 * step).coerceAtMost(maxSize) step step
        } else {
            xRange = 0..(width - minSize) step step
            yRange = 0..(height - minSize) step step
            sRange = minSize..maxSize step sizeStep
        }

        for (s in sRange) {
            if (s < minSize || s > maxSize) continue
            for (y in yRange) {
                if (y + s > height) continue
                for (x in xRange) {
                    if (x + s > width) continue
                    val scored = score(sampler, x, y, s) ?: continue
                    if (scored.first > bestScore) {
                        bestScore = scored.first
                        best = BoardRect(x, y, s, scored.first, scored.second)
                    }
                }
            }
        }
        return best
    }

    /** Returns (score, lightTopLeft) or null when the region has no usable contrast. */
    private fun score(sampler: Sampler, x: Int, y: Int, size: Int): Pair<Double, Boolean>? {
        val cell = size / 8.0
        if (cell < 3.0) return null
        var sum = 0.0
        var sumSq = 0.0
        var alt = 0.0
        var min = 255.0
        var max = 0.0
        for (gy in 0 until 8) {
            for (gx in 0 until 8) {
                val m = sampler.mean(
                    (x + gx * cell).toInt(), (y + gy * cell).toInt(),
                    (x + (gx + 1) * cell).toInt(), (y + (gy + 1) * cell).toInt()
                )
                sum += m
                sumSq += m * m
                val sign = if ((gx + gy) % 2 == 0) 1.0 else -1.0
                alt += sign * m
                if (m < min) min = m
                if (m > max) max = m
            }
        }
        val n = 64.0
        val mean = sum / n
        val variance = (sumSq / n) - mean * mean
        if (variance <= 0.0) return null
        val stdev = kotlin.math.sqrt(variance)
        if (max - min < 14.0) return null
        val score = kotlin.math.abs(alt) / (n * stdev)
        return score to (alt > 0)
    }
}
