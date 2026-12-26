package com.tsukistudio.chessmate.analysis

import com.tsukistudio.chessmate.chess.Fen
import com.tsukistudio.chessmate.chess.Move
import com.tsukistudio.chessmate.chess.Position
import com.tsukistudio.chessmate.chess.San
import com.tsukistudio.chessmate.chess.WHITE
import com.tsukistudio.chessmate.engine.EngineLine
import com.tsukistudio.chessmate.engine.EngineUpdate

data class ScoredMove(
    val rank: Int,
    val moveUci: String,
    val san: String,
    /** Centipawns from the analysed side's point of view, null when the line is a mate. */
    val cp: Int?,
    val mateIn: Int?,
    val pvSan: List<String>,
    val pvUci: List<String>
)

enum class Confidence(val label: String, val hint: String) {
    LOW("Low", "The engine changed its mind as it searched deeper"),
    MEDIUM("Medium", "Settling, but not fixed yet"),
    HIGH("High", "Same best move across the last depths with a clear gap")
}

data class AnalysisReport(
    val fen: String,
    val sideToMove: Int,
    val depth: Int,
    val seldepth: Int,
    val nodes: Long,
    val nps: Long,
    val timeMs: Long,
    val moves: List<ScoredMove>,
    val confidence: Confidence,
    val explanation: Explanation?
) {
    val best: ScoredMove? get() = moves.firstOrNull()
    val whiteCp: Int? get() = best?.let { if (sideToMove == WHITE) it.cp else it.cp?.let { c -> -c } }
}

data class Explanation(
    val headline: String,
    val phase: String,
    val moveKind: String,
    val evalSentence: String,
    val idea: String,
    val threat: String,
    val reply: String,
    val line: String
) {
    fun asText(): String = listOf(headline, evalSentence, idea, threat, reply, line).joinToString("\n")
}

/**
 * Turns a stream of engine updates into a report the UI can show.
 * Confidence comes from how often the top move changed as depth grew, which is a real
 * property of the search rather than a decoration.
 */
class AnalysisTracker(private val fen: String) {
    private var latest: EngineUpdate? = null
    private val bestByDepth = LinkedHashMap<Int, String>()

    fun record(update: EngineUpdate) {
        latest = update
        val best = update.lines.firstOrNull()?.pv?.firstOrNull()
        if (best != null) bestByDepth[update.depth] = best
    }

    fun confidence(): Confidence {
        if (bestByDepth.size < 3) return Confidence.LOW
        val recent = bestByDepth.entries.toList().takeLast(4).map { it.value }
        val stable = recent.distinct().size == 1
        val gap = gapCp()
        return when {
            stable && bestByDepth.size >= 4 && (gap ?: 0) >= 60 -> Confidence.HIGH
            stable || bestByDepth.size >= 6 -> Confidence.MEDIUM
            else -> Confidence.LOW
        }
    }

    private fun gapCp(): Int? {
        val u = latest ?: return null
        if (u.lines.size < 2) return null
        val a = u.lines[0]
        val b = u.lines[1]
        if (a.mateIn != null || b.mateIn != null) return 1000
        val ac = a.cp ?: return null
        val bc = b.cp ?: return null
        return ac - bc
    }

    fun report(explainer: Explainer? = null): AnalysisReport? {
        val u = latest ?: return null
        val pos = try { Fen.parse(fen) } catch (t: Throwable) { return null }
        val scored = u.lines.mapNotNull { line -> toScored(line, pos) }
            .sortedWith(compareBy({ it.rank }))
        return AnalysisReport(
            fen = fen,
            sideToMove = pos.sideToMove,
            depth = u.depth,
            seldepth = u.seldepth,
            nodes = u.nodes,
            nps = u.nps,
            timeMs = u.timeMs,
            moves = scored,
            confidence = confidence(),
            explanation = explainer?.explain(pos, scored)
        )
    }

    fun updates(): Int = bestByDepth.size

    private fun toScored(line: EngineLine, pos: Position): ScoredMove? {
        val copy = pos.copy()
        val sans = ArrayList<String>(line.pv.size)
        for (uci in line.pv) {
            val mv: Move = copy.moveFromUci(uci) ?: break
            sans.add(copy.sanFor(mv))
            copy.makeMove(mv)
        }
        val first = sans.firstOrNull() ?: return null
        return ScoredMove(
            rank = line.multipv,
            moveUci = line.pv.first(),
            san = first,
            cp = line.cp,
            mateIn = line.mateIn,
            pvSan = sans,
            pvUci = line.pv
        )
    }
}

object EvalFormat {

    /** "+0.35", "-1.20", "M3", "-M2" - always from White's point of view for display. */
    fun whitePerspective(cp: Int?, mateIn: Int?, sideToMove: Int): String {
        if (mateIn != null) {
            val signed = if (sideToMove == WHITE) mateIn else -mateIn
            return if (signed > 0) "M$signed" else "-M${-signed}"
        }
        if (cp == null) return "-"
        val signed = if (sideToMove == WHITE) cp else -cp
        val pawns = signed / 100.0
        return if (pawns > 0) "+%.2f".format(pawns) else "%.2f".format(pawns)
    }

    fun sidePerspective(cp: Int?, mateIn: Int?): String {
        if (mateIn != null) return if (mateIn > 0) "M$mateIn" else "-M${-mateIn}"
        if (cp == null) return "-"
        val pawns = cp / 100.0
        return if (pawns > 0) "+%.2f".format(pawns) else "%.2f".format(pawns)
    }

    /** A 0..1 bar value for White, for the evaluation bar. */
    fun barFraction(cp: Int?, mateIn: Int?, sideToMove: Int): Float {
        if (mateIn != null) {
            val signed = if (sideToMove == WHITE) mateIn else -mateIn
            return if (signed > 0) 1f else 0f
        }
        val signed = (cp ?: 0).let { if (sideToMove == WHITE) it else -it }
        val clamped = signed.coerceIn(-800, 800)
        return (clamped + 800) / 1600f
    }
}
