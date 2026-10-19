package com.chatursa.app.ui.navigation

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chatursa.app.avatarUrl
import com.chatursa.app.data.model.Chat
import com.chatursa.app.ui.ChatAvatar
import com.chatursa.app.ui.avatarOrPeer
import com.chatursa.app.ui.auth.AuthScreen
import com.chatursa.app.ui.auth.AuthViewModel
import com.chatursa.app.ui.chat.ChatScreen
import com.chatursa.app.ui.chat.ChatViewModel
import com.chatursa.app.ui.chatlist.ChatListScreen
import com.chatursa.app.ui.chatlist.ChatListViewModel
import com.chatursa.app.ui.contacts.ContactsScreen
import com.chatursa.app.ui.profile.ProfileScreen
import com.chatursa.app.ui.theme.Purple500
import com.chatursa.app.ui.theme.ThemeViewModel
import java.net.URLDecoder

object Routes {
    const val AUTH = "auth"
    const val MAIN = "main"
    const val CHAT_ID_ARG = "chatId"
    const val CHAT = "chat/{$CHAT_ID_ARG}"

    fun chat(chatId: String): String = "chat/$chatId"
}

@Composable
fun AppNavGraph(
    themeViewModel: ThemeViewModel,
    sharedText: String? = null,
    pendingShareMediaUris: List<String> = emptyList(),
    deepLinkChatId: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    onShareConsumed: () -> Unit = {}
) {
    val rootNavController = rememberNavController()
    val authViewModel: AuthViewModel = viewModel()
    val chatListViewModel: ChatListViewModel = viewModel()
    val authState by authViewModel.uiState.collectAsState()
    val chatListState by chatListViewModel.uiState.collectAsState()
    val createdChatId by chatListViewModel.createdChatId.collectAsState()

    var shareTargetHandled by remember { mutableStateOf(false) }
    var pendingShareText by remember { mutableStateOf<String?>(null) }
    var pendingShareMedia by remember { mutableStateOf<List<String>>(emptyList()) }

    val startDest = if (authState.isLoggedIn) Routes.MAIN else Routes.AUTH

    LaunchedEffect(deepLinkChatId, authState.isLoggedIn, chatListState.chats) {
        val id = deepLinkChatId ?: return@LaunchedEffect
        if (!authState.isLoggedIn) return@LaunchedEffect
        val chat = chatListState.chats.find { it.id == id } ?: return@LaunchedEffect
        chatListViewModel.resetUnread(chat.id)
        rootNavController.navigate(Routes.chat(id))
        onDeepLinkConsumed()
    }

    LaunchedEffect(createdChatId, authState.isLoggedIn) {
        val id = createdChatId ?: return@LaunchedEffect
        val chat = chatListState.chats.find { it.id == id } ?: return@LaunchedEffect
        rootNavController.navigate(Routes.chat(id))
        chatListViewModel.resetCreatedChatId()
    }

    ShareTargetDialog(
        visible = authState.isLoggedIn && !shareTargetHandled &&
            (sharedText != null || pendingShareMediaUris.isNotEmpty()),
        chats = chatListState.chats,
        onPick = { chat ->
            shareTargetHandled = true
            pendingShareText = sharedText
            pendingShareMedia = pendingShareMediaUris
            rootNavController.navigate(Routes.chat(chat.id))
        },
        onDismiss = {
            shareTargetHandled = true
            onShareConsumed()
        }
    )

    NavHost(navController = rootNavController, startDestination = startDest) {
        composable(Routes.AUTH) {
            AuthScreen(
                viewModel = authViewModel,
                onLoginSuccess = {
                    rootNavController.navigate(Routes.MAIN) {
                        popUpTo(Routes.AUTH) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.MAIN) {
            LaunchedEffect(authState.user) {
                authState.user?.let { user ->
                    if (!chatListState.isConnected) chatListViewModel.connect(user)
                }
            }

            MainScreen(
                authViewModel = authViewModel,
                chatListViewModel = chatListViewModel,
                themeViewModel = themeViewModel,
                onChatClick = { chat ->
                    chatListViewModel.resetUnread(chat.id)
                    rootNavController.navigate(Routes.chat(chat.id))
                },
                onLogout = {
                    chatListViewModel.disconnect()
                    authViewModel.logout()
                    rootNavController.navigate(Routes.AUTH) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Routes.CHAT,
            arguments = listOf(navArgument(Routes.CHAT_ID_ARG) { type = NavType.StringType })
        ) { backStackEntry ->
            val rawChatId = backStackEntry.arguments?.getString(Routes.CHAT_ID_ARG).orEmpty()
            val chatId = remember(rawChatId) {
                try { URLDecoder.decode(rawChatId, "UTF-8") } catch (_: Exception) { rawChatId }
            }

            val authStateLocal by authViewModel.uiState.collectAsState()
            val chatListStateLocal by chatListViewModel.uiState.collectAsState()
            val chatViewModel: ChatViewModel = viewModel()

            val chat = chatListStateLocal.chats.firstOrNull { it.id == chatId }

            LaunchedEffect(chatId, chat?.let { "${it.id}:${it.name}:${it.avatar}" }) {
                val resolved = chat ?: return@LaunchedEffect
                authStateLocal.user?.let { user ->
                    chatViewModel.connectToChat(resolved, user)
                }
            }

            DisposableEffect(Unit) {
                onDispose { chatViewModel.disconnect() }
            }

            if (chat == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                ChatScreen(
                    viewModel = chatViewModel,
                    onBack = { rootNavController.popBackStack() },
                    pendingShareText = pendingShareText,
                    pendingShareMediaUris = pendingShareMedia
                )
            }

            LaunchedEffect(pendingShareText, pendingShareMedia) {
                if (pendingShareText != null || pendingShareMedia.isNotEmpty()) {
                    pendingShareText = null
                    pendingShareMedia = emptyList()
                    onShareConsumed()
                }
            }
        }
    }
}

@Composable
private fun ShareTargetDialog(
    visible: Boolean,
    chats: List<Chat>,
    onPick: (Chat) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val items = chats.filter { it.type == "direct" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Отправить в чат", fontWeight = FontWeight.SemiBold) },
        text = {
            if (items.isEmpty()) {
                Text("Нет доступных чатов")
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(items, key = { it.id }) { chat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(chat) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChatAvatar(avatarUrl = chat.avatarOrPeer(), name = chat.name, size = 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(text = chat.name.ifBlank { "Чат" }, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
fun MainScreen(
    authViewModel: AuthViewModel,
    chatListViewModel: ChatListViewModel,
    themeViewModel: ThemeViewModel,
    onChatClick: (Chat) -> Unit,
    onLogout: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                BottomNavItems.forEachIndexed { index, item ->
                    NavigationBarItem(
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) },
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Purple500,
                            selectedTextColor = Purple500,
                            indicatorColor = Purple500.copy(alpha = 0.15f)
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (selectedTab) {
                0 -> ChatListScreen(
                    viewModel = chatListViewModel,
                    onChatClick = onChatClick,
                    onLogout = onLogout
                )
                1 -> ContactsScreen(
                    viewModel = chatListViewModel,
                    onUserClick = { user -> chatListViewModel.createChat(user.id) }
                )
                2 -> ProfileScreen(
                    user = authViewModel.uiState.value.user,
                    themeViewModel = themeViewModel,
                    onLogout = onLogout,
                    onUserUpdated = { updatedUser -> authViewModel.saveUser(updatedUser) }
                )
            }
        }
    }
}

private val BottomNavItems = listOf(
    BottomNavItem("Чаты", Icons.Default.Chat, "chats"),
    BottomNavItem("Контакты", Icons.Default.Person, "contacts"),
    BottomNavItem("Настройки", Icons.Default.Settings, "settings")
)

data class BottomNavItem(
    val label: String,
    val icon: ImageVector,
    val route: String
)