package com.msusman.droidforce

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * Instrumented test, which will execute on an Android device.
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
@RunWith(AndroidJUnit4::class)
class ChatGenerationFlowTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun stoppingGenerationAllowsTheSameQuestionToBeSentAgain() {
        val prompt = "پاکستان کا سب سے بڑا صوبہ کون سا ہے اور اس کی کل آبادی کتنی ہے؟"

        // Start from a fresh conversation. This test requires the model to be installed
        // on each device; it deliberately exercises the real local inference engine.
        // Fail before opening a chat so a missing model never enters the download flow.
        val filesDir = InstrumentationRegistry.getInstrumentation().targetContext.filesDir
        val modelsDir = java.io.File(filesDir, "models")
        val modelExists = modelsDir.listFiles()?.any {
            (it.extension == "litertlm" || it.extension == "bin") && it.length() > 0L
        } == true || filesDir.listFiles()?.any {
            (it.extension == "litertlm" || it.extension == "bin") && it.length() > 0L
        } == true
        assertTrue(
            "On-device model is missing. Install it once in DroidForce before running this UI test; the test will not download it.",
            modelExists
        )

        composeRule.onNodeWithContentDescription("New conversation").performClick()
        waitForText("Ask anything…", 20)

        composeRule.onNodeWithText("Ask anything…").performClick()
        composeRule.onNodeWithText("Ask anything…").performTextInput(prompt)
        composeRule.onNodeWithContentDescription("Send message").performClick()

        waitForContentDescription("Stop generating", 30)
        composeRule.onNodeWithContentDescription("Stop generating").performClick()
        waitForContentDescription("Send message", 60)

        composeRule.onNodeWithText("Ask anything…").performClick()
        composeRule.onNodeWithText("Ask anything…").performTextInput(prompt)
        composeRule.onNodeWithContentDescription("Send message").performClick()

        waitUntil(30) { composeRule.onAllNodesWithText(prompt).fetchSemanticsNodes().size >= 2 }
        waitForContentDescription("Stop generating", 30)
        // The second generation may take a while on a phone. Wait for it to end, then
        // check the specific regression reported in the screenshot.
        waitForContentDescription("Send message", 180)
        composeRule.onAllNodesWithText("Error: A response is already being generated.")
            .assertCountEquals(0)
    }

    private fun waitForText(text: String, seconds: Long) {
        waitUntil(seconds) { composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText(text).assertIsDisplayed()
    }

    private fun waitForContentDescription(description: String, seconds: Long) {
        waitUntil(seconds) {
            composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitUntil(seconds: Long, condition: () -> Boolean) {
        composeRule.waitUntil(timeoutMillis = TimeUnit.SECONDS.toMillis(seconds), condition = condition)
    }
}
