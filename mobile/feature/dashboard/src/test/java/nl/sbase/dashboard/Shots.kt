package nl.sbase.dashboard

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithText
import com.github.takahirom.roborazzi.captureScreenRoboImage

/** The whole screen, with the sheet that is open on it. */
internal fun ComposeContentTestRule.sheetShot(name: String) {
    waitForIdle()
    captureScreenRoboImage(nl.sbase.testkit.shotPath(name))
}

internal fun ComposeContentTestRule.onAllNodesWithTextCount(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().size
