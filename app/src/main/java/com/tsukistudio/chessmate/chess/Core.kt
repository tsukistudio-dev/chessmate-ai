package com.tsukistudio.chessmate.chess

const val WHITE = 0
const val BLACK = 1

const val EMPTY = 0
const val PAWN = 1
const val KNIGHT = 2
const val BISHOP = 3
const val ROOK = 4
const val QUEEN = 5
const val KING = 6

const val CASTLE_WK = 1
const val CASTLE_WQ = 2
const val CASTLE_BK = 4
const val CASTLE_BQ = 8

const val FLAG_CAPTURE = 1
const val FLAG_EN_PASSANT = 2
const val FLAG_CASTLE_KING = 4
const val FLAG_CASTLE_QUEEN = 8
const val FLAG_DOUBLE_PUSH = 16

const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

fun colorOf(piece: Int): Int = (piece shr 3) and 1
fun typeOf(piece: Int): Int = piece and 7
fun makePiece(color: Int, type: Int): Int = (color shl 3) or type
fun fileOf(sq: Int): Int = sq and 7
fun rankOf(sq: Int): Int = sq shr 3
fun squareAt(file: Int, rank: Int): Int = rank * 8 + file
fun squareName(sq: Int): String = if (sq < 0) "-" else "${('a' + fileOf(sq))}${('1' + rankOf(sq))}"

fun squareFromName(name: String): Int {
    if (name.length < 2) return -1
    val f = name[0] - 'a'
    val r = name[1] - '1'
    if (f !in 0..7 || r !in 0..7) return -1
    return squareAt(f, r)
}

fun pieceLetter(type: Int): Char = when (type) {
    KNIGHT -> 'N'
    BISHOP -> 'B'
    ROOK -> 'R'
    QUEEN -> 'Q'
    KING -> 'K'
    else -> ' '
}

fun promotionLetter(type: Int): String = when (type) {
    KNIGHT -> "n"
    BISHOP -> "b"
    ROOK -> "r"
    else -> "q"
}

fun promotionFromLetter(c: Char): Int = when (c.lowercaseChar()) {
    'n' -> KNIGHT
    'b' -> BISHOP
    'r' -> ROOK
    else -> QUEEN
}

/** Piece type from a FEN letter (uppercase = white). */
fun typeFromFenChar(c: Char): Int = when (c.lowercaseChar()) {
    'p' -> PAWN
    'n' -> KNIGHT
    'b' -> BISHOP
    'r' -> ROOK
    'q' -> QUEEN
    'k' -> KING
    else -> EMPTY
}

data class Move(
    val from: Int,
    val to: Int,
    val promotion: Int = 0,
    val flags: Int = 0
) {
    val isCapture: Boolean get() = flags and FLAG_CAPTURE != 0
    val isEnPassant: Boolean get() = flags and FLAG_EN_PASSANT != 0
    val isCastleKing: Boolean get() = flags and FLAG_CASTLE_KING != 0
    val isCastleQueen: Boolean get() = flags and FLAG_CASTLE_QUEEN != 0
    val isDoublePush: Boolean get() = flags and FLAG_DOUBLE_PUSH != 0
    val isPromotion: Boolean get() = promotion != 0

    /** Long algebraic form used by UCI and by the engine bridge. */
    fun uci(): String = squareName(from) + squareName(to) + if (promotion != 0) promotionLetter(promotion) else ""
}

class Undo(
    var captured: Int = EMPTY,
    var capturedSquare: Int = -1,
    var castling: Int = 0,
    var epSquare: Int = -1,
    var halfmoveClock: Int = 0,
    var fullmoveNumber: Int = 1,
    var whiteKing: Int = -1,
    var blackKing: Int = -1
)

/**
 * A complete chess position with legal move generation.
 * Board index 0 = a1, 63 = h8. Piece encoding: type | (color shl 3).
 */
class Position {
    val squares = IntArray(64)
    var sideToMove = WHITE
    var castling = 0
    var epSquare = -1
    var halfmoveClock = 0
    var fullmoveNumber = 1
    var whiteKing = -1
    var blackKing = -1

