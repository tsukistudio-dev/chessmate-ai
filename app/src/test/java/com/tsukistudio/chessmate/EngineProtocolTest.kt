package com.tsukistudio.chessmate

import com.tsukistudio.chessmate.analysis.AnalysisTracker
import com.tsukistudio.chessmate.analysis.Explainer
import com.tsukistudio.chessmate.engine.UciEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Talks to a real Stockfish binary over UCI. Skipped unless STOCKFISH_PATH points at one,
 * which the CI workflow provides, so the protocol layer is exercised on every build.
 */
class EngineProtocolTest {

    private fun engine(): UciEngine {
        val path = System.getenv("STOCKFISH_PATH") ?: ""
        assumeTrue("STOCKFISH_PATH not set", path.isNotEmpty() && File(path).canExecute())
        val engine = UciEngine(path)
        engine.start()
        return engine
    }

    @Test
    fun engineIdentifiesItselfAndAcceptsOptions() {
        val engine = engine()
        val id = engine.identity
        assertNotNull(id)
        assertTrue("engine should report a name", id!!.name.isNotEmpty())
        assertTrue("Threads option expected", id.options.any { it.name == "Threads" })
        assertTrue("Hash option expected", id.options.any { it.name == "Hash" })
        assertTrue("MultiPV option expected", id.options.any { it.name == "MultiPV" })
        engine.quit()
    }

    @Test
    fun analysisReturnsRankedAlternativesWithEvaluations() {
        val engine = engine()
        val fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val tracker = AnalysisTracker(fen)
        val result = engine.analyze(fen, multipv = 4, depth = 12, moveTimeMs = 800, onUpdate = { tracker.record(it) })
        val report = tracker.report(Explainer())
        assertNotNull("best move expected", result.bestMoveUci)
        assertNotNull(report)
        assertTrue("expected several ranked lines", report!!.moves.size >= 3)
        assertTrue("lines must have distinct moves", report.moves.map { it.moveUci }.distinct().size >= 3)
        assertNotNull("evaluation expected", report.moves.first().cp ?: report.moves.first().mateIn)
        engine.quit()
    }

    @Test
    fun findsAKnownMateAndAKnownTactic() {
        val engine = engine()
        val mateFen = "r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5Q2/PPPP1PPP/RNB1K1NR w KQkq - 4 4"
        val mateTracker = AnalysisTracker(mateFen)
        engine.analyze(mateFen, 1, 12, 1000, onUpdate = { mateTracker.record(it) })
        val mate = mateTracker.report()
        assertEquals("Qxf7#", mate?.moves?.firstOrNull()?.san)
        assertEquals(1, mate?.moves?.firstOrNull()?.mateIn)

        val tacticFen = "2rr3k/pp3pp1/1nnqbN1p/3pN3/2pP4/2P3Q1/PPB4P/R4RK1 w - - 0 1"
        val tacticTracker = AnalysisTracker(tacticFen)
        engine.analyze(tacticFen, 1, 16, 3000, onUpdate = { tacticTracker.record(it) })
        val tactic = tacticTracker.report(Explainer())
        assertEquals("Qg6", tactic?.moves?.firstOrNull()?.san)
        assertNotNull(tactic?.explanation)
        assertTrue(tactic!!.explanation!!.asText().isNotEmpty())
        engine.quit()
    }
}
