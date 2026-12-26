package com.tsukistudio.chessmate.vision

/** A single-channel image, 0..255. Plain arrays so the same code runs on the phone and in JVM tests. */
class GrayImage(val width: Int, val height: Int, val px: IntArray) {

    init {
        require(px.size == width * height) { "pixel buffer does not match ${width}x$height" }
    }

    fun at(x: Int, y: Int): Int = px[y * width + x]

    fun integral(): LongArray {
        val w = width
        val sat = LongArray((w + 1) * (height + 1))
        for (y in 0 until height) {
            var rowSum = 0L
            for (x in 0 until w) {
                rowSum += px[y * w + x]
                sat[(y + 1) * (w + 1) + (x + 1)] = sat[y * (w + 1) + (x + 1)] + rowSum
            }
        }
        return sat
    }

    companion object {
        fun fromArgb(argb: IntArray, width: Int, height: Int): GrayImage {
            val out = IntArray(width * height)
            for (i in out.indices) {
                val c = argb[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                out[i] = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
            }
            return GrayImage(width, height, out)
        }

        fun downscale(src: GrayImage, factor: Int): GrayImage {
            if (factor <= 1) return src
            val w = src.width / factor
            val h = src.height / factor
            val out = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    var sum = 0
                    for (dy in 0 until factor) {
                        val row = (y * factor + dy) * src.width
                        for (dx in 0 until factor) sum += src.px[row + x * factor + dx]
                    }
                    out[y * w + x] = sum / (factor * factor)
                }
            }
            return GrayImage(w, h, out)
        }
    }
}

/** Box-average sampling helpers built on a summed-area table. */
class Sampler(private val img: GrayImage) {
    private val sat = img.integral()
    private val w1 = img.width + 1

    fun mean(x0: Int, y0: Int, x1: Int, y1: Int): Double {
        val ax = x0.coerceIn(0, img.width - 1)
        val ay = y0.coerceIn(0, img.height - 1)
        val bx = x1.coerceIn(ax + 1, img.width)
        val by = y1.coerceIn(ay + 1, img.height)
        val sum = sat[by * w1 + bx] - sat[ay * w1 + bx] - sat[by * w1 + ax] + sat[ay * w1 + ax]
        return sum.toDouble() / ((bx - ax).toDouble() * (by - ay))
    }

    /** Resamples a rectangle into a size x size grid of box averages. */
    fun sample(x0: Double, y0: Double, size: Double, grid: Int): FloatArray {
        val out = FloatArray(grid * grid)
        val step = size / grid
        for (gy in 0 until grid) {
            for (gx in 0 until grid) {
                val ax = (x0 + gx * step).toInt()
                val ay = (y0 + gy * step).toInt()
                val bx = (x0 + (gx + 1) * step).toInt().coerceAtLeast(ax + 1)
                val by = (y0 + (gy + 1) * step).toInt().coerceAtLeast(ay + 1)
                out[gy * grid + gx] = mean(ax, ay, bx, by).toFloat()
            }
        }
        return out
    }
}
