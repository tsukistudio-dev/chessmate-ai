package com.tsukistudio.chessmate

import com.tsukistudio.chessmate.chess.ChessGame
import com.tsukistudio.chessmate.chess.Fen
import com.tsukistudio.chessmate.chess.START_FEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Move generation is checked against the standard perft positions, which is how chess code is verified. */
class ChessRulesTest {

    private fun perft(fen: String, depth: Int): Long = Fen.parse(fen).perft(depth)

    @Test
    fun startPositionPerft() {
        assertEquals(20L, perft(START_FEN, 1))
        assertEquals(400L, perft(START_FEN, 2))
        assertEquals(8902L, perft(START_FEN, 3))
        assertEquals(197281L, perft(START_FEN, 4))
    }

    @Test
    fun kiwipetePerft() {
        val fen = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        assertEquals(48L, perft(fen, 1))
        assertEquals(2039L, perft(fen, 2))
        assertEquals(97862L, perft(fen, 3))
    }

    @Test
    fun enPassantAndPromotionPositions() {
        assertEquals(14L, perft("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 1))
        assertEquals(191L, perft("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 2))
        assertEquals(6L, perft("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 1))
        assertEquals(264L, perft("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 2))
    }

    @Test
    fun castlingIsOnlyGeneratedWhenLegal() {
        val fen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        val moves = Fen.parse(fen).legalMoves().map { it.uci() }
        assertTrue(moves.contains("e1g1"))
        assertTrue(moves.contains("e1c1"))
        val blocked = Fen.parse("r3k2r/8/8/8/8/8/8/R2QK2R w KQkq - 0 1").legalMoves().map { it.uci() }
        assertTrue(blocked.contains("e1g1"))
        assertTrue(!blocked.contains("e1c1"))
    }

    @Test
    fun sanAndPgnRoundTrip() {
        val game = ChessGame()
        listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6", "b5a4", "g8f6", "e1g1").forEach {
            assertTrue("$it should be legal", game.playUci(it))
        }
        assertEquals("O-O", game.sanHistory().last().second)
        val copy = ChessGame()
        assertTrue(copy.loadPgn(game.pgn()).isEmpty())
        assertEquals(game.fen(), copy.fen())
    }

    @Test
    fun checkmateAndStalemate() {
        val mate = ChessGame()
        listOf("f2f3", "e7e5", "g2g4", "d8h4").forEach { mate.playUci(it) }
        assertEquals("Checkmate - Black wins", mate.status().label())
        assertEquals("Stalemate - draw", ChessGame("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1").status().label())
    }

    @Test
    fun fenValidationRejectsImpossiblePositions() {
        var threw = false
        try {
            Fen.parse("8/8/8/8/8/8/8/8 w - - 0 1")
        } catch (e: IllegalArgumentException) {
            threw = true
        }
        assertTrue("an empty board must be rejected", threw)
    }

    @Test
    fun undoRedoRestoresTheSamePosition() {
        val game = ChessGame()
        game.playUci("e2e4")
        game.playUci("e7e5")
        val after = game.fen()
        game.undo()
        game.redo()
        assertEquals(after, game.fen())
    }
}
