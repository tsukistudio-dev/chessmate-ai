package com.tsukistudio.chessmate

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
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
        composeRule.onNodeWithText("Test engine").assertIsDisplayed()
        composeRule.onNodeWithText("Rated-game guard").assertIsDisplayed()
    }

    @Test
    fun boardScreenRendersAndOffersAnalysis() {
        composeRule.onNodeWithText("Board").performClick()
        composeRule.onNodeWithText("Analyse").assertIsDisplayed()
        composeRule.onNodeWithText("Moves").assertIsDisplayed()
    }

    @Test
    fun settingsScreenShowsPresets() {
        composeRule.onNodeWithText("Engine").performClick()
        composeRule.onNodeWithText("Quick").assertIsDisplayed()
        composeRule.onNodeWithText("Deep").assertIsDisplayed()
    }
}