    fun pieceAt(sq: Int): Int = if (sq in 0..63) squares[sq] else EMPTY
    fun kingSquare(color: Int): Int = if (color == WHITE) whiteKing else blackKing

    fun copy(): Position {
        val p = Position()
        System.arraycopy(squares, 0, p.squares, 0, 64)
        p.sideToMove = sideToMove
        p.castling = castling
        p.epSquare = epSquare
        p.halfmoveClock = halfmoveClock
        p.fullmoveNumber = fullmoveNumber
        p.whiteKing = whiteKing
        p.blackKing = blackKing
        return p
    }

    fun inCheck(color: Int): Boolean = isAttacked(kingSquare(color), 1 - color)

    fun isAttacked(sq: Int, by: Int): Boolean {
        if (sq < 0) return false
        val f = fileOf(sq)
        val r = rankOf(sq)

        // Pawns: a white pawn on rank r-1 attacks up onto this square.
        val pawnRank = if (by == WHITE) r - 1 else r + 1
        if (pawnRank in 0..7) {
            for (df in intArrayOf(-1, 1)) {
                val pf = f + df
                if (pf !in 0..7) continue
                val p = squares[squareAt(pf, pawnRank)]
                if (p != EMPTY && colorOf(p) == by && typeOf(p) == PAWN) return true
            }
        }

        // Knights
        for (i in 0 until 8) {
            val nf = f + KNIGHT_DF[i]
            val nr = r + KNIGHT_DR[i]
            if (nf !in 0..7 || nr !in 0..7) continue
            val p = squares[squareAt(nf, nr)]
            if (p != EMPTY && colorOf(p) == by && typeOf(p) == KNIGHT) return true
        }

        // King adjacency
        for (i in 0 until 8) {
            val nf = f + KING_DF[i]
            val nr = r + KING_DR[i]
            if (nf !in 0..7 || nr !in 0..7) continue
            val p = squares[squareAt(nf, nr)]
            if (p != EMPTY && colorOf(p) == by && typeOf(p) == KING) return true
        }

        // Sliding: orthogonal
        for (i in 0 until 4) {
            var nf = f + ROOK_DF[i]
            var nr = r + ROOK_DR[i]
            while (nf in 0..7 && nr in 0..7) {
                val p = squares[squareAt(nf, nr)]
                if (p != EMPTY) {
                    if (colorOf(p) == by && (typeOf(p) == ROOK || typeOf(p) == QUEEN)) return true
                    break
                }
                nf += ROOK_DF[i]
                nr += ROOK_DR[i]
            }
        }

        // Sliding: diagonal
        for (i in 0 until 4) {
            var nf = f + BISHOP_DF[i]
            var nr = r + BISHOP_DR[i]
            while (nf in 0..7 && nr in 0..7) {
                val p = squares[squareAt(nf, nr)]
                if (p != EMPTY) {
                    if (colorOf(p) == by && (typeOf(p) == BISHOP || typeOf(p) == QUEEN)) return true
                    break
                }
                nf += BISHOP_DF[i]
                nr += BISHOP_DR[i]
            }
        }
        return false
    }

    fun pseudoMoves(): List<Move> {
        val moves = ArrayList<Move>(64)
        val side = sideToMove
        for (sq in 0..63) {
            val piece = squares[sq]
            if (piece == EMPTY || colorOf(piece) != side) continue
            when (typeOf(piece)) {
                PAWN -> addPawnMoves(sq, side, moves)
                KNIGHT -> addStepMoves(sq, side, KNIGHT_DF, KNIGHT_DR, moves)
                BISHOP -> addSlideMoves(sq, side, BISHOP_DF, BISHOP_DR, moves)
                ROOK -> addSlideMoves(sq, side, ROOK_DF, ROOK_DR, moves)
                QUEEN -> {
                    addSlideMoves(sq, side, BISHOP_DF, BISHOP_DR, moves)
                    addSlideMoves(sq, side, ROOK_DF, ROOK_DR, moves)
                }
                KING -> {
                    addStepMoves(sq, side, KING_DF, KING_DR, moves)
                    addCastlingMoves(side, moves)
                }
            }
        }
        return moves
    }

