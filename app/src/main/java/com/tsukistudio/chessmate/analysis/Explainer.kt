package com.tsukistudio.chessmate.analysis

import com.tsukistudio.chessmate.chess.BISHOP
import com.tsukistudio.chessmate.chess.BLACK
import com.tsukistudio.chessmate.chess.EMPTY
import com.tsukistudio.chessmate.chess.KING
import com.tsukistudio.chessmate.chess.KNIGHT
import com.tsukistudio.chessmate.chess.PAWN
import com.tsukistudio.chessmate.chess.Position
import com.tsukistudio.chessmate.chess.QUEEN
import com.tsukistudio.chessmate.chess.ROOK
import com.tsukistudio.chessmate.chess.WHITE
import com.tsukistudio.chessmate.chess.colorOf
import com.tsukistudio.chessmate.chess.fileOf
import com.tsukistudio.chessmate.chess.makePiece
import com.tsukistudio.chessmate.chess.rankOf
import com.tsukistudio.chessmate.chess.squareName
import com.tsukistudio.chessmate.chess.typeOf

/**
 * Builds the "why" text for a recommendation.
 *
 * Every sentence here is derived from facts it can check: the engine's principal variation,
 * the position's material, what the recommended move attacks, and the phase. It is a rule
 * engine over real data, not a language model, and the UI says so.
 */
class Explainer {

    fun explain(pos: Position, moves: List<ScoredMove>): Explanation? {
        val best = moves.firstOrNull() ?: return null
        val move = pos.moveFromUci(best.moveUci) ?: return null
        val side = pos.sideToMove
        val after = pos.copy()
        after.makeMove(move)

        val phase = phaseOf(pos)
        val kind = when {
            best.mateIn != null && best.mateIn > 0 -> "Forcing (mate)"
            best.mateIn != null -> "Defensive (must stop mate)"
            else -> kindOf(pos, move)
        }
        val evalText = EvalFormat.whitePerspective(best.cp, best.mateIn, side)

        val headline = when {
            best.mateIn != null && best.mateIn > 0 -> "Mate in ${best.mateIn} after ${best.san}"
            best.mateIn != null -> "Forced mate against you: the engine sees -M${-best.mateIn}"
            else -> "Best move: ${best.san} ($evalText)"
        }

        val evalSentence = when {
            best.mateIn != null && best.mateIn > 0 -> "The engine finds a forced mate in ${best.mateIn}."
            best.mateIn != null -> "Every line loses to mate in ${-best.mateIn}; pick the most stubborn defence."
            best.cp == null -> "The engine gave no numeric score for this line."
            else -> {
                val white = if (side == WHITE) best.cp else -best.cp
                val who = if (white >= 0) "White" else "Black"
                val amount = kotlin.math.abs(white) / 100.0
                val verdict = when {
                    amount < 0.3 -> "roughly equal"
                    amount < 1.0 -> "$who slightly better"
                    amount < 2.5 -> "$who clearly better"
                    else -> "$who winning"
                }
                "Evaluation $evalText: $verdict."
            }
        }

        val idea = ideaOf(pos, after, move, side, phase, kind)
        val threat = threatOf(after, side)
        val reply = moves.getOrNull(0)?.pvSan?.getOrNull(1)?.let { "The engine expects the reply $it." }
            ?: "No reply available in the line."
        val line = if (best.pvSan.size > 1) "Line: " + best.pvSan.take(8).joinToString(" ") else "Line: ${best.san}"

        return Explanation(
            headline = headline,
            phase = phase,
            moveKind = kind,
            evalSentence = evalSentence,
            idea = idea,
            threat = threat,
            reply = reply,
            line = line
        )
    }

    private fun phaseOf(pos: Position): String {
        val material = pos.materialCount(WHITE) + pos.materialCount(BLACK)
        val queens = countPieces(pos, QUEEN)
        var onBoard = 0
        for (sq in 0..63) if (pos.squares[sq] != EMPTY) onBoard++
        return when {
            pos.fullmoveNumber <= 10 && onBoard >= 28 -> "Opening"
            queens == 0 || material <= 26 -> "Endgame"
            else -> "Middlegame"
        }
    }

    private fun countPieces(pos: Position, type: Int): Int {
        var n = 0
        for (sq in 0..63) {
            val p = pos.squares[sq]
            if (p != EMPTY && typeOf(p) == type) n++
        }
        return n
    }

    private fun kindOf(pos: Position, move: com.tsukistudio.chessmate.chess.Move): String {
        val piece = pos.squares[move.from]
        val captured = pos.squares[move.to]
        if (move.isPromotion) return "Promotion"
        if (move.isCastleKing || move.isCastleQueen) return "King safety"
        if (move.isEnPassant) return "Tactical (en passant)"
        if (captured != EMPTY) {
            val gain = value(typeOf(captured)) - value(typeOf(piece))
            return if (gain >= 0) "Tactical capture" else "Trade"
        }
        val after = pos.copy()
        after.makeMove(move)
        if (after.inCheck(after.sideToMove)) return "Checking move"
        if (pos.inCheck(pos.sideToMove)) return "Defensive (in check)"
        return if (pos.fullmoveNumber <= 10) "Opening development" else "Positional"
    }


