package com.tsukistudio.chessmate.vision

import com.tsukistudio.chessmate.chess.BISHOP
import com.tsukistudio.chessmate.chess.BLACK
import com.tsukistudio.chessmate.chess.EMPTY
import com.tsukistudio.chessmate.chess.KING
import com.tsukistudio.chessmate.chess.KNIGHT
import com.tsukistudio.chessmate.chess.PAWN
import com.tsukistudio.chessmate.chess.QUEEN
import com.tsukistudio.chessmate.chess.ROOK
import com.tsukistudio.chessmate.chess.WHITE
import com.tsukistudio.chessmate.chess.makePiece

/**
 * The twelve piece templates: six shapes in each colour, stored as 32x32 luminance maps with the
 * piece over a neutral grey background, so the comparison keeps the internal detail that tells a
 * rook from a bishop and a white piece from a black one.
 */
class Templates private constructor(val shapes: List<FloatArray>, val pieces: IntArray) {

    companion object {
        const val SIZE = 32
        private const val BYTES_PER_TEMPLATE = SIZE * SIZE
        private val CYCLE = intArrayOf(
            makePiece(WHITE, PAWN), makePiece(WHITE, KNIGHT), makePiece(WHITE, BISHOP),
            makePiece(WHITE, ROOK), makePiece(WHITE, QUEEN), makePiece(WHITE, KING),
            makePiece(BLACK, PAWN), makePiece(BLACK, KNIGHT), makePiece(BLACK, BISHOP),
            makePiece(BLACK, ROOK), makePiece(BLACK, QUEEN), makePiece(BLACK, KING)
        )

        /**
         * The templates file holds one twelve-piece cycle per piece set: the cburnett art (lichess)
         * first, then chess.com's neo art. Every square is matched against all of them and the best
         * correlation wins, so the reader does not have to be told which site it is looking at.
         */
        private val ORDER = IntArray(CYCLE.size * SETS) { CYCLE[it % CYCLE.size] }
        private const val SETS = 2

        fun fromBytes(bytes: ByteArray): Templates {
            require(bytes.size % BYTES_PER_TEMPLATE == 0) { "template file has the wrong size" }
            val count = bytes.size / BYTES_PER_TEMPLATE
            require(count % CYCLE.size == 0) { "expected whole sets of ${CYCLE.size} piece templates, found $count" }
            val shapes = ArrayList<FloatArray>(count)
            for (t in 0 until count) {
                val shape = FloatArray(BYTES_PER_TEMPLATE)
                for (i in shape.indices) {
                    val v = ((bytes[t * BYTES_PER_TEMPLATE + i].toInt() and 0xFF) - 128) / 127f
                    // Compress strong signals so a dark outline cannot drown out a faint interior:
                    // a white piece on a pale square is a weak fill inside a strong edge.
                    shape[i] = kotlin.math.sign(v) * kotlin.math.sqrt(kotlin.math.abs(v))
                }
                shapes.add(shape)
            }
            return Templates(shapes, ORDER)
        }
    }
}

data class SquareReading(
    val piece: Int,
    val confidence: Double,
    val contrast: Double
)

/**
 * Reads a single square: measure the square's own background from its corners, normalise the patch
 * against it, and correlate with all twelve templates. The match settles piece and colour at once,
 * so a white piece on a pale square still matches its white template instead of failing on contrast.
 */
class PieceRecognizer(private val templates: Templates) {

    private val grid = Templates.SIZE

    fun read(sampler: Sampler, x0: Double, y0: Double, size: Double): SquareReading {
        var best = SquareReading(EMPTY, 0.0, 0.0)
        // Sites draw pieces anywhere from 85% to 100% of a square, so try both.
        for (inset in doubleArrayOf(0.0, 0.07)) {
            val reading = match(sampler, x0 + size * inset, y0 + size * inset, size * (1 - 2 * inset))
            if (reading.confidence > best.confidence) best = reading
        }
        return best
    }

    private fun match(sampler: Sampler, x0: Double, y0: Double, size: Double): SquareReading {
        val patch = sampler.sample(x0, y0, size, grid)
        val bg = background(patch)
        var peak = 0f
        for (v in patch) {
            val d = kotlin.math.abs(v - bg)
            if (d > peak) peak = d
        }
        val contrast = peak / 255.0
        if (peak < 20f) return SquareReading(EMPTY, 0.0, contrast.toDouble())
        val norm = FloatArray(patch.size) {
            val v = (patch[it] - bg) / peak
            kotlin.math.sign(v) * kotlin.math.sqrt(kotlin.math.abs(v))
        }

        var bestScore = -1.0
        var second = -1.0
        var bestIndex = -1
        for (i in templates.shapes.indices) {
            val score = ncc(norm, templates.shapes[i])
            if (score > bestScore) {
                second = bestScore
                bestScore = score
                bestIndex = i
            } else if (score > second) {
                second = score
            }
        }
        if (bestIndex < 0 || bestScore < 0.40) {
            return SquareReading(EMPTY, 0.0, contrast.toDouble())
        }
        val shapeStrength = ((bestScore - 0.40) / 0.5).coerceIn(0.0, 1.0)
        val separation = ((bestScore - second) / 0.10).coerceIn(0.0, 1.0)
        val contrastScore = (contrast / 0.20).coerceIn(0.0, 1.0)
        val confidence = (0.5 * shapeStrength + 0.3 * separation + 0.2 * contrastScore).coerceIn(0.0, 1.0)
        return SquareReading(templates.pieces[bestIndex], confidence, contrast.toDouble())
    }

    private fun background(patch: FloatArray): Float {
        val corner = 5
        val values = ArrayList<Float>(corner * corner * 4)
        for (cy in 0 until corner) {
            for (cx in 0 until corner) {
                values.add(patch[cy * grid + cx])
                values.add(patch[cy * grid + (grid - 1 - cx)])
                values.add(patch[(grid - 1 - cy) * grid + cx])
                values.add(patch[(grid - 1 - cy) * grid + (grid - 1 - cx)])
            }
        }
        values.sort()
        return values[values.size / 2]
    }

    private fun ncc(a: FloatArray, b: FloatArray): Double {
        var meanA = 0.0
        var meanB = 0.0
        for (i in a.indices) { meanA += a[i]; meanB += b[i] }
        meanA /= a.size
        meanB /= b.size
        var num = 0.0
        var denA = 0.0
        var denB = 0.0
        for (i in a.indices) {
            val da = a[i] - meanA
            val db = b[i] - meanB
            num += da * db
            denA += da * da
            denB += db * db
        }
        if (denA <= 1e-9 || denB <= 1e-9) return 0.0
        return num / kotlin.math.sqrt(denA * denB)
    }
}
