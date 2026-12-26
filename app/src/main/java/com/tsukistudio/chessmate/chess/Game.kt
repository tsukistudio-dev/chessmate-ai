package com.tsukistudio.chessmate.chess

sealed class GameStatus {
    object Ongoing : GameStatus()
    data class Checkmate(val winner: Int) : GameStatus()
    object Stalemate : GameStatus()
    object DrawFiftyMove : GameStatus()
    object DrawRepetition : GameStatus()
    object DrawInsufficientMaterial : GameStatus()

    fun label(): String = when (this) {
        is Ongoing -> "In progress"
        is Checkmate -> if (winner == WHITE) "Checkmate - White wins" else "Checkmate - Black wins"
        is Stalemate -> "Stalemate - draw"
        is DrawFiftyMove -> "Draw - fifty-move rule"
        is DrawRepetition -> "Draw - threefold repetition"
        is DrawInsufficientMaterial -> "Draw - insufficient material"
    }

    val isFinished: Boolean get() = this !is Ongoing
}

/**
 * A game: a start position, the moves played, undo/redo, repetition tracking and PGN.
 * Pure Kotlin with no Android dependency so it can be tested on a plain JVM.
 */
class ChessGame(startFen: String = START_FEN) {

    var startFen: String = START_FEN
        private set
    var position: Position = Fen.parse(START_FEN)
        private set

    private val moves = ArrayList<Move>()
    private val undone = ArrayList<Move>()
    private val keys = ArrayList<String>()

    init {
        reset(startFen)
    }

    fun reset(fen: String = START_FEN) {
        startFen = fen
        position = Fen.parse(fen)
        moves.clear()
        undone.clear()
        keys.clear()
        keys.add(position.key())
    }

    fun loadFen(fen: String) = reset(fen)

    fun fen(): String = Fen.format(position)

    val moveList: List<Move> get() = moves
    val canUndo: Boolean get() = moves.isNotEmpty()
    val canRedo: Boolean get() = undone.isNotEmpty()

    fun play(m: Move): Boolean {
        val legal = position.legalMoves()
        val real = legal.firstOrNull { it.from == m.from && it.to == m.to && it.promotion == m.promotion }
            ?: return false
        position.makeMove(real)
        moves.add(real)
        undone.clear()
        keys.add(position.key())
        return true
    }

    fun playUci(uci: String): Boolean {
        val m = position.moveFromUci(uci) ?: return false
        return play(m)
    }

    fun undo(): Boolean {
        if (moves.isEmpty()) return false
        val m = moves.removeAt(moves.size - 1)
        undone.add(m)
        keys.removeAt(keys.size - 1)
        val replay = moves.toList()
        position = Fen.parse(startFen)
        for (mv in replay) position.makeMove(mv)
        return true
    }

    fun redo(): Boolean {
        if (undone.isEmpty()) return false
        val m = undone.removeAt(undone.size - 1)
        position.makeMove(m)
        moves.add(m)
        keys.add(position.key())
        return true
    }

    fun legalMoves(): List<Move> = position.legalMoves()

    fun repetitionCount(): Int = keys.count { it == keys.last() }

    fun status(): GameStatus {
        val legal = position.legalMoves()
        if (legal.isEmpty()) {
            return if (position.inCheck(position.sideToMove)) {
                GameStatus.Checkmate(1 - position.sideToMove)
            } else {
                GameStatus.Stalemate
            }
        }
        if (position.halfmoveClock >= 100) return GameStatus.DrawFiftyMove
        if (repetitionCount() >= 3) return GameStatus.DrawRepetition
        if (position.insufficientMaterial()) return GameStatus.DrawInsufficientMaterial
        return GameStatus.Ongoing
    }

    /** Move history as (move number, SAN, side) triples for display. */
    fun sanHistory(): List<Triple<Int, String, Int>> {
        val out = ArrayList<Triple<Int, String, Int>>(moves.size)
        val replay = Fen.parse(startFen)
        for (m in moves) {
            val side = replay.sideToMove
            val number = replay.fullmoveNumber
            out.add(Triple(number, replay.sanFor(m), side))
            replay.makeMove(m)
        }
        return out
    }

    fun pgn(resultOverride: String? = null): String {
        val sb = StringBuilder()
        sb.append("[Event \"Casual game\"]\n")
        sb.append("[Site \"ChessMate AI\"]\n")
        sb.append("[Date \"????.??.??\"]\n")
        sb.append("[Round \"-\"]\n")
        sb.append("[White \"?\"]\n")
        sb.append("[Black \"?\"]\n")
        val st = status()
        val result = resultOverride ?: when (st) {
            is GameStatus.Checkmate -> if (st.winner == WHITE) "1-0" else "0-1"
            is GameStatus.Ongoing -> "*"
            else -> "1/2-1/2"
        }
        sb.append("[Result \"$result\"]\n")
        if (startFen != START_FEN) {
            sb.append("[SetUp \"1\"]\n")
            sb.append("[FEN \"$startFen\"]\n")
        }
        sb.append('\n')

        val line = StringBuilder()
        var first = true
        for ((number, san, side) in sanHistory()) {
            if (side == WHITE) {
                if (!first) line.append(' ')
                line.append("$number. $san")
            } else {
                if (first) line.append("$number... $san") else line.append(" $san")
            }
            first = false
            if (line.length > 80) { sb.append(line).append('\n'); line.clear() }
        }
        if (line.isNotEmpty()) sb.append(line)
        sb.append(' ').append(result).append('\n')
        return sb.toString()
    }

    /** Loads the mainline of a PGN. Returns human-readable warnings for anything skipped. */
    fun loadPgn(text: String): List<String> {
        val warnings = ArrayList<String>()
        var fen = START_FEN
        if (text.contains("[FEN")) {
            val m = Regex("\\[FEN\\s+\"([^\"]+)\"\\]").find(text)
            if (m != null) {
                fen = m.groupValues[1]
                warnings.add("Started from the FEN in the PGN header.")
            }
        }
        val body = text.lines().filterNot { it.trimStart().startsWith("[") }.joinToString("\n")

        val cleaned = StringBuilder()
        var depth = 0
        var inComment = false
        for (c in body) {
            when {
                inComment -> if (c == '}') inComment = false
                c == '{' -> inComment = true
                c == '(' -> depth++
                c == ')' -> if (depth > 0) depth--
                depth > 0 -> {}
                else -> cleaned.append(c)
            }
        }

        reset(fen)
        val tokens = cleaned.toString().split(Regex("\\s+")).filter { it.isNotBlank() }
        for (token in tokens) {
            val t = token.trim()
            if (t.isEmpty()) continue
            if (t.matches(Regex("\\d+\\.*"))) continue
            if (t in listOf("1-0", "0-1", "1/2-1/2", "*")) continue
            if (t.startsWith("$")) continue
            val move = San.parse(position, t)
            if (move == null) {
                warnings.add("Stopped at '$t': not a legal move in this position.")
                break
            }
            play(move)
        }
        return warnings
    }
}