    private fun addPawnMoves(from: Int, side: Int, moves: MutableList<Move>) {
        val f = fileOf(from)
        val r = rankOf(from)
        val dir = if (side == WHITE) 1 else -1
        val startRank = if (side == WHITE) 1 else 6
        val promoRank = if (side == WHITE) 7 else 0

        val oneRank = r + dir
        if (oneRank in 0..7) {
            val one = squareAt(f, oneRank)
            if (squares[one] == EMPTY) {
                if (oneRank == promoRank) {
                    for (t in intArrayOf(QUEEN, ROOK, BISHOP, KNIGHT)) moves.add(Move(from, one, t))
                } else {
                    moves.add(Move(from, one))
                    if (r == startRank) {
                        val two = squareAt(f, r + 2 * dir)
                        if (squares[two] == EMPTY) moves.add(Move(from, two, 0, FLAG_DOUBLE_PUSH))
                    }
                }
            }
        }

        for (df in intArrayOf(-1, 1)) {
            val nf = f + df
            val nr = r + dir
            if (nf !in 0..7 || nr !in 0..7) continue
            val to = squareAt(nf, nr)
            val target = squares[to]
            if (target != EMPTY && colorOf(target) != side) {
                if (nr == promoRank) {
                    for (t in intArrayOf(QUEEN, ROOK, BISHOP, KNIGHT)) moves.add(Move(from, to, t, FLAG_CAPTURE))
                } else {
                    moves.add(Move(from, to, 0, FLAG_CAPTURE))
                }
            } else if (target == EMPTY && to == epSquare) {
                moves.add(Move(from, to, 0, FLAG_CAPTURE or FLAG_EN_PASSANT))
            }
        }
    }

    private fun addStepMoves(from: Int, side: Int, dfArr: IntArray, drArr: IntArray, moves: MutableList<Move>) {
        val f = fileOf(from)
        val r = rankOf(from)
        for (i in 0 until 8) {
            val nf = f + dfArr[i]
            val nr = r + drArr[i]
            if (nf !in 0..7 || nr !in 0..7) continue
            val to = squareAt(nf, nr)
            val target = squares[to]
            if (target == EMPTY) moves.add(Move(from, to))
            else if (colorOf(target) != side) moves.add(Move(from, to, 0, FLAG_CAPTURE))
        }
    }

    private fun addSlideMoves(from: Int, side: Int, dfArr: IntArray, drArr: IntArray, moves: MutableList<Move>) {
        val f = fileOf(from)
        val r = rankOf(from)
        for (i in 0 until 4) {
            var nf = f + dfArr[i]
            var nr = r + drArr[i]
            while (nf in 0..7 && nr in 0..7) {
                val to = squareAt(nf, nr)
                val target = squares[to]
                if (target == EMPTY) {
                    moves.add(Move(from, to))
                } else {
                    if (colorOf(target) != side) moves.add(Move(from, to, 0, FLAG_CAPTURE))
                    break
                }
                nf += dfArr[i]
                nr += drArr[i]
            }
        }
    }

