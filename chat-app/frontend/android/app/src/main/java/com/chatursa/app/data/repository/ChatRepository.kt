package com.chatursa.app.data.repository

import android.app.Application
import com.chatursa.app.data.model.Chat
import com.chatursa.app.data.model.Message
import com.chatursa.app.data.model.User
import com.chatursa.app.data.network.SocketEvent
import com.chatursa.app.data.network.SocketManager
import com.chatursa.app.data.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ConnectionState { Disconnected, Connecting, Connected }

/**
 * Application-scoped владелец единственного SocketManager'а и всего состояния,
 * общего для списка чатов и открытого чата. Раньше каждый ViewModel создавал свой
 * SocketManager, из-за чего на N открытых чатах висело N сокетов.
 */
class ChatRepository(private val app: Application) {

    private val socket = SocketManager()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _chats = MutableStateFlow<List<Chat>>(emptyList())
    val chats: StateFlow<List<Chat>> = _chats.asStateFlow()

    private val _users = MutableStateFlow<List<User>>(emptyList())
    val users: StateFlow<List<User>> = _users.asStateFlow()

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _connection = MutableStateFlow(ConnectionState.Disconnected)
    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _typingUsers = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val typingUsers: StateFlow<Map<String, List<String>>> = _typingUsers.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    val events = socket.events

    private var collectJob: Job? = null
    private var timeoutJob: Job? = null
    private var suppressNextSound = false

    val connected: SocketManager get() = socket

    fun chatById(chatId: String): Chat? = _chats.value.firstOrNull { it.id == chatId }

    fun connect(user: User) {
        if (_currentUser.value?.id == user.id &&
            _connection.value != ConnectionState.Disconnected
        ) return

        _currentUser.value = user
        _connection.value = ConnectionState.Connecting
        _lastError.value = null

        socket.connect(user)
        startCollecting()
        armConnectionTimeout(user)
    }

