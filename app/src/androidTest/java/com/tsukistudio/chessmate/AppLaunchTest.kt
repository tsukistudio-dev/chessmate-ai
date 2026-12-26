package com.tsukistudio.chessmate

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith

/** Runs on an emulator in CI: the app must start, render and navigate. */
@RunWith(AndroidJUnit4::class)
class AppLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun dismissFirstRunWarning() {
        // The app explains the cheating risk once, on first launch.
        runCatching { composeRule.onNodeWithText("I understand").performClick() }
    }

    @Test
    fun homeScreenShowsEngineAndGuardState() {
        composeRule.onNodeWithText("ChessMate AI").assertIsDisplayed()
        composeRule.onNodeWithText("Test engine").assertExists()
        composeRule.onNodeWithText("Rated-game guard").assertExists()
    }

    @Test
    fun boardScreenRendersAndOffersAnalysis() {
        composeRule.onNodeWithTag("nav_board").performClick()
        composeRule.onNodeWithTag("chess_board").assertExists()
        composeRule.onNodeWithTag("analyse_button").assertExists()
    }

    /**
     * Captures the four screens as PNGs in the app's external files dir, so the CI job can pull
     * them and a human can look at what actually rendered.
     */
    @Test
    fun overlayServiceStarts() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val intent = com.tsukistudio.chessmate.overlay.OverlayService.intent(context)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        var running = false
        for (i in 0 until 20) {
            Thread.sleep(200)
            if (com.tsukistudio.chessmate.overlay.OverlayService.running.value) {
                running = true
                break
            }
        }
        assertTrue("the floating panel service should report running", running)
        context.stopService(intent)
    }

    @Test
    fun captureScreens() {
        val dir = java.io.File(
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .targetContext.getExternalFilesDir(null), "shots"
        )
        dir.mkdirs()
        fun shoot(name: String) {
            val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
            java.io.FileOutputStream(java.io.File(dir, name)).use { out ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        shoot("01-home.png")
        composeRule.onNodeWithTag("nav_board").performClick()
        composeRule.waitForIdle()
        shoot("02-board.png")
        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        shoot("03-settings.png")
        composeRule.onNodeWithTag("nav_about").performClick()
        composeRule.waitForIdle()
        shoot("04-about.png")
    }

    @Test
    fun settingsScreenShowsPresets() {
        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.onNodeWithText("Quick").assertExists()
        composeRule.onNodeWithText("Deep").assertExists()
    }
}
