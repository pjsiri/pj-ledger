package com.pj.ledger.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pj.ledger.data.preferences.DisplaySettings
import com.pj.ledger.data.preferences.SetupStep
import com.pj.ledger.ui.components.LedgerMark
import com.pj.ledger.ui.components.LocalAmountsHidden

@Composable
internal fun SetupSettings(settings: DisplaySettings, start: (SetupStep) -> Unit) {
    if (settings.hidden) {
        Text("Show amounts to edit your profile or resume setup.")
    } else {
        if (settings.setupStep != SetupStep.WELCOME) {
            Button({ start(settings.setupStep) }, Modifier.fillMaxWidth()) {
                Text("Resume · " + settings.setupStep.title)
            }
        }
        OutlinedButton({ start(SetupStep.WELCOME) }, Modifier.fillMaxWidth()) { Text("Edit name and setup") }
    }
}

@Composable
internal fun LedgerSetup(
    settings: DisplaySettings,
    error: Boolean,
    move: (Boolean, SetupStep, String?) -> Unit,
    restore: () -> Unit,
    content: @Composable ColumnScope.(SetupStep, (SetupStep) -> Unit) -> Unit
) {
    val step = settings.setupStep
    val welcome = step == SetupStep.WELCOME
    val review = step == SetupStep.REVIEW
    val steps = SetupStep.entries
    var editingReview by rememberSaveable { mutableStateOf(false) }
    val returning = editingReview && !review
    var name by remember(settings.displayName) { mutableStateOf(settings.displayName) }
    fun navigate(target: SetupStep) {
        if (target == SetupStep.REVIEW) editingReview = false
        move(true, target, if (welcome) name else null)
    }
    fun later() = move(false, step, if (welcome) name else null)
    fun previous() {
        when {
            returning -> navigate(SetupStep.REVIEW)
            welcome -> later()
            else -> navigate(steps[step.ordinal - 1])
        }
    }
    BackHandler { previous() }
    CompositionLocalProvider(LocalAmountsHidden provides settings.hidden) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().imePadding().fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    if (welcome) LedgerMark(36.dp)
                    else TextButton({ previous() }) { Text("Back") }
                    TextButton({ later() }) { Text(if (welcome) "Skip setup" else "Finish later") }
                }
                LinearProgressIndicator(progress = { (step.ordinal + 1f) / steps.size },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
                key(step) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Step ${step.ordinal + 1} of ${steps.size}",
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(if (welcome) "Welcome to PJ’s Ledger" else step.title,
                            Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                        if (welcome) {
                            Text("Plan your finances in NZD. Your ledger stays local unless you export it or enable Drive backup. No account required.")
                            OutlinedTextField(name, { name = it.take(50) }, singleLine = true,
                                label = { Text("Display name (optional)") }, modifier = Modifier.fillMaxWidth())
                            Text("Save one entry at a time. Skip anything you don’t have handy and return in More → Settings.",
                                style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(restore, Modifier.fillMaxWidth()) { Text("Restore an encrypted backup") }
                            Text("For Google Drive, skip setup and open More → Settings → Backup and recovery.",
                                style = MaterialTheme.typography.bodySmall)
                        } else {
                            content(step) { target ->
                                if (review) editingReview = true
                                navigate(target)
                            }
                        }
                    }
                }
                if (error) Text("Couldn’t save setup progress. Check storage and try again.",
                    Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error)
                HorizontalDivider()
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!welcome && !review && !returning) {
                        TextButton({ navigate(steps[step.ordinal + 1]) }) { Text("Skip step") }
                    }
                    Button({
                        if (review) move(false, SetupStep.WELCOME, null)
                        else if (returning) navigate(SetupStep.REVIEW)
                        else navigate(steps[step.ordinal + 1])
                    }, Modifier.weight(1f).heightIn(min = 50.dp)) {
                        Text(when {
                            review -> "Open my ledger"
                            returning -> "Return to review"
                            welcome -> "Get started"
                            else -> "Continue"
                        })
                    }
                }
            }
        }
    }
}
