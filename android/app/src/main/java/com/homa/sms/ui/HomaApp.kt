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
import com.homa.sms.ui.rules.FilterRulesScreen
import com.homa.sms.ui.thread.ThreadScreen

@Composable
fun HomaApp(initialAddress: String?, initialThreadId: Long) {
    val navController = rememberNavController()
    val configuration = LocalConfiguration.current
    val isPersian = configuration.locales[0].language == "fa"

    CompositionLocalProvider(
        LocalLayoutDirection provides if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        val startDestination = when {
            initialThreadId > 0 -> "thread/$initialThreadId"
            !initialAddress.isNullOrBlank() -> "threadByAddress/${Uri.encode(initialAddress)}"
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
                route = "thread/{threadId}",
                arguments = listOf(navArgument("threadId") { type = NavType.LongType }),
            ) { entry ->
                ThreadScreen(
                    threadId = entry.arguments?.getLong("threadId"),
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = "threadByAddress/{address}",
                arguments = listOf(navArgument("address") { type = NavType.StringType }),
            ) { entry ->
                ThreadScreen(
                    address = Uri.decode(entry.arguments?.getString("address").orEmpty()),
                    onBack = { navController.popBackStack() },
                )
            }
            composable("rules") {
                FilterRulesScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
