package com.homa.sms.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.homa.sms.data.MessageSync
import com.homa.sms.data.SettingsStore
import com.homa.sms.ui.common.LocalContactsVersion
import com.homa.sms.ui.common.pagePushEnter
import com.homa.sms.ui.common.pagePushExit
import com.homa.sms.ui.conversations.ArchivedScreen
import com.homa.sms.ui.conversations.ConversationsScreen
import com.homa.sms.ui.conversations.ImportProgressCard
import com.homa.sms.util.ContactUtils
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

/** The always-present root of the back stack. */
private const val ROUTE_CONVERSATIONS = "conversations"

/**
 * A destination asked for from outside the app: a tapped notification, a share
 * target, a compose intent or a launcher shortcut.
 *
 * The request is navigated to *after* the graph exists, never used as the
 * graph's start destination. Navigation Compose resolves a start destination
 * route with [androidx.navigation.NavGraph.findNode], which matches the route
 * but throws the parsed arguments away and calls `setGraph(graph, null)`. So a
 * start destination of `thread/11` opened the thread with `threadId = 0`, and
 * `threadByAddress/0912…` opened it with a blank address: an empty thread with
 * an empty title and nothing beneath it for the back arrow to pop.
 */
internal data class RouteRequest(
    val route: String,
    val openSpam: Boolean = false,
    val openSearch: Boolean = false,
) {
    companion object {
        fun from(intent: Intent?): RouteRequest? {
            if (intent == null) return null
            val shortcut = intent.getStringExtra("homaShortcut")
            val route = startRoute(
                initialAddress = intent.getStringExtra("address"),
                initialThreadId = intent.getLongExtra("threadId", -1L),
                initialAddresses = intent.getStringArrayListExtra("addresses").orEmpty(),
                initialBody = intent.getStringExtra("body"),
                initialShortcut = shortcut,
                compose = intent.getBooleanExtra("compose", false),
            )
            val openSpam = shortcut == SHORTCUT_OPEN_SPAM
            val openSearch = shortcut == SHORTCUT_SEARCH
            // A shortcut that only switches the inbox tab has no destination of
            // its own, but it is still a request.
            if (route == ROUTE_CONVERSATIONS && !openSpam && !openSearch) return null
            return RouteRequest(route = route, openSpam = openSpam, openSearch = openSearch)
        }
    }
}

