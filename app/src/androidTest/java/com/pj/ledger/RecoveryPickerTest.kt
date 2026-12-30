package com.pj.ledger

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

class RecoveryPickerTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun restoreReachesSystemPickerAndCanRetryAfterCancellation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val filter = IntentFilter(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            addDataType("*/*")
        }
        val monitor = instrumentation.addMonitor(filter,
            Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true)
        try {
            compose.waitUntil(10000) {
                compose.onAllNodesWithText("More").fetchSemanticsNodes().isNotEmpty() ||
                    compose.onAllNodesWithText("Skip setup").fetchSemanticsNodes().isNotEmpty()
            }
            if (compose.onAllNodesWithText("Skip setup").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithText("Skip setup").performClick()
                compose.waitUntil(10000) { compose.onAllNodesWithText("More").fetchSemanticsNodes().isNotEmpty() }
            }
            compose.onNodeWithText("More").performClick()
            compose.onNodeWithText("Settings").performScrollTo().performClick()
            fun expand(title: String) = compose.onNode(hasText(title) and hasClickAction())
                .performScrollTo().performClick()
            compose.onNodeWithText("Wipe financial records").assertDoesNotExist()
            expand("Profile & setup")
            compose.onNodeWithText("Edit name and setup").assertExists()
            expand("Security")
            compose.onNodeWithText("Edit name and setup").assertDoesNotExist()
            compose.onNodeWithText("Super Admin").assertExists()
            expand("Data tools")
            compose.onNodeWithText("Super Admin").assertDoesNotExist()
            compose.onNodeWithText("Wipe financial records").assertExists()
            compose.onNodeWithText("Backup and recovery").assertDoesNotExist()
            compose.onNodeWithText("Backup & Recovery").assertDoesNotExist()
            compose.onNodeWithContentDescription("Back to More").performClick()
            expand("Backup & Recovery")
            compose.onNodeWithContentDescription("Back to More").performClick()
            compose.onNodeWithText("Settings").assertExists()
            expand("Backup & Recovery")
            compose.onNodeWithText("Wipe financial records").assertDoesNotExist()
            expand("Local storage")
            compose.onNodeWithText("Automatic local backup").assertExists()
            compose.onNodeWithContentDescription("Back to backups").performClick()
            expand("Google Drive")
            compose.onNodeWithText("Back up now").assertDoesNotExist()
            compose.onNodeWithContentDescription("Back to backups").performClick()
            expand("Restore backup")
            compose.onNodeWithText("Cancel").performClick()
            expand("Export encrypted file")
            compose.onNodeWithText("File password").assertExists()
            compose.onNodeWithText("Cancel").performClick()
            repeat(2) { index ->
                compose.onNodeWithText("Import backup file").performScrollTo().performClick()
                compose.onNodeWithText("Choose local file").performClick()
                compose.waitUntil(10000) {
                    monitor.hits == index + 1 &&
                        compose.onAllNodesWithText("Choose local file").fetchSemanticsNodes().isEmpty()
                }
                compose.onNodeWithText("Import backup file").assertExists()
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }
}
