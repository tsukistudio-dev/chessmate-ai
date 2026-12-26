package com.tsukistudio.chessmate

import com.tsukistudio.chessmate.chess.Fen
import com.tsukistudio.chessmate.chess.squareName
import com.tsukistudio.chessmate.vision.BoardReader
import com.tsukistudio.chessmate.vision.GrayImage
import com.tsukistudio.chessmate.vision.Templates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.imageio.ImageIO

/**
 * Runs the recognition pipeline on synthetic screenshots built from the cburnett piece set:
 * a phone-sized screenshot, a smaller board on a different colour scheme, and a blurred one.
 *
 * The expected position is r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R.
 * These are renderings, not captures of a real chess site, so they prove the pipeline and the
 * detector; they do not prove accuracy against every site's own piece art.
 */
class VisionPipelineTest {

    private val expected = Fen.parse("r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4")

    private fun templates(): Templates {
        val stream = javaClass.classLoader!!.getResourceAsStream("templates.dat")
        assertNotNull("templates.dat must be on the test classpath", stream)
        return Templates.fromBytes(stream!!.readBytes())
    }

    private fun loadGray(name: String): GrayImage {
        val stream = javaClass.classLoader!!.getResourceAsStream(name)
        assertNotNull("$name must be on the test classpath", stream)
        val img = ImageIO.read(stream)
        val argb = IntArray(img.width * img.height)
        img.getRGB(0, 0, img.width, img.height, argb, 0, img.width)
        return GrayImage.fromArgb(argb, img.width, img.height)
    }

    private fun read(name: String): Pair<Int, List<String>> {
        val result = BoardReader(templates()).read(loadGray(name))
        assertNotNull("$name: no board was detected", result)
        val wrong = (0..63).filter { result!!.pieces[it] != expected.squares[it] }
            .map { "${squareName(it)} got=${result.pieces[it]} want=${expected.squares[it]}" }
        return (64 - wrong.size) to wrong
    }

    @Test
    fun findsTheBoardInAPhoneScreenshot() {
        val result = BoardReader(templates()).read(loadGray("shots/shot_cburnett.png"))
        assertNotNull(result)
        assertEquals(140, result!!.rect.x)
        assertEquals(760, result.rect.y)
        assertTrue("board size should be within a few pixels", kotlin.math.abs(result.rect.size - 800) <= 6)
        assertTrue("the board should score well above the threshold", result.rect.score > 0.7)
    }

    @Test
    fun readsEverySquareOfTheStandardScreenshot() {
        val (correct, wrong) = read("shots/shot_cburnett.png")
        assertEquals("wrong squares: $wrong", 64, correct)
    }

    @Test
    fun readsASmallerBoardOnADifferentTheme() {
        val (correct, wrong) = read("shots/shot_small.png")
        assertTrue("only $correct/64 correct: $wrong", correct >= 62)
    }

    @Test
    fun copesWithASlightlyBlurredCapture() {
        val (correct, wrong) = read("shots/shot_blur.png")
        assertTrue("only $correct/64 correct: $wrong", correct >= 62)
    }

    @Test
    fun anEmptyScreenshotHasNoBoard() {
        val blank = GrayImage(400, 800, IntArray(400 * 800) { 30 })
        assertEquals(null, BoardReader(templates()).read(blank))
    }
}