    private fun addCastlingMoves(side: Int, moves: MutableList<Move>) {
        val enemy = 1 - side
        if (side == WHITE) {
            if (castling and CASTLE_WK != 0 &&
                squares[4] == makePiece(WHITE, KING) && squares[7] == makePiece(WHITE, ROOK) &&
                squares[5] == EMPTY && squares[6] == EMPTY &&
                !isAttacked(4, enemy) && !isAttacked(5, enemy) && !isAttacked(6, enemy)
            ) moves.add(Move(4, 6, 0, FLAG_CASTLE_KING))
            if (castling and CASTLE_WQ != 0 &&
                squares[4] == makePiece(WHITE, KING) && squares[0] == makePiece(WHITE, ROOK) &&
                squares[1] == EMPTY && squares[2] == EMPTY && squares[3] == EMPTY &&
                !isAttacked(4, enemy) && !isAttacked(3, enemy) && !isAttacked(2, enemy)
            ) moves.add(Move(4, 2, 0, FLAG_CASTLE_QUEEN))
        } else {
            if (castling and CASTLE_BK != 0 &&
                squares[60] == makePiece(BLACK, KING) && squares[63] == makePiece(BLACK, ROOK) &&
                squares[61] == EMPTY && squares[62] == EMPTY &&
                !isAttacked(60, enemy) && !isAttacked(61, enemy) && !isAttacked(62, enemy)
            ) moves.add(Move(60, 62, 0, FLAG_CASTLE_KING))
            if (castling and CASTLE_BQ != 0 &&
                squares[60] == makePiece(BLACK, KING) && squares[56] == makePiece(BLACK, ROOK) &&
                squares[57] == EMPTY && squares[58] == EMPTY && squares[59] == EMPTY &&
                !isAttacked(60, enemy) && !isAttacked(59, enemy) && !isAttacked(58, enemy)
            ) moves.add(Move(60, 58, 0, FLAG_CASTLE_QUEEN))
        }
    }

    /** Does the piece standing on [from] attack [target]? Own pieces on target still count as attacked. */
    fun attacksSquare(from: Int, target: Int): Boolean {
        val piece = squares[from]
        if (piece == EMPTY || from == target) return false
        val color = colorOf(piece)
        val df = fileOf(target) - fileOf(from)
        val dr = rankOf(target) - rankOf(from)
        return when (typeOf(piece)) {
            PAWN -> if (color == WHITE) dr == 1 && kotlin.math.abs(df) == 1 else dr == -1 && kotlin.math.abs(df) == 1
            KNIGHT -> (kotlin.math.abs(df) == 1 && kotlin.math.abs(dr) == 2) ||
                (kotlin.math.abs(df) == 2 && kotlin.math.abs(dr) == 1)
            BISHOP -> kotlin.math.abs(df) == kotlin.math.abs(dr) && clearPath(from, target)
            ROOK -> (df == 0 || dr == 0) && clearPath(from, target)
            QUEEN -> (kotlin.math.abs(df) == kotlin.math.abs(dr) || df == 0 || dr == 0) && clearPath(from, target)
            KING -> kotlin.math.abs(df) <= 1 && kotlin.math.abs(dr) <= 1
            else -> false
        }
    }

    private fun clearPath(from: Int, to: Int): Boolean {
        val df = Integer.signum(fileOf(to) - fileOf(from))
        val dr = Integer.signum(rankOf(to) - rankOf(from))
        var f = fileOf(from) + df
        var r = rankOf(from) + dr
        while (f != fileOf(to) || r != rankOf(to)) {
            if (f !in 0..7 || r !in 0..7) return false
            if (squares[squareAt(f, r)] != EMPTY) return false
            f += df
            r += dr
        }
        return true
    }

    fun legalMoves(): List<Move> {
        val pseudo = pseudoMoves()
        val legal = ArrayList<Move>(pseudo.size)
        for (m in pseudo) {
            val u = makeMove(m)
            if (!isAttacked(kingSquare(1 - sideToMove), sideToMove)) legal.add(m)
            unmakeMove(m, u)
        }
        return legal
    }

