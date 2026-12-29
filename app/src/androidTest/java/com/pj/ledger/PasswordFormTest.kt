package com.pj.ledger

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import com.pj.ledger.ui.settings.PasswordForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PasswordFormTest {
    @get:Rule val compose = createComposeRule()

    @Test fun backupPassphrasesAreMaskedMatchedAndNotRestored() {
        val restoration = StateRestorationTester(compose)
        val demo = "temporary test phrase"
        var submitted = false
        restoration.setContent {
            PasswordForm(opening = false, busy = false) { submitted = it == demo }
        }
        val fields = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        val save = compose.onNodeWithText("Encrypt and choose location")
        fields.assertCountEquals(2)
        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.IsPasswordObfuscated, true))
            .assertCountEquals(2)
        fields[0].performTextInput(demo)
        fields[1].performTextInput("different test phrase")
        save.assertIsNotEnabled()
        fields[1].performTextReplacement(demo)
        save.assertIsEnabled()
        compose.onAllNodes(SemanticsMatcher("Display text contains passphrase") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains(demo) } == true
        }).assertCountEquals(0)
        val masked = "\u2022".repeat(demo.length)
        for (index in 0..1) {
            val layouts = mutableListOf<TextLayoutResult>()
            val gotLayout = fields[index].fetchSemanticsNode().config
                .getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts) == true
            assertTrue("Expected text layout result for password field $index", gotLayout)
            assertEquals(masked, layouts.single().layoutInput.text.text)
        }
        restoration.emulateSavedInstanceStateRestore()
        save.assertIsNotEnabled()
        fields[0].performTextInput(demo)
        save.assertIsNotEnabled()
        fields[1].performTextInput(demo)
        save.performScrollTo().performClick()
        compose.runOnIdle { assertTrue(submitted) }
        save.assertIsNotEnabled()
    }
}
