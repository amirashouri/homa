package com.homa.sms.ui.thread

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.homa.sms.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsSheet(
    muted: Boolean,
    sound: Boolean,
    vibration: Boolean,
    dndOverride: Boolean,
    dndAllowed: Boolean,
    onDismiss: () -> Unit,
    onMuteChanged: (Boolean) -> Unit,
    onSoundChanged: (Boolean) -> Unit,
    onVibrationChanged: (Boolean) -> Unit,
    onDndChanged: (Boolean) -> Unit,
    onOpenDndSettings: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text(
                stringResource(R.string.notification_settings),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            SettingRow(
                icon = Icons.Default.Notifications,
                label = stringResource(R.string.mute),
                checked = muted,
                onChange = onMuteChanged,
            )
            SettingRow(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                label = stringResource(R.string.notification_sound),
                checked = sound && !muted,
                enabled = !muted,
                onChange = onSoundChanged,
            )
            SettingRow(
                icon = Icons.Default.Vibration,
                label = stringResource(R.string.notification_vibration),
                checked = vibration && !muted,
                enabled = !muted,
                onChange = onVibrationChanged,
            )
            SettingRow(
                icon = Icons.Default.DoNotDisturbOn,
                label = stringResource(R.string.notification_dnd_override),
                checked = dndOverride && dndAllowed && !muted,
                enabled = dndAllowed && !muted,
                onChange = onDndChanged,
            )
            if (!dndAllowed) {
                Text(
                    stringResource(R.string.notification_dnd_hint),
                    modifier = Modifier.padding(horizontal = 24.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = onOpenDndSettings,
                    modifier = Modifier.padding(horizontal = 12.dp),
                ) {
                    Text(stringResource(R.string.open_notification_settings))
                }
            }
        }
    }
}

@Composable
private fun SettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = { onChange(it) },
                enabled = enabled,
            )
        },
        modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
    ) {
        Text(label)
    }
}