    fun makeMove(m: Move): Undo {
        val piece = squares[m.from]
        val color = colorOf(piece)
        val undo = Undo(
            castling = castling,
            epSquare = epSquare,
            halfmoveClock = halfmoveClock,
            fullmoveNumber = fullmoveNumber,
            whiteKing = whiteKing,
            blackKing = blackKing
        )

        if (m.flags and FLAG_EN_PASSANT != 0) {
            val capturedSq = squareAt(fileOf(m.to), rankOf(m.from))
            undo.captured = squares[capturedSq]
            undo.capturedSquare = capturedSq
            squares[capturedSq] = EMPTY
        } else if (squares[m.to] != EMPTY) {
            undo.captured = squares[m.to]
            undo.capturedSquare = m.to
        }

        squares[m.from] = EMPTY
        squares[m.to] = if (m.promotion != 0) makePiece(color, m.promotion) else piece

        if (m.flags and FLAG_CASTLE_KING != 0) {
            if (color == WHITE) {
                squares[5] = squares[7]; squares[7] = EMPTY
            } else {
                squares[61] = squares[63]; squares[63] = EMPTY
            }
        }
        if (m.flags and FLAG_CASTLE_QUEEN != 0) {
            if (color == WHITE) {
                squares[3] = squares[0]; squares[0] = EMPTY
            } else {
                squares[59] = squares[56]; squares[56] = EMPTY
            }
        }

        if (typeOf(piece) == KING) {
            if (color == WHITE) whiteKing = m.to else blackKing = m.to
        }

        castling = castling and castlingMask(m.from) and castlingMask(m.to)

        epSquare = if (m.flags and FLAG_DOUBLE_PUSH != 0) {
            squareAt(fileOf(m.from), (rankOf(m.from) + rankOf(m.to)) / 2)
        } else -1

        if (typeOf(piece) == PAWN || undo.captured != EMPTY) halfmoveClock = 0 else halfmoveClock++
        if (color == BLACK) fullmoveNumber++
        sideToMove = 1 - color
        return undo
    }

    fun unmakeMove(m: Move, undo: Undo) {
        val moved = squares[m.to]
        val color = colorOf(moved)
        squares[m.from] = if (m.promotion != 0) makePiece(color, PAWN) else moved
        squares[m.to] = EMPTY

        if (undo.capturedSquare >= 0) squares[undo.capturedSquare] = undo.captured

        if (m.flags and FLAG_CASTLE_KING != 0) {
            if (color == WHITE) {
                squares[7] = squares[5]; squares[5] = EMPTY
            } else {
                squares[63] = squares[61]; squares[61] = EMPTY
            }
        }
        if (m.flags and FLAG_CASTLE_QUEEN != 0) {
            if (color == WHITE) {
                squares[0] = squares[3]; squares[3] = EMPTY
            } else {
                squares[56] = squares[59]; squares[59] = EMPTY
            }
        }

        castling = undo.castling
        epSquare = undo.epSquare
        halfmoveClock = undo.halfmoveClock
        fullmoveNumber = undo.fullmoveNumber
        whiteKing = undo.whiteKing
        blackKing = undo.blackKing
        sideToMove = color
    }

    fun perft(depth: Int): Long {
        if (depth == 0) return 1L
        var nodes = 0L
        for (m in pseudoMoves()) {
            val u = makeMove(m)
            if (!isAttacked(kingSquare(1 - sideToMove), sideToMove)) nodes += perft(depth - 1)
            unmakeMove(m, u)
        }
        return nodes
    }

    /** Position identity for repetition detection: board, side, castling, en passant file. */
    fun key(): String {
        val sb = StringBuilder(80)
        for (i in 0..63) sb.append(squares[i].toChar())
        sb.append('|').append(sideToMove).append('|').append(castling).append('|')
        if (epSquare >= 0) sb.append(fileOf(epSquare)) else sb.append('-')
        return sb.toString()
    }

    fun materialCount(color: Int): Int {
        var sum = 0
        for (sq in 0..63) {
            val p = squares[sq]
            if (p == EMPTY || colorOf(p) != color) continue
            sum += when (typeOf(p)) {
                PAWN -> 1
                KNIGHT, BISHOP -> 3
                ROOK -> 5
                QUEEN -> 9
                else -> 0
            }
        }
        return sum
    }

    fun piecesOf(color: Int): List<Int> {
        val out = ArrayList<Int>(16)
        for (sq in 0..63) {
            val p = squares[sq]
            if (p != EMPTY && colorOf(p) == color) out.add(sq)
        }
        return out
    }