    private fun armConnectionTimeout(user: User) {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(20_000)
            if (_connection.value != ConnectionState.Connected) {
                _connection.value = ConnectionState.Disconnected
                _lastError.value = "Таймаут подключения к ${com.chatursa.app.AppConfig.SERVER_URL}\n" +
                    "Проверьте:\n" +
                    "• Сервер запущен на этом IP\n" +
                    "• Телефон в той же WiFi сети\n" +
                    "• Нет блокировки антивирусом/файрволом"
            }
        }
    }

    private fun startCollecting() {
        collectJob?.cancel()
        collectJob = scope.launch {
            socket.events.collect { event ->
                when (event) {
                    is SocketEvent.Connected -> {
                        timeoutJob?.cancel()
                        _currentUser.value = event.user
                        _chats.value = event.chats.distinctBy { it.id }.sortedForList()
                        _connection.value = ConnectionState.Connected
                        socket.getUsers()
                    }

                    is SocketEvent.ChatsList ->
                        _chats.value = event.chats.distinctBy { it.id }.sortedForList()

                    is SocketEvent.NewMessage -> {
                        if (event.message.senderId != _currentUser.value?.id) {
                            NotificationHelper.playNotificationSound(app)
                        }
                        upsertChatFromMessage(event.message, event.chat)
                    }

                    is SocketEvent.ChatCreated ->
                        _chats.value = (listOf(event.chat) + _chats.value)
                            .distinctBy { it.id }.sortedForList()

                    is SocketEvent.ChatUpdated -> upsertChat(event.chat)

                    is SocketEvent.ParticipantAdded -> event.chat?.let { upsertChat(it) }
                    is SocketEvent.ParticipantLeft -> event.chat?.let { upsertChat(it) }
                    is SocketEvent.ParticipantRoleChanged -> event.chat?.let { upsertChat(it) }
                    is SocketEvent.OwnershipTransferred -> event.chat?.let { upsertChat(it) }
                    is SocketEvent.GroupSettingsUpdated -> event.chat?.let { upsertChat(it) }

                    is SocketEvent.RemovedFromChat ->
                        _chats.value = _chats.value.filter { it.id != event.chatId }

                    is SocketEvent.UserStatusChanged -> {
                        val updated = _chats.value.map { chat ->
                            if (chat.participants.contains(event.userId) || chat.createdBy == event.userId) {
                                chat.copy(
                                    isOnline = event.status == "online",
                                    lastSeen = if (event.status == "online") null
                                    else (event.lastSeen ?: chat.lastSeen)
                                )
                            } else chat
                        }
                        _chats.value = updated.sortedForList()
                    }

                    is SocketEvent.UserTyping ->
                        if (event.isTyping) addTyping(event.chatId, event.userName)
                        else removeTyping(event.chatId, event.userName)

                    is SocketEvent.UsersList ->
                        _users.value = event.users.distinctBy { it.id }

                    is SocketEvent.UserProfileUpdated ->
                        _users.value = _users.value.map { u ->
                            if (u.id == event.userId) u.copy(
                                username = event.username.ifBlank { u.username },
                                statusText = event.statusText.nullIfBlank(),
                                fullName = event.fullName.nullIfBlank(),
                                mobilePhone = event.mobilePhone.nullIfBlank(),
                                workPhone = event.workPhone.nullIfBlank()
                            ) else u
                        }

                    is SocketEvent.UserAvatarUpdated -> {
                        val changedName = _users.value.find { it.id == event.userId }?.username
                        _users.value = _users.value.map {
                            if (it.id == event.userId) it.copy(avatar = event.avatar) else it
                        }
                        _chats.value = _chats.value.map { c ->
                            if (c.type == "direct" && changedName != null &&
                                c.participants.any { it.equals(changedName, ignoreCase = true) }
                            ) c.copy(avatar = event.avatar) else c
                        }
                    }

                    is SocketEvent.ChatAvatarUpdated ->
                        _chats.value = _chats.value.map { c ->
                            if (c.id == event.chatId) event.chat ?: c.copy(avatar = event.avatar) else c
                        }

                    is SocketEvent.MessageDeleted -> {
                        _chats.value = _chats.value.map { chat ->
                            if (chat.id == event.chatId && chat.lastMessage?.id == event.messageId) {
                                chat.copy(lastMessage = null)
                            } else chat
                        }
                    }

                    is SocketEvent.MessageEdited -> {
                        _chats.value = _chats.value.map { chat ->
                            if (chat.id == event.chatId && chat.lastMessage?.id == event.messageId) {
                                chat.copy(lastMessage = chat.lastMessage?.copy(
                                    text = event.text, edited = true
                                ))
                            } else chat
                        }
                    }

                    is SocketEvent.Disconnected ->
                        _connection.value = ConnectionState.Disconnected

                    is SocketEvent.Error -> {
                        _connection.value = ConnectionState.Disconnected
                        _lastError.value = event.message
                    }

                    is SocketEvent.UploadError -> _lastError.value = event.message

                    else -> Unit
                }
            }
        }
    }

    fun disconnect() {
        collectJob?.cancel()
        timeoutJob?.cancel()
        socket.disconnect()
        _chats.value = emptyList()
        _users.value = emptyList()
        _typingUsers.value = emptyMap()
        _connection.value = ConnectionState.Disconnected
        _lastError.value = null
    }

    fun clearError() {
        _lastError.value = null
    }

    fun refresh() {
        val user = _currentUser.value ?: return
        disconnect()
        connect(user)
    }

    fun resetUnread(chatId: String) {
        if (_chats.value.none { it.id == chatId && it.unreadCount > 0 }) return
        _chats.value = _chats.value.map {
            if (it.id == chatId) it.copy(unreadCount = 0) else it
        }
    }

    fun replaceChat(chat: Chat) = upsertChat(chat)

    fun removeChat(chatId: String) {
        _chats.value = _chats.value.filter { it.id != chatId }
    }

    fun setPinned(chatId: String, pinned: Boolean) {
        _chats.value = _chats.value.map {
            if (it.id == chatId) it.copy(pinned = pinned) else it
        }.sortedForList()
    }

    fun setMuted(chatId: String, muted: Boolean) {
        _chats.value = _chats.value.map {
            if (it.id == chatId) it.copy(muted = muted) else it
        }
    }

    fun setUnreadCount(chatId: String, count: Int) {
        _chats.value = _chats.value.map {
            if (it.id == chatId) it.copy(unreadCount = maxOf(1, count)) else it
        }
    }

    fun clearLastMessage(chatId: String) {
        _chats.value = _chats.value.map {
            if (it.id == chatId) it.copy(lastMessage = null, unreadCount = 0) else it
        }
    }

    private fun upsertChat(chat: Chat) {
        val exists = _chats.value.any { it.id == chat.id }
        _chats.value = if (!exists) {
            (listOf(chat) + _chats.value).distinctBy { it.id }.sortedForList()
        } else {
            _chats.value.map { existing ->
                if (existing.id == chat.id) {
                    existing.copy(
                        name = chat.name.ifBlank { existing.name },
                        avatar = chat.avatar ?: existing.avatar,
                        description = chat.description ?: existing.description,
                        announcement = chat.announcement ?: existing.announcement,
                        restricted = chat.restricted,
                        e2ee = chat.e2ee,
                        createdBy = chat.createdBy?.ifBlank { existing.createdBy.orEmpty() } ?: existing.createdBy,
                        participants = chat.participants.ifEmpty { existing.participants },
                        participantsDetails = chat.participantsDetails.ifEmpty { existing.participantsDetails },
                        lastMessage = chat.lastMessage ?: existing.lastMessage,
                        lastActivity = chat.lastMessage?.timestamp ?: existing.lastActivity,
                        unreadCount = maxOf(existing.unreadCount, chat.unreadCount)
                    )
                } else existing
            }.sortedForList()
        }
    }

    private fun upsertChatFromMessage(message: Message, incomingChat: Chat?) {
        val myId = _currentUser.value?.id
        val exists = _chats.value.any { it.id == message.chatId }

        if (!exists && incomingChat != null) {
            _chats.value = (listOf(incomingChat.copy(
                lastMessage = message,
                lastActivity = message.timestamp
            )) + _chats.value).distinctBy { it.id }.sortedForList()
            return
        }

        _chats.value = _chats.value.map { chat ->
            if (chat.id == message.chatId) {
                chat.copy(
                    lastMessage = message,
                    lastActivity = message.timestamp,
                    unreadCount = if (message.senderId != myId) chat.unreadCount + 1 else chat.unreadCount
                )
            } else chat
        }.sortedForList()
    }

    private fun addTyping(chatId: String, userName: String) {
        if (userName.isBlank()) return
        val current = _typingUsers.value.toMutableMap()
        val list = current.getOrDefault(chatId, emptyList()).toMutableList()
        if (!list.contains(userName)) {
            list.add(userName)
            current[chatId] = list
            _typingUsers.value = current
        }
        scope.launch {
            delay(4000)
            removeTyping(chatId, userName)
        }
    }

    private fun removeTyping(chatId: String, userName: String) {
        val updated = _typingUsers.value.toMutableMap()
        val left = updated[chatId]?.filter { it != userName }.orEmpty()
        if (left.isEmpty()) updated.remove(chatId) else updated[chatId] = left
        _typingUsers.value = updated
    }

    private fun List<Chat>.sortedForList(): List<Chat> = sortedWith(
        compareByDescending<Chat> { it.pinned }
            .thenByDescending { it.lastMessage?.timestamp ?: it.lastActivity ?: "" }
    )
}

private fun String.nullIfBlank(): String? = takeIf { it.isNotBlank() }