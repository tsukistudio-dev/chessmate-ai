package com.tsukistudio.chessmate

import com.tsukistudio.chessmate.chess.Fen
import com.tsukistudio.chessmate.chess.squareName
import com.tsukistudio.chessmate.vision.BoardReader
import com.tsukistudio.chessmate.vision.GrayImage
import com.tsukistudio.chessmate.vision.Templates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.util.zip.Inflater

/**
 * Runs the recognition pipeline on synthetic phone screenshots rendered from the cburnett piece set
 * (the lichess default): a full 1080x2400 screenshot, a smaller board on another colour scheme, and
 * a deliberately blurred one.
 *
 * The expected position is r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R.
 * These are renderings, not captures of a real chess site, so they prove the detector and the
 * pipeline; they do not prove accuracy against every site's own piece art.
 *
 * The screenshots are stored as compressed greyscale (magic "CMG1", width, height, deflate stream)
 * because a unit test here compiles against the Android API surface, which has no PNG decoder.
 */
class VisionPipelineTest {

    private val expectedPieces = Fen.parse("r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4")

    private fun templates(): Templates {
        val stream = javaClass.classLoader!!.getResourceAsStream("templates.dat")
        assertNotNull("templates.dat must be on the test classpath", stream)
        return Templates.fromBytes(stream!!.readBytes())
    }

    private fun loadGray(name: String): GrayImage {
        val stream = javaClass.classLoader!!.getResourceAsStream(name)
        assertNotNull("$name must be on the test classpath", stream)
        val input = DataInputStream(stream!!)
        val magic = ByteArray(4)
        input.readFully(magic)
        assertEquals("CMG1", String(magic))
        val width = input.readInt()
        val height = input.readInt()
        val compressed = input.readBytes()
        val inflater = Inflater()
        inflater.setInput(compressed)
        val raw = ByteArray(width * height)
        var read = 0
        while (read < raw.size) {
            val n = inflater.inflate(raw, read, raw.size - read)
            if (n == 0) {
                if (inflater.finished()) break
                if (inflater.needsInput()) break
            }
            read += n
        }
        inflater.end()
        assertEquals("decompressed size", width * height, read)
        val px = IntArray(raw.size) { raw[it].toInt() and 0xFF }
        return GrayImage(width, height, px)
    }

    private fun read(name: String): Pair<Int, List<String>> {
        val result = BoardReader(templates()).read(loadGray(name))
        assertNotNull("$name: no board was detected", result)
        val recognition = result!!
        val wrong = (0..63).filter { recognition.pieces[it] != expectedPieces.squares[it] }
            .map { "${squareName(it)} got=${recognition.pieces[it]} want=${expectedPieces.squares[it]}" }
        return (64 - wrong.size) to wrong
    }

    @Test
    fun findsTheBoardInAPhoneScreenshot() {
        val result = BoardReader(templates()).read(loadGray("shots/shot_cburnett.gray"))
        assertNotNull(result)
        assertEquals(140, result!!.rect.x)
        assertEquals(760, result.rect.y)
        assertTrue("board size should be within a few pixels", kotlin.math.abs(result.rect.size - 800) <= 8)
        assertTrue("the board should score well above the threshold", result.rect.score > 0.7)
    }

    @Test
    fun readsEverySquareOfTheStandardScreenshot() {
        val (correct, wrong) = read("shots/shot_cburnett.gray")
        assertEquals("wrong squares: $wrong", 64, correct)
    }

    @Test
    fun readsASmallerBoardOnADifferentTheme() {
        val (correct, wrong) = read("shots/shot_small.gray")
        assertTrue("only $correct/64 correct: $wrong", correct >= 62)
    }

    /**
     * chess.com draws its own piece art (the neo set), not cburnett. With the cburnett templates
     * alone this board reads 46/64; with the second template set in templates.dat it reads 64/64.
     */
    @Test
    fun readsAChessComBoardWithItsOwnPieceArt() {
        val (correct, wrong) = read("shots/shot_chesscom.gray")
        assertEquals("chess.com art: wrong squares: $wrong", 64, correct)
    }

    @Test
    fun copesWithASlightlyBlurredCapture() {
        val (correct, wrong) = read("shots/shot_blur.gray")
        assertTrue("only $correct/64 correct: $wrong", correct >= 62)
    }

    @Test
    fun anEmptyScreenshotHasNoBoard() {
        val blank = GrayImage(400, 800, IntArray(400 * 800) { 30 })
        assertNull(BoardReader(templates()).read(blank))
    }
}
