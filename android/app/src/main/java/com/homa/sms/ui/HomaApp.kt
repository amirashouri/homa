package com.homa.sms.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.homa.sms.ui.conversations.ArchivedScreen
import com.homa.sms.ui.conversations.ConversationsScreen
import com.homa.sms.ui.newmessage.NewMessageScreen
import com.homa.sms.ui.rules.FilterRulesScreen
import com.homa.sms.ui.thread.ThreadScreen

@Composable
fun HomaApp(
    initialAddress: String?,
    initialThreadId: Long,
    initialAddresses: List<String> = emptyList(),
    initialBody: String? = null,
) {
    val navController = rememberNavController()
    val configuration = LocalConfiguration.current
    val isPersian = configuration.locales[0].language == "fa"

    CompositionLocalProvider(
        LocalLayoutDirection provides if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        val addresses = (initialAddresses + listOfNotNull(initialAddress))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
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
            else -> "conversations"
        }

        NavHost(navController = navController, startDestination = startDestination) {
            composable("conversations") {
                ConversationsScreen(
                    onOpenThread = { id -> navController.navigate("thread/$id") },
                    onOpenThreadByAddress = { address ->
                        navController.navigate("threadByAddress/${Uri.encode(address)}")
                    },
                    onOpenRules = { navController.navigate("rules") },
                    onOpenArchive = { navController.navigate("archived") },
                    onNewMessage = { navController.navigate("newMessage") },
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
                        navController.navigate("conversations") {
                            popUpTo(navController.graph.startDestinationId) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable("rules") {
                FilterRulesScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
