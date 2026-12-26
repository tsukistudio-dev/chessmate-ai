package com.tsukistudio.chessmate

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.onNodeWithTag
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
        composeRule.onNodeWithText("Test engine").assertExists()
        composeRule.onNodeWithText("Rated-game guard").assertExists()
    }

    @Test
    fun boardScreenRendersAndOffersAnalysis() {
        composeRule.onNodeWithTag("nav_board").performClick()
        composeRule.onNodeWithTag("chess_board").assertExists()
        composeRule.onNodeWithTag("analyse_button").assertExists()
    }

    @Test
    fun settingsScreenShowsPresets() {
        composeRule.onNodeWithTag("nav_engine").performClick()
        composeRule.onNodeWithText("Quick").assertExists()
        composeRule.onNodeWithText("Deep").assertExists()
    }
}
