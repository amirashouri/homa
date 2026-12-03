package com.homa.sms.ui.settings

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.homa.sms.R
import com.homa.sms.data.AppSettings
import com.homa.sms.data.LayoutMode
import com.homa.sms.data.ListDensity
import com.homa.sms.data.SettingsStore
import com.homa.sms.data.ThemeMode
import com.homa.sms.ui.common.SectionHeader
import com.homa.sms.util.AppPermissions
import com.homa.sms.util.DefaultSms

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenBlockedSenders: () -> Unit,
    onOpenSandbox: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember { SettingsStore.get(context) }
    val settings by store.settings.collectAsStateWithLifecycle()

    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    var isDefault by remember { mutableStateOf(DefaultSms.isDefault(context)) }
    var missingPermissions by remember {
        mutableStateOf(AppPermissions.missingRequired(context))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefault = DefaultSms.isDefault(context)
                missingPermissions = AppPermissions.missingRequired(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isDefault = DefaultSms.isDefault(context)
    }

    fun requestDefaultRole() {
        val intent = DefaultSms.requestIntent(context)
        if (intent != null) {
            roleLauncher.launch(intent)
        } else {
            Toast.makeText(context, R.string.role_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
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
                .verticalScroll(rememberScrollState()),
        ) {
            if (!isDefault || missingPermissions.isNotEmpty()) {
                SetupCard(
                    missingPermissions = missingPermissions.size,
                    isDefault = isDefault,
                    onOpenPermissions = onOpenPermissions,
                    onRequestRole = ::requestDefaultRole,
                )
            }

            SectionHeader(stringResource(R.string.settings_appearance))
            SettingsRow(
                title = stringResource(R.string.theme),
                summary = themeLabel(settings),
                icon = Icons.Default.DarkMode,
                onClick = { dialog = SettingsDialog.THEME },
            )
            SettingsRow(
                title = stringResource(R.string.font_size),
                summary = fontScaleLabel(settings.fontScale),
                icon = Icons.Default.TextFields,
                onClick = { dialog = SettingsDialog.FONT_SIZE },
            )
            SettingsRow(
                title = stringResource(R.string.list_density),
                summary = densityLabel(settings.listDensity),
                icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                onClick = { dialog = SettingsDialog.DENSITY },
            )
            SettingsRow(
                title = stringResource(R.string.layout_direction),
                summary = layoutLabel(settings.layoutMode),
                icon = Icons.Default.SwapHoriz,
                onClick = { dialog = SettingsDialog.LAYOUT },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SettingsSwitchRow(
                    title = stringResource(R.string.wallpaper_colors),
                    summary = stringResource(R.string.wallpaper_colors_summary),
                    icon = Icons.Default.Palette,
                    checked = settings.wallpaperColors,
                    onCheckedChange = store::setWallpaperColors,
                )
            }

            HorizontalDivider()

            SectionHeader(stringResource(R.string.settings_filtering))
            SettingsRow(
                title = stringResource(R.string.filter_rules),
                summary = stringResource(R.string.filter_rules_summary),
                icon = Icons.Default.FilterAlt,
                onClick = onOpenRules,
            )
            SettingsRow(
                title = stringResource(R.string.blocked_senders),
                summary = stringResource(R.string.blocked_senders_summary),
                icon = Icons.Default.Block,
                onClick = onOpenBlockedSenders,
            )
            SettingsRow(
                title = stringResource(R.string.filter_sandbox),
                summary = stringResource(R.string.filter_sandbox_summary),
                icon = Icons.Default.Science,
                onClick = onOpenSandbox,
            )

            HorizontalDivider()

            SectionHeader(stringResource(R.string.settings_permissions))
            SettingsRow(
                title = stringResource(R.string.default_sms_app),
                summary = stringResource(
                    if (isDefault) R.string.default_app_ok else R.string.default_app_missing,
                ),
                icon = Icons.Default.CheckCircle,
                onClick = if (isDefault) null else ::requestDefaultRole,
            )
            SettingsRow(
                title = stringResource(R.string.permissions),
                summary = if (missingPermissions.isEmpty()) {
                    stringResource(R.string.permissions_ok)
                } else {
                    stringResource(R.string.permissions_missing, missingPermissions.size)
                },
                icon = Icons.Default.Lock,
                onClick = onOpenPermissions,
            )

            HorizontalDivider()

            SectionHeader(stringResource(R.string.settings_data))
            SettingsRow(
                title = stringResource(R.string.backup_retention),
                summary = stringResource(R.string.backup_retention_summary),
                icon = Icons.Default.Storage,
                onClick = onOpenBackup,
            )

            HorizontalDivider()

            SectionHeader(stringResource(R.string.settings_about))
            SettingsRow(
                title = stringResource(R.string.about_privacy),
                summary = stringResource(R.string.about_privacy_summary),
                icon = Icons.Default.Info,
                onClick = onOpenAbout,
            )

            Spacer(Modifier.height(24.dp))
        }
    }

    when (dialog) {
        SettingsDialog.THEME -> SingleChoiceDialog(
            title = stringResource(R.string.theme),
            options = listOf(
                SettingOption(ThemeMode.SYSTEM, stringResource(R.string.theme_system)),
                SettingOption(ThemeMode.LIGHT, stringResource(R.string.theme_light)),
                SettingOption(ThemeMode.DARK, stringResource(R.string.theme_dark)),
            ),
            selected = settings.themeMode,
            onSelect = store::setThemeMode,
            onDismiss = { dialog = null },
        )

        SettingsDialog.FONT_SIZE -> SingleChoiceDialog(
            title = stringResource(R.string.font_size),
            options = listOf(
                SettingOption(0.85f, stringResource(R.string.font_size_small)),
                SettingOption(1.0f, stringResource(R.string.font_size_default)),
                SettingOption(1.15f, stringResource(R.string.font_size_large)),
                SettingOption(1.30f, stringResource(R.string.font_size_largest)),
            ),
            selected = settings.fontScale,
            onSelect = store::setFontScale,
            onDismiss = { dialog = null },
        )

        SettingsDialog.DENSITY -> SingleChoiceDialog(
            title = stringResource(R.string.list_density),
            options = listOf(
                SettingOption(ListDensity.COMPACT, stringResource(R.string.density_compact)),
                SettingOption(
                    ListDensity.COMFORTABLE,
                    stringResource(R.string.density_comfortable),
                ),
            ),
            selected = settings.listDensity,
            onSelect = store::setListDensity,
            onDismiss = { dialog = null },
        )

        SettingsDialog.LAYOUT -> SingleChoiceDialog(
            title = stringResource(R.string.layout_direction),
            options = listOf(
                SettingOption(LayoutMode.SYSTEM, stringResource(R.string.layout_system)),
                SettingOption(LayoutMode.RTL, stringResource(R.string.layout_rtl)),
                SettingOption(LayoutMode.LTR, stringResource(R.string.layout_ltr)),
            ),
            selected = settings.layoutMode,
            onSelect = store::setLayoutMode,
            onDismiss = { dialog = null },
        )

        null -> Unit
    }
}

private enum class SettingsDialog { THEME, FONT_SIZE, DENSITY, LAYOUT }

@Composable
private fun SetupCard(
    missingPermissions: Int,
    isDefault: Boolean,
    onOpenPermissions: () -> Unit,
    onRequestRole: () -> Unit,
) {
    Card(
        modifier = Modifier.padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.finish_setup_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (!isDefault) {
                    stringResource(R.string.finish_setup_default_app)
                } else {
                    stringResource(R.string.finish_setup_permissions, missingPermissions)
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            if (!isDefault) {
                Button(onClick = onRequestRole) {
                    Text(stringResource(R.string.set_default_button))
                }
            } else {
                Button(onClick = onOpenPermissions) {
                    Text(stringResource(R.string.review_permissions))
                }
            }
        }
    }
}

@Composable
private fun themeLabel(settings: AppSettings): String = stringResource(
    when (settings.themeMode) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    },
)

@Composable
private fun densityLabel(density: ListDensity): String = stringResource(
    when (density) {
        ListDensity.COMPACT -> R.string.density_compact
        ListDensity.COMFORTABLE -> R.string.density_comfortable
    },
)

@Composable
private fun layoutLabel(mode: LayoutMode): String = stringResource(
    when (mode) {
        LayoutMode.SYSTEM -> R.string.layout_system
        LayoutMode.RTL -> R.string.layout_rtl
        LayoutMode.LTR -> R.string.layout_ltr
    },
)

@Composable
private fun fontScaleLabel(scale: Float): String {
    val options = listOf(
        0.85f to R.string.font_size_small,
        1.0f to R.string.font_size_default,
        1.15f to R.string.font_size_large,
        1.30f to R.string.font_size_largest,
    )
    val nearest = options.minByOrNull { kotlin.math.abs(it.first - scale) } ?: options[1]
    return stringResource(nearest.second)
}
