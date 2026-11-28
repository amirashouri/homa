package com.homa.sms.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.homa.sms.R
import com.homa.sms.util.AppPermissions
import com.homa.sms.util.PermissionGroup

/**
 * Permission onboarding and recovery (7.6.3). Every group explains why it is
 * needed, shows live state, and offers a grant request plus an app-settings
 * escape hatch for the "don't ask again" case.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val grantedStates = remember(refresh) {
        PermissionGroup.entries.associateWith { AppPermissions.isGranted(context, it) }
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refresh++ }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openAppSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        )
    }

    fun openNotificationSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        )
    }

    fun grant(group: PermissionGroup) {
        when (group) {
            PermissionGroup.NOTIFICATIONS -> {
                if (AppPermissions.notificationsPermissionRequestable()) {
                    launcher.launch(AppPermissions.groupPermissions(group).toTypedArray())
                } else {
                    openNotificationSettings()
                }
            }
            else -> launcher.launch(AppPermissions.groupPermissions(group).toTypedArray())
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.permissions)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(
                stringResource(R.string.permissions_intro),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))

            PermissionGroup.entries.forEach { group ->
                val granted = grantedStates[group] == true
                PermissionCard(
                    icon = group.icon(),
                    title = stringResource(group.titleRes()),
                    rationale = stringResource(group.rationaleRes()),
                    granted = granted,
                    required = group.required,
                    onGrant = { grant(group) },
                    onOpenSettings = {
                        if (group == PermissionGroup.NOTIFICATIONS) {
                            openNotificationSettings()
                        } else {
                            openAppSettings()
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
            }

            Text(
                stringResource(R.string.permissions_never_network),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    rationale: String,
    granted: Boolean,
    required: Boolean,
    onGrant: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val statusText = when {
        granted -> stringResource(R.string.permission_granted)
        required -> stringResource(R.string.permission_needed)
        else -> stringResource(R.string.permission_optional)
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = when {
                        granted -> MaterialTheme.colorScheme.primary
                        required -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            granted -> MaterialTheme.colorScheme.primary
                            required -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                if (granted) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(rationale, style = MaterialTheme.typography.bodySmall)
            if (!granted) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onGrant) {
                        Text(stringResource(R.string.grant))
                    }
                    TextButton(onClick = onOpenSettings) {
                        Text(stringResource(R.string.open_app_settings))
                    }
                }
            }
        }
    }
}

private fun PermissionGroup.titleRes(): Int = when (this) {
    PermissionGroup.SMS -> R.string.permission_sms_title
    PermissionGroup.CONTACTS -> R.string.permission_contacts_title
    PermissionGroup.NOTIFICATIONS -> R.string.permission_notifications_title
    PermissionGroup.PHONE_STATE -> R.string.permission_phone_title
}

private fun PermissionGroup.rationaleRes(): Int = when (this) {
    PermissionGroup.SMS -> R.string.permission_sms_rationale
    PermissionGroup.CONTACTS -> R.string.permission_contacts_rationale
    PermissionGroup.NOTIFICATIONS -> R.string.permission_notifications_rationale
    PermissionGroup.PHONE_STATE -> R.string.permission_phone_rationale
}

private fun PermissionGroup.icon(): ImageVector = when (this) {
    PermissionGroup.SMS -> Icons.Default.Sms
    PermissionGroup.CONTACTS -> Icons.Default.Contacts
    PermissionGroup.NOTIFICATIONS -> Icons.Default.Notifications
    PermissionGroup.PHONE_STATE -> Icons.Default.PhoneAndroid
}
