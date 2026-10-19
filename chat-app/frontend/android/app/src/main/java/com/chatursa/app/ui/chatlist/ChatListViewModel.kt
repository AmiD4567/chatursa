package com.chatursa.app.ui.chatlist

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chatursa.app.AppGraph
import com.chatursa.app.data.model.Chat
import com.chatursa.app.data.model.User
import com.chatursa.app.data.network.ChatActionsRepository
import com.chatursa.app.data.network.SocketEvent
import com.chatursa.app.data.repository.ChatRepository
import com.chatursa.app.data.repository.ConnectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ChatListUiState(
    val chats: List<Chat> = emptyList(),
    val users: List<User> = emptyList(),
    val currentUser: User? = null,
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val typingUsers: Map<String, List<String>> = emptyMap(),
    val pendingDeleteChat: Chat? = null
)

class ChatListViewModel(application: Application) : AndroidViewModel(application) {

    private val repo: ChatRepository = AppGraph.chats
    private val chatActions = ChatActionsRepository()

    private val _uiState = MutableStateFlow(ChatListUiState())
    val uiState: StateFlow<ChatListUiState> = _uiState.asStateFlow()

    private val _createdChatId = MutableStateFlow<String?>(null)

    val createdChatId: StateFlow<String?> = _createdChatId.asStateFlow()

    var pendingDeleteChat: Chat?
        get() = _uiState.value.pendingDeleteChat
        set(value) { _uiState.value = _uiState.value.copy(pendingDeleteChat = value) }

    init {
        viewModelScope.launch {
            repo.chats.collect { chats -> _uiState.value = _uiState.value.copy(chats = chats) }
        }
        viewModelScope.launch {
            repo.users.collect { users -> _uiState.value = _uiState.value.copy(users = users) }
        }
        viewModelScope.launch {
            repo.currentUser.collect { u -> _uiState.value = _uiState.value.copy(currentUser = u) }
        }
        viewModelScope.launch {
            repo.typingUsers.collect { t -> _uiState.value = _uiState.value.copy(typingUsers = t) }
        }
        viewModelScope.launch {
            repo.connection.collect { state ->
                _uiState.value = _uiState.value.copy(
                    isConnected = state == ConnectionState.Connected,
                    isConnecting = state == ConnectionState.Connecting
                )
            }
        }
        viewModelScope.launch {
            repo.lastError.collect { e -> _uiState.value = _uiState.value.copy(error = e) }
        }
        viewModelScope.launch {
            repo.events.collect { event ->
                if (event is SocketEvent.ChatCreated) {
                    _createdChatId.value = event.chat.id
                }
            }
        }
    }

    fun connect(user: User) = repo.connect(user)

    fun disconnect() = repo.disconnect()

    fun refresh() = repo.refresh()

    fun clearError() = repo.clearError()

    fun joinChat(chatId: String) = repo.connected.joinChat(chatId)

    fun refreshUsers() = repo.connected.getUsers()

    fun refreshChats() = repo.connected.getChats()

    fun searchChats(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun getFilteredChats(): List<Chat> {
        val query = _uiState.value.searchQuery.lowercase().trim()
        if (query.isEmpty()) return _uiState.value.chats

        return _uiState.value.chats.filter { chat ->
            chat.name.lowercase().contains(query) ||
                chat.lastMessage?.text?.lowercase()?.contains(query) == true
        }
    }

    fun deleteChat(chatId: String) {
        val userId = _uiState.value.currentUser?.id ?: return
        repo.removeChat(chatId)
        viewModelScope.launch { chatActions.delete(chatId, userId) }
    }

    fun togglePin(chat: Chat) {
        val userId = _uiState.value.currentUser?.id ?: return
        val newValue = !chat.pinned
        repo.setPinned(chat.id, newValue)
        viewModelScope.launch { chatActions.setPinned(chat.id, userId, newValue) }
    }

    fun toggleMute(chat: Chat) {
        val userId = _uiState.value.currentUser?.id ?: return
        val newValue = !chat.muted
        repo.setMuted(chat.id, newValue)
        viewModelScope.launch { chatActions.setMuted(chat.id, userId, newValue) }
    }

    fun markUnread(chat: Chat) {
        val userId = _uiState.value.currentUser?.id ?: return
        repo.setUnreadCount(chat.id, 1)
        viewModelScope.launch { chatActions.setUnread(chat.id, userId, true) }
    }

    fun clearChat(chat: Chat) {
        val userId = _uiState.value.currentUser?.id ?: return
        repo.clearLastMessage(chat.id)
        viewModelScope.launch { chatActions.clear(chat.id, userId) }
    }

    fun leaveChat(chat: Chat) {
        val userId = _uiState.value.currentUser?.id ?: return
        repo.removeChat(chat.id)
        viewModelScope.launch { chatActions.leave(chat.id, userId) }
    }

    fun hideChat(chat: Chat) {
        val userId = _uiState.value.currentUser?.id ?: return
        repo.removeChat(chat.id)
        viewModelScope.launch { chatActions.hide(chat.id, userId) }
    }

    fun resetUnread(chatId: String) = repo.resetUnread(chatId)

    fun cancelDeleteChat() {
        _uiState.value = _uiState.value.copy(pendingDeleteChat = null)
    }

    fun createChat(userId: String) {
        val currentUser = _uiState.value.currentUser ?: return
        val targetUser = _uiState.value.users.find { it.id == userId } ?: return
        val existing = findExistingDirect(currentUser.id, targetUser)
        if (existing != null) {
            _createdChatId.value = existing
            return
        }
        repo.connected.createChat(listOf(targetUser.username), "direct")
    }

    fun createGroup(name: String, participantIds: List<String>) {
        val participants = participantIds
            .mapNotNull { id -> _uiState.value.users.find { it.id == id }?.username }
            .distinct()
        if (participants.isEmpty()) return
        repo.connected.createChat(participants, "group", name.trim().ifBlank { "Новая группа" })
    }

    fun resetCreatedChatId() {
        _createdChatId.value = null
    }

    private fun findExistingDirect(myId: String, target: User): String? =
        _uiState.value.chats.firstOrNull { chat ->
            if (chat.type != "direct") return@firstOrNull false
            if (chat.participantsDetails.isNotEmpty()) {
                val ids = chat.participantsDetails.map { it.id }
                ids.contains(myId) && ids.contains(target.id)
            } else {
                chat.participants.contains(target.username) &&
                    chat.participants.contains(_uiState.value.currentUser?.username.orEmpty())
            }
        }?.id

    override fun onCleared() {
        super.onCleared()
        repo.clearError()
    }
}