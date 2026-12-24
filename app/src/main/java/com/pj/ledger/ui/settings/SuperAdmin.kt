package com.pj.ledger.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.pj.ledger.data.preferences.DisplaySettings

internal fun DisplaySettings.screenshotsAllowed(unlocked: Boolean, approved: Boolean): Boolean =
    !setupActive && if (lock) unlocked && approved else !secure

@Composable
internal fun SuperAdmin(settings: DisplaySettings, allowed: Boolean, allow: (Boolean) -> Unit, close: () -> Unit) {
    AlertDialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = close,
        title = { Text("Super Admin") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth().toggleable(
                    value = allowed,
                    role = Role.Switch, onValueChange = allow
                ).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Allow screenshots", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(allowed, null)
                }
                Text(if (settings.lock) "Only for this unlocked session. Locking the app or leaving it blocks screenshots again."
                    else "Allowing screenshots also allows previews in recent apps. Financial details may be visible.")
                Text("Close this menu to take a screenshot. Super Admin always stays protected.",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(close) { Text("Done") } }
    )
}