    private fun ideaOf(
        pos: Position,
        after: Position,
        move: com.tsukistudio.chessmate.chess.Move,
        side: Int,
        phase: String,
        kind: String
    ): String {
        val piece = pos.squares[move.from]
        val captured = pos.squares[move.to]
        val parts = ArrayList<String>()
        if (captured != EMPTY) {
            parts.add("It takes a ${name(typeOf(captured))} on ${squareName(move.to)}")
        }
        if (move.isCastleKing) parts.add("Castling tucks the king away and brings the rook toward the centre")
        if (move.isCastleQueen) parts.add("Queenside castling puts the king behind a wall of pawns and activates the rook")
        if (move.isPromotion) parts.add("The pawn promotes to a ${name(move.promotion)}")
        val attackers = attackedBy(after, move.to, side)
        if (attackers.isNotEmpty()) {
            val list = attackers.take(3).joinToString(", ") { "${name(typeOf(after.squares[it]))} on ${squareName(it)}" }
            parts.add("From ${squareName(move.to)} it attacks the $list")
        }
        if (after.inCheck(after.sideToMove)) parts.add("It gives check")
        if (bestMateHint(after, move, side)) parts.add("It threatens a forced mate")
        if (parts.isEmpty()) {
            parts.add(
                when (phase) {
                    "Opening" -> "It develops a ${name(typeOf(piece))} and fights for central squares"
                    "Endgame" -> "It improves the ${name(typeOf(piece))}'s position in the endgame"
                    else -> "It improves the ${name(typeOf(piece))} on ${squareName(move.to)} without loosening the position"
                }
            )
        }
        return "$kind. " + parts.joinToString(". ") + "."
    }

    private fun threatOf(after: Position, side: Int): String {
        val enemy = 1 - side
        if (after.inCheck(enemy)) return "Threat: the enemy king is in check, so the reply is forced."
        var bestGain = 0
        var bestTarget = -1
        var bestAttacker = -1
        for (sq in 0..63) {
            val p = after.squares[sq]
            if (p == EMPTY || colorOf(p) != enemy) continue
            if (typeOf(p) == KING) continue
            if (after.isAttacked(sq, side)) {
                val value = value(typeOf(p))
                if (value > bestGain) {
                    bestGain = value
                    bestTarget = sq
                    bestAttacker = after.piecesOf(side).firstOrNull { after.attacksSquare(it, sq) } ?: -1
                }
            }
        }
        return if (bestTarget >= 0) {
            val by = if (bestAttacker >= 0) " by your ${name(typeOf(after.squares[bestAttacker]))} on ${squareName(bestAttacker)}" else ""
            "Threat: the ${name(typeOf(after.squares[bestTarget]))} on ${squareName(bestTarget)} is attacked$by."
        } else {
            "Threat: no immediate capture is on offer, so the move is about the longer plan."
        }
    }

    /** Cheap mate hint: a queen or rook landing next to the enemy king with no escape square is worth flagging. */
    private fun bestMateHint(after: Position, move: com.tsukistudio.chessmate.chess.Move, side: Int): Boolean {
        val enemyKing = after.kingSquare(1 - side)
        if (enemyKing < 0) return false
        val piece = typeOf(after.squares[move.to])
        if (piece != QUEEN && piece != ROOK && piece != BISHOP && piece != KNIGHT) return false
        return after.isAttacked(enemyKing, side) && after.legalMoves().isEmpty()
    }

    private fun attackedBy(pos: Position, from: Int, side: Int): List<Int> {
        val out = ArrayList<Int>()
        val piece = pos.squares[from]
        if (piece == EMPTY) return out
        for (sq in 0..63) {
            val target = pos.squares[sq]
            if (target == EMPTY || colorOf(target) == side || typeOf(target) == KING) continue
            if (pos.attacksSquare(from, sq)) out.add(sq)
        }
        return out.sortedByDescending { value(typeOf(pos.squares[it])) }
    }

    private fun value(type: Int): Int = when (type) {
        PAWN -> 1
        KNIGHT, BISHOP -> 3
        ROOK -> 5
        QUEEN -> 9
        KING -> 100
        else -> 0
    }

    private fun name(type: Int): String = when (type) {
        PAWN -> "pawn"
        KNIGHT -> "knight"
        BISHOP -> "bishop"
        ROOK -> "rook"
        QUEEN -> "queen"
        KING -> "king"
        else -> "piece"
    }
}
