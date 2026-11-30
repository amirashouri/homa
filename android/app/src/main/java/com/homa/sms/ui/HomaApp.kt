package com.homa.sms.ui

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.homa.sms.data.LayoutMode
import com.homa.sms.data.SettingsStore
import com.homa.sms.ui.common.pagePushEnter
import com.homa.sms.ui.common.pagePushExit
import com.homa.sms.ui.conversations.ArchivedScreen
import com.homa.sms.ui.conversations.ConversationsScreen
import com.homa.sms.ui.newmessage.NewMessageScreen
import com.homa.sms.ui.rules.FilterRulesScreen
import com.homa.sms.ui.settings.AboutScreen
import com.homa.sms.ui.settings.BackupScreen
import com.homa.sms.ui.settings.BlockedSendersScreen
import com.homa.sms.ui.settings.FilterSandboxScreen
import com.homa.sms.ui.settings.PermissionsScreen
import com.homa.sms.ui.settings.SettingsScreen
import com.homa.sms.ui.thread.ThreadScreen

private const val SHORTCUT_NEW_MESSAGE = "new_message"
private const val SHORTCUT_OPEN_SPAM = "open_spam"
private const val SHORTCUT_SEARCH = "search"

@Composable
fun HomaApp(
    initialAddress: String?,
    initialThreadId: Long,
    initialAddresses: List<String> = emptyList(),
    initialBody: String? = null,
    initialShortcut: String? = null,
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val settings by SettingsStore.get(context).settings.collectAsState()
    val systemDirection = LocalLayoutDirection.current
    val systemDensity = LocalDensity.current

    val direction = when (settings.layoutMode) {
        LayoutMode.SYSTEM -> systemDirection
        LayoutMode.RTL -> LayoutDirection.Rtl
        LayoutMode.LTR -> LayoutDirection.Ltr
    }
    // The font scale multiplier is layered on top of the system accessibility
    // setting instead of replacing it.
    val scaledDensity = remember(systemDensity, settings.fontScale) {
        Density(systemDensity.density, systemDensity.fontScale * settings.fontScale)
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides direction,
        LocalDensity provides scaledDensity,
    ) {
        val addresses = (initialAddresses + listOfNotNull(initialAddress))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        // Null unless the debug lab is installed; the screens then simply hide
        // the test-lab action.
        val onOpenTestLab: (() -> Unit)? = remember(context) {
            DebugLab.intent(context)?.let { intent -> { context.startActivity(intent) } }
        }
        val draft = initialBody.orEmpty()
        val startDestination = when {
            initialThreadId > 0 -> "thread/$initialThreadId" +
                if (draft.isNotBlank()) "?draft=${Uri.encode(draft)}" else ""
            addresses.size == 1 ->
                "threadByAddress/${Uri.encode(addresses.first())}" +
                    if (draft.isNotBlank()) "?draft=${Uri.encode(draft)}" else ""
            addresses.size > 1 ->
                "newMessage?body=${Uri.encode(draft)}&recipients=${Uri.encode(addresses.joinToString(","))}"
            draft.isNotBlank() -> "newMessage?body=${Uri.encode(draft)}"
            initialShortcut == SHORTCUT_NEW_MESSAGE -> "newMessage"
            else -> "conversations"
        }

        val rtl = direction == LayoutDirection.Rtl
        // The backdrop is the colour every Scaffold paints. The page transition
        // keeps both pages opaque, so it is only visible on the very first
        // frame of the process, where it hides the platform window background
        // (which is the theme's, not the app's).
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                enterTransition = { pagePushEnter(forward = true, rtl = rtl) },
                exitTransition = { pagePushExit(forward = true, rtl = rtl) },
                popEnterTransition = { pagePushEnter(forward = false, rtl = rtl) },
                popExitTransition = { pagePushExit(forward = false, rtl = rtl) },
            ) {
                composable("conversations") {
                    ConversationsScreen(
                        onOpenThread = { id -> navController.navigate("thread/$id") },
                        onOpenThreadByAddress = { address ->
                            navController.navigate("threadByAddress/${Uri.encode(address)}")
                        },
                        onOpenRules = { navController.navigate("rules") },
                        onOpenArchive = { navController.navigate("archived") },
                        onNewMessage = { navController.navigate("newMessage") },
                        onOpenSettings = { navController.navigate("settings") },
                        onOpenPermissions = { navController.navigate("settings/permissions") },
                        initialSpamTab = initialShortcut == SHORTCUT_OPEN_SPAM,
                        initialSearch = initialShortcut == SHORTCUT_SEARCH,
                        onOpenTestLab = onOpenTestLab,
                    )
                }
                composable("archived") {
                    ArchivedScreen(
                        onOpenThread = { id -> navController.navigate("thread/$id") },
                        onOpenThreadByAddress = { address ->
                            navController.navigate("threadByAddress/${Uri.encode(address)}")
                        },
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(
                    route = "thread/{threadId}?draft={draft}",
                    arguments = listOf(
                        navArgument("threadId") { type = NavType.LongType },
                        navArgument("draft") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    ThreadScreen(
                        threadId = entry.arguments?.getLong("threadId"),
                        initialDraft = Uri.decode(entry.arguments?.getString("draft").orEmpty()),
                        onBack = { navController.popBackStack() },
                        onOpenTestLab = onOpenTestLab,
                    )
                }
                composable(
                    route = "threadByAddress/{address}?draft={draft}",
                    arguments = listOf(
                        navArgument("address") { type = NavType.StringType },
                        navArgument("draft") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    ThreadScreen(
                        address = Uri.decode(entry.arguments?.getString("address").orEmpty()),
                        initialDraft = Uri.decode(entry.arguments?.getString("draft").orEmpty()),
                        onBack = { navController.popBackStack() },
                        onOpenTestLab = onOpenTestLab,
                    )
                }
                composable(
                    route = "newMessage?body={body}&recipients={recipients}",
                    arguments = listOf(
                        navArgument("body") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("recipients") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    val recipients = Uri.decode(entry.arguments?.getString("recipients").orEmpty())
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    NewMessageScreen(
                        initialAddresses = recipients,
                        initialBody = Uri.decode(entry.arguments?.getString("body").orEmpty())
                            .takeIf { it.isNotBlank() },
                        onBack = { navController.popBackStack() },
                        onSent = {
                            // Return to the conversation list that is already in the
                            // back stack. Popping keeps its composition state, its
                            // scroll position and its ViewModel; navigating with an
                            // inclusive popUpTo tore all of that down and rebuilt
                            // the paging list from scratch just to show it again.
                            // Only a share-intent launch that starts at the composer
                            // has no list to pop back to, and then a fresh one is
                            // pushed as before.
                            if (!navController.popBackStack("conversations", inclusive = false)) {
                                navController.navigate("conversations") {
                                    popUpTo(navController.graph.startDestinationId) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        },
                    )
                }
                composable("rules") {
                    FilterRulesScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSandbox = { navController.navigate("sandbox") },
                    )
                }
                composable("sandbox") {
                    FilterSandboxScreen(onBack = { navController.popBackStack() })
                }
                composable("settings") {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenRules = { navController.navigate("rules") },
                        onOpenBlockedSenders = { navController.navigate("settings/blocked") },
                        onOpenSandbox = { navController.navigate("sandbox") },
                        onOpenPermissions = { navController.navigate("settings/permissions") },
                        onOpenBackup = { navController.navigate("settings/backup") },
                        onOpenAbout = { navController.navigate("settings/about") },
                    )
                }
                composable("settings/blocked") {
                    BlockedSendersScreen(onBack = { navController.popBackStack() })
                }
                composable("settings/permissions") {
                    PermissionsScreen(onBack = { navController.popBackStack() })
                }
                composable("settings/backup") {
                    BackupScreen(onBack = { navController.popBackStack() })
                }
                composable("settings/about") {
                    AboutScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}
