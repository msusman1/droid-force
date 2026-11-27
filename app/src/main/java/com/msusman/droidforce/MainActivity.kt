package com.msusman.droidforce

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.msusman.droidforce.ui.chat.ChatScreen
import com.msusman.droidforce.ui.conversations.ConversationsScreen
import com.msusman.droidforce.ui.theme.DroidForceTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { DroidForceTheme { Surface(Modifier.fillMaxSize()) { DroidForceNavigation() } } }
    }
}

@Composable
private fun DroidForceNavigation() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "conversations") {
        composable("conversations") { ConversationsScreen(onOpen = { navController.navigate("chat/$it") }) }
        composable("chat/{conversationId}", arguments = listOf(navArgument("conversationId") { type = NavType.StringType })) { entry ->
            val id = entry.arguments?.getString("conversationId").orEmpty()
            ChatScreen(conversationId = id, onBack = { navController.popBackStack() }, onDeleted = { navController.popBackStack("conversations", false) })
        }
    }
}
