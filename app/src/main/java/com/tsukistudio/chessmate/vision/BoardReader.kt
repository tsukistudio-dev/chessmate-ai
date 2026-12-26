package com.tsukistudio.chessmate.vision

import com.tsukistudio.chessmate.chess.BLACK
import com.tsukistudio.chessmate.chess.EMPTY
import com.tsukistudio.chessmate.chess.Fen
import com.tsukistudio.chessmate.chess.KING
import com.tsukistudio.chessmate.chess.WHITE
import com.tsukistudio.chessmate.chess.colorOf
import com.tsukistudio.chessmate.chess.rankOf
import com.tsukistudio.chessmate.chess.squareName
import com.tsukistudio.chessmate.chess.typeOf

data class RecognitionResult(
    val rect: BoardRect,
    /** 64 pieces, index = rank * 8 + file with White's first rank at index 0. */
    val pieces: IntArray,
    val confidence: FloatArray,
    val fen: String,
    val whiteAtBottom: Boolean,
    val issues: List<String>,
    val valid: Boolean
) {
    val lowConfidenceSquares: List<Int>
        get() = confidence.indices.filter { confidence[it] < 0.30f }
}

/**
 * Turns a screenshot into a position: find the board, read all 64 squares, work out which way it
 * is facing, build the FEN and check it is a position the rules engine accepts.
 */
class BoardReader(private val templates: Templates) {

    private val detector = BoardDetector()
    private val recognizer = PieceRecognizer(templates)

    fun read(img: GrayImage, sideToMove: Int = WHITE, castling: String = "-"): RecognitionResult? {
        val rect = detector.detect(img) ?: return null
        val sampler = Sampler(img)
        val cell = rect.size / 8.0

        val issues = ArrayList<String>()
        val readings = arrayOfNulls<SquareReading>(64)
        val confidences = FloatArray(64)

        // A small inset keeps the board edge out of the sample, which otherwise spoils the outer ranks.
        val inset = cell * 0.04

        // Screen cell (col, row) with row 0 at the top.
        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val x0 = rect.x + col * cell + inset
                val y0 = rect.y + row * cell + inset
                val reading = recognizer.read(sampler, x0, y0, cell - 2 * inset)
                readings[row * 8 + col] = reading
                confidences[row * 8 + col] = reading.confidence.toFloat()
            }
        }

        // Orientation: the side with more white pieces is the side White is playing from.
        var whiteTop = 0
        var whiteBottom = 0
        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val p = readings[row * 8 + col]?.piece ?: EMPTY
                if (p == EMPTY || colorOf(p) != WHITE) continue
                if (row < 4) whiteTop++ else whiteBottom++
            }
        }
        val whiteAtBottom = when {
            whiteBottom == whiteTop -> {
                issues.add("The board looks symmetrical, so it is shown from White's side. Flip it if that is wrong.")
                true
            }
            else -> whiteBottom > whiteTop
        }

        val pieces = IntArray(64)
        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val piece = readings[row * 8 + col]?.piece ?: EMPTY
                // Screen row 0 is the far side. Board rank 7 is the far rank when White is at the bottom.
                val rank = if (whiteAtBottom) 7 - row else row
                val file = if (whiteAtBottom) col else 7 - col
                pieces[rank * 8 + file] = piece
            }
        }

        val fen = buildFen(pieces, sideToMove, castling)
        var valid = false
        try {
            Fen.parse(fen)
            valid = true
        } catch (t: Throwable) {
            issues.add(t.message ?: "The recognised position is not legal.")
        }

        for (color in intArrayOf(WHITE, BLACK)) {
            val kings = pieces.count { it != EMPTY && typeOf(it) == KING && colorOf(it) == color }
            if (kings != 1) {
                issues.add(if (color == WHITE) "Found $kings white kings." else "Found $kings black kings.")
            }
        }
        if (sideToMove == WHITE && pieces.count { it != EMPTY } == 0) {
            issues.add("No pieces were recognised on the board.")
        }
        val low = confidences.count { it < 0.30f }
        if (low > 0) issues.add("$low of 64 squares are uncertain. Check them before trusting the analysis.")

        return RecognitionResult(
            rect = rect,
            pieces = pieces,
            confidence = confidences,
            fen = fen,
            whiteAtBottom = whiteAtBottom,
            issues = issues,
            valid = valid
        )
    }

    private fun buildFen(pieces: IntArray, sideToMove: Int, castling: String): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val p = pieces[rank * 8 + file]
                if (p == EMPTY) {
                    empty++
                } else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    val letter = when (typeOf(p)) {
                        1 -> 'p'; 2 -> 'n'; 3 -> 'b'; 4 -> 'r'; 5 -> 'q'; else -> 'k'
                    }
                    sb.append(if (colorOf(p) == WHITE) letter.uppercaseChar() else letter)
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(' ').append(if (sideToMove == WHITE) 'w' else 'b')
        sb.append(' ').append(castling.ifEmpty { "-" }).append(" - 0 1")
        return sb.toString()
    }

    /** Human-readable summary of which square is which, used by the calibration screen. */
    fun describe(result: RecognitionResult): String =
        (0..63).filter { result.pieces[it] != EMPTY }
            .joinToString(" ") { squareName(it) }
}