@Composable
internal fun HomaApp(
    request: RouteRequest? = null,
    onRequestHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val settings by SettingsStore.get(context).settings.collectAsStateWithLifecycle()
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

    // One subscription for every row's name and photo; see LocalContactsVersion.
    val contactsVersion by ContactUtils.contactChanges.collectAsStateWithLifecycle()

    CompositionLocalProvider(
        LocalLayoutDirection provides direction,
        LocalDensity provides scaledDensity,
        LocalContactsVersion provides contactsVersion,
    ) {
        // Null unless the debug lab is installed; the screens then simply hide
        // the test-lab action.
        val onOpenTestLab: (() -> Unit)? = remember(context) {
            DebugLab.intent(context)?.let { intent -> { context.startActivity(intent) } }
        }
        // Every thread is opened by navigating from the inbox, so the arrow
        // (and the system back gesture) always has somewhere to go. The
        // fallback keeps back from ever becoming a no-op.
        val onBackOrHome: () -> Unit = remember(navController) {
            {
                if (!navController.popBackStack()) {
                    navController.navigate(ROUTE_CONVERSATIONS) {
                        popUpTo(navController.graph.startDestinationId) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        }

        // The inbox tab a launcher shortcut asked for. Kept as screen state so
        // clearing the consumed request does not lose it.
        var spamTab by rememberSaveable { mutableStateOf(false) }
        var searchTab by rememberSaveable { mutableStateOf(false) }

        val rtl = direction == LayoutDirection.Rtl
        // The backdrop is the colour every Scaffold paints. The page transition
        // keeps both pages opaque, so it is only visible on the very first
        // frame of the process, where it hides the platform window background
        // (which is the theme's, not the app's).
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.fillMaxSize()) {
                // A first import mirrors the whole SMS history in one transaction,
                // which leaves every list empty until it commits. The banner sits
                // above the graph, not inside one screen, so the wait is visible
                // wherever the user is; it only exists while that pass runs.
                val importProgress by MessageSync.importProgress.collectAsStateWithLifecycle()
                importProgress?.let { progress ->
                    ImportProgressCard(
                        progress = progress,
                        modifier = Modifier.statusBarsPadding(),
                    )
                }
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_CONVERSATIONS,
                    modifier = Modifier
                        .weight(1f)
                        // The banner already pads for the status bar, so the
                        // screens below must not pad for it again: without this
                        // their top bar leaves a dead gap under the banner.
                        .then(
                            if (importProgress != null) {
                                Modifier.consumeWindowInsets(WindowInsets.statusBars)
                            } else {
                                Modifier
                            },
                        ),
                    enterTransition = { pagePushEnter(forward = true, rtl = rtl) },
                    exitTransition = { pagePushExit(forward = true, rtl = rtl) },
                    popEnterTransition = { pagePushEnter(forward = false, rtl = rtl) },
                    popExitTransition = { pagePushExit(forward = false, rtl = rtl) },
                ) {
                    composable(ROUTE_CONVERSATIONS) {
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
                            initialSpamTab = spamTab,
                            initialSearch = searchTab,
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
                            onBack = onBackOrHome,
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
                            onBack = onBackOrHome,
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
                            onOpenConversation = { address ->
                                navController.navigate("threadByAddress/${Uri.encode(address)}")
                            },
                            onSent = { sent ->
                                val target = routeAfterSend(sent)
                                if (target != null) {
                                    // Open the conversation the message went to. The
                                    // composer is replaced, so it is the inbox that
                                    // sits beneath the thread, and back leaves the
                                    // thread instead of returning to an empty new
                                    // message page. Popping only down to the inbox
                                    // also keeps its paging list and scroll position.
                                    navController.navigate(target) {
                                        popUpTo(navController.graph.startDestinationId) {
                                            inclusive = false
                                        }
                                        launchSingleTop = true
                                    }
                                } else if (
                                    !navController.popBackStack(ROUTE_CONVERSATIONS, inclusive = false)
                                ) {
                                    // Several recipients each got their own SMS and
                                    // there is no single conversation to show, so go
                                    // back to the inbox that is already in the back
                                    // stack; the fallback only covers an empty stack.
                                    navController.navigate(ROUTE_CONVERSATIONS) {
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

                // Navigate to the requested destination now that the graph exists.
                // The request is disposable: clearing it stops a rotation from
                // replaying it. `popUpTo` leaves the inbox directly beneath the
                // requested screen, so the back arrow always leaves it.
                LaunchedEffect(request) {
                    val target = request ?: return@LaunchedEffect
                    if (target.openSpam || target.openSearch) {
                        spamTab = target.openSpam
                        searchTab = target.openSearch
                    }
                    if (target.route != ROUTE_CONVERSATIONS) {
                        navController.navigate(target.route) {
                            popUpTo(navController.graph.startDestinationId) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                    onRequestHandled()
                }
            }
        }
    }
}

/**
 * The route a request navigates to.
 *
 * A message notification sends the sender address together with the provider
 * thread id. The address wins: Room stores it for every message, so the thread
 * screen can always resolve it, while a thread id can still be 0 or not yet
 * linked when the first message of a conversation is being written.
 */
internal fun startRoute(
    initialAddress: String?,
    initialThreadId: Long,
    initialAddresses: List<String>,
    initialBody: String?,
    initialShortcut: String?,
    compose: Boolean = false,
): String {
    val addresses = (initialAddresses + listOfNotNull(initialAddress))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
    val draft = initialBody.orEmpty()
    return when {
        // A compose intent (call log, contacts, share sheet) writes a new
        // message even for a single recipient, so it opens the compose page
        // with that number already in it.
        compose && addresses.isNotEmpty() ->
            "newMessage?body=${Uri.encode(draft)}" +
                "&recipients=${Uri.encode(addresses.joinToString(","))}"
        addresses.size > 1 ->
            "newMessage?body=${Uri.encode(draft)}" +
                "&recipients=${Uri.encode(addresses.joinToString(","))}"
        addresses.size == 1 ->
            "threadByAddress/${Uri.encode(addresses.first())}" +
                if (draft.isNotBlank()) "?draft=${Uri.encode(draft)}" else ""
        initialThreadId > 0 -> "thread/$initialThreadId" +
            if (draft.isNotBlank()) "?draft=${Uri.encode(draft)}" else ""
        draft.isNotBlank() -> "newMessage?body=${Uri.encode(draft)}"
        initialShortcut == SHORTCUT_NEW_MESSAGE -> "newMessage"
        else -> "conversations"
    }
}

/**
 * The conversation to show after a successful send.
 *
 * A multi-recipient send writes one SMS per recipient, so there is no single
 * conversation to open and the composer goes back to the inbox instead.
 */
internal fun routeAfterSend(addresses: List<String>): String? {
    val address = addresses.singleOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return "threadByAddress/${Uri.encode(address)}"
}
