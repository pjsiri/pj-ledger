package com.pj.ledger.ui.settings

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.pj.ledger.data.preferences.DisplaySettings
import com.pj.ledger.data.preferences.SetupStep
import com.pj.ledger.ui.components.Glyph
import com.pj.ledger.ui.components.GlyphIcon
import com.pj.ledger.ui.setup.SetupSettings

private enum class Section(val title: String, val glyph: Glyph) {
    Profile("Profile & setup", Glyph.Profile),
    Security("Security", Glyph.Shield),
    Backup("Backup and recovery", Glyph.Archive),
    Tools("Data tools", Glyph.Settings)
}

@Composable
internal fun SettingsSections(
    settings: DisplaySettings,
    allowed: Boolean,
    notice: String?,
    recovery: RecoveryViewModel,
    setup: (SetupStep) -> Unit,
    photo: (Boolean) -> Unit,
    enable: () -> Unit,
    disable: () -> Unit,
    admin: () -> Unit
) {
    var open by rememberSaveable { mutableStateOf<Section?>(null) }
    val colors = MaterialTheme.colorScheme
    val capture = when {
        !allowed -> "Screenshots blocked"
        settings.lock -> "Screenshots allowed this session"
        else -> "Screenshots allowed"
    }
    val muted = colors.onSurfaceVariant
    notice?.let { Text(it, color = colors.error) }
    Section.entries.forEach { section ->
        val expanded = open == section
        val detail = when (section) {
            Section.Profile -> when {
                settings.hidden -> "Profile hidden"
                settings.setupStep != SetupStep.WELCOME -> "Resume setup · " + settings.setupStep.title
                else -> settings.displayName.ifBlank { "Name, photo and ledger setup" }
            }
            Section.Security -> (if (settings.lock) "Lock on" else "Lock off") + " · " + capture
            Section.Backup -> {
                val status by recovery.backupState.collectAsState()
                when {
                    status.localError != null || status.cloudError != null -> "Backup needs attention"
                    settings.hidden -> "Local, Drive and external files"
                    else -> status.copies.firstOrNull { !it.safety }?.let { "Local · " + backupDate(it.time) }
                        ?: (recovery.lastBackup ?: settings.lastBackup)?.let { "Export · $it" }
                        ?: "Local, Drive and external files"
                }
            }
            Section.Tools -> "CSV export, profile encryption and reset"
        }
        val accent = when (section) {
            Section.Security -> colors.secondary
            Section.Tools -> colors.tertiary
            else -> colors.primary
        }
        OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.outlinedCardColors(containerColor = colors.surface)) {
            Column(Modifier.animateContentSize()) {
                Row(Modifier.fillMaxWidth().semantics {
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                }.clickable(role = Role.Button, onClickLabel = if (expanded) "Collapse" else "Expand") {
                    open = if (expanded) null else section
                }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = RoundedCornerShape(12.dp), color = accent.copy(alpha = 0.1f), contentColor = accent) {
                        Box(Modifier.padding(7.dp)) { GlyphIcon(section.glyph) }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(section.title, style = MaterialTheme.typography.titleMedium)
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    val angle by animateFloatAsState(if (expanded) 270f else 90f, label = "Section arrow")
                    Box(Modifier.rotate(angle)) { GlyphIcon(Glyph.Next) }
                }
                if (expanded) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (section) {
                            Section.Profile -> {
                                SetupSettings(settings, setup)
                                if (!settings.hidden) {
                                    OutlinedButton({ photo(false) }, Modifier.fillMaxWidth()) {
                                        Text(if (settings.photo == null) "Add profile photo" else "Change profile photo")
                                    }
                                    if (settings.photo != null) TextButton({ photo(true) }) { Text("Remove profile photo") }
                                }
                            }
                            Section.Security -> {
                                Text("Lock when you leave or after five minutes idle. Use biometrics or your phone’s screen lock.",
                                    style = MaterialTheme.typography.bodyMedium, color = muted)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (settings.lock) TextButton(disable) { Text("Disable lock") }
                                    else Button(enable) { Text("Enable app lock") }
                                    OutlinedButton(admin) { Text("Super Admin") }
                                }
                            }
                            Section.Backup, Section.Tools -> RecoverySettings(recovery,
                                recovery.lastBackup ?: settings.lastBackup, settings.hidden, section == Section.Tools)
                        }
                    }
                }
            }
        }
    }
}
