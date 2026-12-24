package com.pj.ledger

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
                compose.onAllNodesWithText("More").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("More").performClick()
            compose.onNodeWithText("Settings").performScrollTo().performClick()
            repeat(2) { index ->
                compose.onNodeWithText("Restore or import encrypted file").performScrollTo().performClick()
                compose.onNodeWithText("Choose local file").performClick()
                compose.waitUntil(10000) {
                    monitor.hits == index + 1 &&
                        compose.onAllNodesWithText("Choose local file").fetchSemanticsNodes().isEmpty()
                }
                compose.onNodeWithText("Restore or import encrypted file").assertExists()
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }
}