    fun insufficientMaterial(): Boolean {
        var minors = 0
        var bishopsOrKnights = 0
        for (sq in 0..63) {
            val p = squares[sq]
            if (p == EMPTY) continue
            when (typeOf(p)) {
                PAWN, ROOK, QUEEN -> return false
                KNIGHT, BISHOP -> { minors++; bishopsOrKnights++ }
            }
        }
        return minors <= 1
    }

    fun findMove(from: Int, to: Int, promotion: Int = QUEEN): Move? =
        legalMoves().firstOrNull { it.from == from && it.to == to && (it.promotion == promotion || it.promotion == 0) }

    fun moveFromUci(uci: String): Move? {
        if (uci.length < 4) return null
        val from = squareFromName(uci.substring(0, 2))
        val to = squareFromName(uci.substring(2, 4))
        if (from < 0 || to < 0) return null
        val promo = if (uci.length >= 5) promotionFromLetter(uci[4]) else QUEEN
        return findMove(from, to, promo)
    }

    // ---- SAN ----

    fun sanFor(m: Move, legal: List<Move>? = null): String {
        if (m.isCastleKing) return finishSan(m, "O-O")
        if (m.isCastleQueen) return finishSan(m, "O-O-O")
        val piece = squares[m.from]
        val pt = typeOf(piece)
        val sb = StringBuilder()
        if (pt == PAWN) {
            if (m.isCapture) sb.append(('a' + fileOf(m.from))).append('x')
            sb.append(squareName(m.to))
            if (m.promotion != 0) sb.append('=').append(promotionLetter(m.promotion).uppercase())
        } else {
            sb.append(pieceLetter(pt))
            val all = legal ?: legalMoves()
            val rivals = all.filter {
                it.to == m.to && it.from != m.from &&
                    typeOf(squares[it.from]) == pt && colorOf(squares[it.from]) == colorOf(piece)
            }
            if (rivals.isNotEmpty()) {
                val sameFile = rivals.any { fileOf(it.from) == fileOf(m.from) }
                val sameRank = rivals.any { rankOf(it.from) == rankOf(m.from) }
                when {
                    !sameFile -> sb.append(('a' + fileOf(m.from)))
                    !sameRank -> sb.append(('1' + rankOf(m.from)))
                    else -> sb.append(squareName(m.from))
                }
            }
            if (m.isCapture) sb.append('x')
            sb.append(squareName(m.to))
        }
        return finishSan(m, sb.toString())
    }

    private fun finishSan(m: Move, base: String): String {
        val u = makeMove(m)
        val givesCheck = inCheck(sideToMove)
        val noReply = legalMoves().isEmpty()
        unmakeMove(m, u)
        return when {
            givesCheck && noReply -> "$base#"
            givesCheck -> "$base+"
            else -> base
        }
    }

    companion object {
        private val KNIGHT_DF = intArrayOf(1, 2, 2, 1, -1, -2, -2, -1)
        private val KNIGHT_DR = intArrayOf(2, 1, -1, -2, -2, -1, 1, 2)
        private val BISHOP_DF = intArrayOf(1, 1, -1, -1)
        private val BISHOP_DR = intArrayOf(1, -1, 1, -1)
        private val ROOK_DF = intArrayOf(1, -1, 0, 0)
        private val ROOK_DR = intArrayOf(0, 0, 1, -1)
        private val KING_DF = intArrayOf(1, 1, 1, 0, 0, -1, -1, -1)
        private val KING_DR = intArrayOf(1, 0, -1, 1, -1, 1, 0, -1)

        private fun castlingMask(sq: Int): Int = when (sq) {
            0 -> CASTLE_WQ.inv()
            4 -> (CASTLE_WK or CASTLE_WQ).inv()
            7 -> CASTLE_WK.inv()
            56 -> CASTLE_BQ.inv()
            60 -> (CASTLE_BK or CASTLE_BQ).inv()
            63 -> CASTLE_BK.inv()
            else -> 0.inv()
        }
    }
}
