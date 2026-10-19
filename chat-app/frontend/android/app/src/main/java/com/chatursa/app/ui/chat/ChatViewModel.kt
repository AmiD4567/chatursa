package com.chatursa.app.ui.chat

import android.app.Application
import android.content.Context
import android.util.Log
import android.content.SharedPreferences
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.chatursa.app.AppGraph
import com.chatursa.app.data.Prefs
import com.chatursa.app.data.model.Chat
import com.chatursa.app.data.model.FileData
import com.chatursa.app.data.model.LinkPreview
import com.chatursa.app.data.model.Message
import com.chatursa.app.data.model.MessagePoll
import com.chatursa.app.data.model.PollOption
import com.chatursa.app.data.model.ReplyTo
import com.chatursa.app.data.model.User
import com.chatursa.app.data.network.AudioRecorder
import com.chatursa.app.data.network.AudioUploader
import com.chatursa.app.data.network.FileUploader
import com.chatursa.app.data.network.RetrofitClient
import com.chatursa.app.data.network.SocketEvent
import com.chatursa.app.data.network.SocketManager
import com.chatursa.app.data.repository.ChatRepository
import com.chatursa.app.data.repository.ConnectionState
import com.chatursa.app.data.sticker.StickerManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

data class ChatUiState(
    val chat: Chat? = null,
    val messages: List<Message> = emptyList(),
    val currentUser: User? = null,
    val isLoading: Boolean = true,
    val isConnected: Boolean = false,
    val error: String? = null,
    val typingText: String = "",
    val replyToMessage: Message? = null,
    val editingMessage: Message? = null,
    val showDeleteConfirm: Message? = null,
    val showForwardDialog: Boolean = false,
    val forwardMessage: Message? = null,
    val users: List<User> = emptyList(),
    val showContextMenu: Boolean = false,
    val contextMenuMessage: Message? = null,
    val isRecording: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val pinnedMessage: Message? = null,
    val pinnedMessages: List<Message> = emptyList(),
    val scrollToMessageId: String? = null,
    val scrollToToken: Long = 0L,
    val selfDestructSeconds: Int = 0,
    val showSelfDestructPicker: Boolean = false,
    val threadOriginal: Message? = null,
    val threadReplies: List<Message> = emptyList(),
    val threadLoading: Boolean = false,
    val threadError: String? = null,
    val showPollCreator: Boolean = false,
    val readByMessage: Message? = null,
    val readByUsers: List<com.chatursa.app.data.model.ReadByEntry> = emptyList(),
    val readByLoading: Boolean = false,
    val imageViewerUrls: List<String> = emptyList(),
    val imageViewerIndex: Int = 0,
    val linkPreviews: Map<String, LinkPreview> = emptyMap(),
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val showUserInfo: Boolean = false,
    val showGroupInfo: Boolean = false,
    val showStickerPicker: Boolean = false,
    val showEmojiPicker: Boolean = false,
    val hasMore: Boolean = false,
    val isLoadingOlder: Boolean = false
)

class ChatViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val repo: ChatRepository = AppGraph.chats
    private val socketManager: SocketManager get() = repo.connected
    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var collectJob: Job? = null
    private var typingJob: Job? = null
    private var wasTyping = false
    private var pendingChatId: String? = null
    private val audioRecorder = AudioRecorder()
    private val audioUploader = AudioUploader()
    private var recordingTimerJob: Job? = null
    private val previewCache = mutableMapOf<String, LinkPreview>()
    private val fileUploader = FileUploader()

    companion object {
        private val TWO_HOURS_MS = 2 * 60 * 60 * 1000L

        // Домен обязателен сразу после схемы (отсекает вставленные стектрейсы вида
        // https://act=... / https://ChatScreen.kt:715); порт и путь — опциональны.
        private val URL_REGEX = Regex(
            "https?://[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,24}(:\\d{1,5})?(/[^\\s]*)?"
        )
        // Ссылка обязана заканчиваться на известный TLD — отсекает
        // java.lang.SecurityException, 16.invoke, ...DispatchedTaskKt.resume и пр.
        private val KNOWN_TLD_RE = Regex(
            "\\.(com|ru|su|org|net|io|dev|app|info|me|tv|co|ua|kz|by|de|uk|us|eu|fr|it|es|pl|cz" +
            "|edu|gov|xyz|top|online|site|shop|store|tech|cloud|blog|news|wiki|video|media" +
            "|life|club|pro|link|page|рф)([:/?#]|$)",
            RegexOption.IGNORE_CASE
        )
        // Исходники из стектрейсов не считаем ссылками (ChatScreen.kt, Parcel.java, …)
        private val SOURCE_FILE_RE = Regex("\\.(kt|java|py|ts|tsx|jsx|cpp|h|hpp|cs|log)([:/]|$)", RegexOption.IGNORE_CASE)

        fun getUrlsFromText(text: String): List<String> {
            return URL_REGEX.findAll(text).map { it.value }
                .filter { url -> KNOWN_TLD_RE.containsMatchIn(url) }
                .filter { url -> !SOURCE_FILE_RE.containsMatchIn(url) }
                .toList()
        }
    }

    fun connectToChat(chat: Chat, user: User) {
        if (collectJob != null) {
            collectJob?.cancel()
        }

        savedStateHandle["chatId"] = chat.id
        pendingChatId = chat.id
        _uiState.value = ChatUiState(
            chat = chat,
            currentUser = user,
            isLoading = true,
            isConnected = repo.connection.value == ConnectionState.Connected
        )

        // Сокет общий для приложения: connect() — no-op, если уже подключены.
        repo.connect(user)
        socketManager.getUsers()
        startCollecting()

        if (repo.connection.value == ConnectionState.Connected) {
            socketManager.joinChat(chat.id)
            pendingChatId = null
        }
    }

    private fun startCollecting() {
        collectJob = viewModelScope.launch {
            socketManager.events.collect { event ->
                val chatId = _uiState.value.chat?.id

                when (event) {
                    is SocketEvent.Connected -> {
                        _uiState.value = _uiState.value.copy(isConnected = true)
                        // Now that we're connected, join the chat room
                        pendingChatId?.let { id ->
                            socketManager.joinChat(id)
                            pendingChatId = null
                        }
                    }
                    is SocketEvent.ChatHistory -> {
                        if (event.chatId == chatId) {
                            _uiState.value = _uiState.value.copy(
                                messages = event.messages.distinctBy { it.id },
                                chat = event.chat ?: _uiState.value.chat,
                                isLoading = false,
                                hasMore = event.hasMore
                            )
                            markMessagesAsRead(event.messages)
                            socketManager.getPinnedMessages(event.chatId)
                        }
                    }
                    is SocketEvent.OlderMessages -> {
                        if (event.chatId == chatId) {
                            val existing = _uiState.value.messages
                            val older = event.messages.filter { m -> existing.none { it.id == m.id } }
                            _uiState.value = _uiState.value.copy(
                                messages = older + existing,
                                hasMore = event.hasMore,
                                isLoadingOlder = false
                            )
                        }
                    }
                    is SocketEvent.NewMessage -> {
                        if (event.message.chatId == chatId) {
                            val msgs = if (_uiState.value.messages.any { it.id == event.message.id }) {
                                _uiState.value.messages
                            } else {
                                _uiState.value.messages + event.message
                            }
                            _uiState.value = _uiState.value.copy(messages = msgs)
                            markMessagesAsRead(listOf(event.message))
                        }
                    }
                    is SocketEvent.MessageAck -> {
                        _uiState.value = _uiState.value.copy(
                            messages = _uiState.value.messages.map { m ->
                                if (m.localId == event.localId) {
                                    m.copy(
                                        id = event.messageId ?: m.id,
                                        status = if (event.ok) "sent" else "failed"
                                    )
                                } else m
                            }
                        )
                    }
                    is SocketEvent.UserTyping -> {
                        if (event.chatId == chatId && event.userId != _uiState.value.currentUser?.id) {
                            if (!event.isTyping) {
                                _uiState.value = _uiState.value.copy(typingText = "")
                            } else {
                                _uiState.value = _uiState.value.copy(
                                    typingText = "${event.userName} печатает..."
                                )
                                viewModelScope.launch {
                                    delay(4000)
                                    _uiState.value = _uiState.value.copy(typingText = "")
                                }
                            }
                        }
                    }
                    is SocketEvent.PollVote ->
                        applyPollUpdate(event.payload)

                    is SocketEvent.UserMentioned -> {
                        _uiState.value = _uiState.value.copy(
                            error = "${event.senderName} упомянул(а) вас: ${event.text.take(60)}"
                        )
                    }

                    is SocketEvent.MessageDeleted -> {
                        if (event.chatId == chatId) {
                            _uiState.value = _uiState.value.copy(
                                messages = _uiState.value.messages.filter { it.id != event.messageId }
                            )
                        }
                    }

                    is SocketEvent.MessageHidden -> {
                        if (event.chatId == chatId) {
                            _uiState.value = _uiState.value.copy(
                                messages = _uiState.value.messages.filter { it.id != event.messageId }
                            )
                        }
                    }

                    is SocketEvent.GroupEvent -> {
                        if (event.chatId == chatId && event.text.isNotBlank()) {
                            val system = Message(
                                id = event.messageId ?: "ge_${System.nanoTime()}",
                                chatId = event.chatId,
                                senderId = "system",
                                senderName = "",
                                text = event.text,
                                timestamp = event.timestamp ?: nowTimestamp(),
                                isSystem = true
                            )
                            if (_uiState.value.messages.none { it.id == system.id }) {
                                _uiState.value = _uiState.value.copy(
                                    messages = _uiState.value.messages + system
                                )
                            }
                        }
                    }

                    is SocketEvent.PinFailed -> {
                        _uiState.value = _uiState.value.copy(error = event.message)
                    }

                    is SocketEvent.UploadError -> {
                        _uiState.value = _uiState.value.copy(error = event.message)
                    }

                    is SocketEvent.RemovedFromChat -> {
                        if (event.chatId == chatId) {
                            _uiState.value = _uiState.value.copy(
                                error = "Вас удалили из этого чата",
                                chat = _uiState.value.chat?.copy(type = "left")
                            )
                        }
                    }

                    is SocketEvent.GroupSettingsUpdated,
                    is SocketEvent.ParticipantRoleChanged,
                    is SocketEvent.OwnershipTransferred,
                    is SocketEvent.ParticipantAdded,
                    is SocketEvent.ParticipantLeft -> {
                        val updated = when (event) {
                            is SocketEvent.GroupSettingsUpdated -> event.chat
                            is SocketEvent.ParticipantRoleChanged -> event.chat
                            is SocketEvent.OwnershipTransferred -> event.chat
                            is SocketEvent.ParticipantAdded -> event.chat
                            is SocketEvent.ParticipantLeft -> event.chat
                            else -> null
                        }
                        if (updated != null && updated.id == chatId) {
                            _uiState.value = _uiState.value.copy(
                                chat = _uiState.value.chat?.let { current ->
                                    current.copy(
                                        name = updated.name.ifBlank { current.name },
                                        avatar = updated.avatar ?: current.avatar,
                                        description = updated.description ?: current.description,
                                        announcement = updated.announcement ?: current.announcement,
                                        restricted = updated.restricted,
                                        participantsDetails = updated.participantsDetails
                                            .ifEmpty { current.participantsDetails },
                                        participants = updated.participants.ifEmpty { current.participants }
                                    )
                                }
                            )
                        }
                    }

                    is SocketEvent.BotTyping -> {
                        if (event.chatId == chatId) {
                            _uiState.value = _uiState.value.copy(
                                typingText = if (event.isTyping) "Помощник печатает..." else ""
                            )
                        }
                    }
                    is SocketEvent.MessageEdited -> {
                        if (event.chatId == chatId) {
                            _uiState.value = _uiState.value.copy(
                                messages = _uiState.value.messages.map {
                                    if (it.id == event.messageId) it.copy(text = event.text, edited = true)
                                    else it
                                }
                            )
                        }
                    }
                    is SocketEvent.ReactionAdded -> {
                        if (_uiState.value.messages.any { it.id == event.messageId }) {
                            updateReaction(event.messageId, event.userId, event.emoji, event.userName, add = true)
                        }
                    }
                    is SocketEvent.ReactionRemoved -> {
                        if (_uiState.value.messages.any { it.id == event.messageId }) {
                            updateReaction(event.messageId, event.userId, event.emoji, "", add = false)
                        }
                    }
                    is SocketEvent.MessagesRead -> {
                        if (event.chatId == chatId) {
                            val myId = _uiState.value.currentUser?.id
                            _uiState.value = _uiState.value.copy(
                                messages = _uiState.value.messages.map { msg ->
                                    if (msg.senderId == myId && msg.readAt == null) {
                                        msg.copy(readAt = event.readAt ?: "read")
                                    } else msg
                                }
                            )
                        }
                    }
                    is SocketEvent.MessagePinned -> {
                        if (event.chatId == chatId) {
                            if (event.message != null) {
                                _uiState.value = _uiState.value.copy(
                                    pinnedMessages = _uiState.value.pinnedMessages
                                        .filter { it.id != event.messageId } + listOfNotNull(event.message)
                                )
                            }
                            _uiState.value = _uiState.value.copy(
                                pinnedMessage = event.message ?: _uiState.value.pinnedMessage,
                                messages = _uiState.value.messages.map {
                                    if (it.id == event.messageId) it.copy(isPinned = true) else it
                                }
                            )
                        }
                    }
                    is SocketEvent.MessageUnpinned -> {
                        if (event.chatId == chatId) {
                            _uiState.value = _uiState.value.copy(
                                pinnedMessage = null,
                                pinnedMessages = _uiState.value.pinnedMessages.filter { it.id != event.messageId },
                                messages = _uiState.value.messages.map {
                                    if (it.id == event.messageId) it.copy(isPinned = false) else it
                                }
                            )
                        }
                    }
                    is SocketEvent.PinnedMessages -> {
                        if (event.chatId == chatId) {
                            _uiState.value = _uiState.value.copy(
                                pinnedMessage = event.messages.firstOrNull(),
                                pinnedMessages = event.messages
                            )
                        }
                    }
                    is SocketEvent.UserProfileUpdated -> {
                        _uiState.value = _uiState.value.copy(
                            users = _uiState.value.users.map { u ->
                                if (u.id == event.userId) u.copy(
                                    username = event.username.ifBlank { u.username },
                                    statusText = event.statusText.ifEmpty { null },
                                    fullName = event.fullName.ifEmpty { null },
                                    mobilePhone = event.mobilePhone.ifEmpty { null }
                                ) else u
                            }
                        )
                    }
                    is SocketEvent.UserAvatarUpdated -> {
                        _uiState.value = _uiState.value.copy(
                            users = _uiState.value.users.map { u ->
                                if (u.id == event.userId) u.copy(avatar = event.avatar) else u
                            },
                            chat = _uiState.value.chat?.let { c ->
                                if (c.participants.contains(event.userId) && c.type == "direct")
                                    c.copy(avatar = event.avatar) else c
                            }
                        )
                    }
                    is SocketEvent.ChatAvatarUpdated -> {
                        if (event.chatId == chatId) {
                            _uiState.value = _uiState.value.copy(
                                chat = event.chat ?: _uiState.value.chat?.copy(avatar = event.avatar)
                            )
                        }
                    }
                    is SocketEvent.UserStatusChanged -> {
                        val chat = _uiState.value.chat
                        if (chat != null && (chat.participants.contains(event.userId) || chat.createdBy == event.userId)) {
                            _uiState.value = _uiState.value.copy(
                                chat = chat.copy(
                                    isOnline = event.status == "online",
                                    lastSeen = if (event.status == "online") null
                                        else (event.lastSeen ?: chat.lastSeen)
                                )
                            )
                        }
                    }
                    is SocketEvent.UsersList -> {
                        _uiState.value = _uiState.value.copy(users = event.users)
                    }
                    is SocketEvent.Disconnected -> {
                        _uiState.value = _uiState.value.copy(isConnected = false)
                    }
                    is SocketEvent.Error -> {
                        _uiState.value = _uiState.value.copy(
                            error = event.message,
                            isLoading = false
                        )
                    }
                    else -> {}
                }
            }
        }
    }

    fun sendMessage(
        text: String,
        fileUrl: String? = null,
        fileMimetype: String? = null,
        filename: String? = null,
        fileSize: Long = 0,
        forceReply: Message? = null
    ) {
        val chat = _uiState.value.chat ?: return
        if (text.isBlank() && fileUrl == null) return

        val replyTo = forceReply ?: _uiState.value.replyToMessage
        val ttl = _uiState.value.selfDestructSeconds
        val expiresAt = if (ttl > 0) isoFromNow(ttl) else null
        val replyJson = replyTo?.let {
            JSONObject().apply {
                put("messageId", it.id)
                put("text", it.text)
                put("senderName", it.senderName)
            }
        }
        val file = if (fileUrl != null) {
            JSONObject().apply {
                put("filename", filename ?: "Голосовое сообщение")
                put("url", fileUrl)
                put("size", fileSize)
                put("mimetype", fileMimetype ?: "audio/mp4")
            }
        } else null

        val localId = "local_${java.util.UUID.randomUUID()}"
        val me = _uiState.value.currentUser
        val optimistic = Message(
            id = localId,
            localId = localId,
            chatId = chat.id,
            senderId = me?.id ?: "",
            senderName = me?.username ?: "",
            senderAvatar = me?.avatar,
            text = text,
            fileData = fileUrl?.let { FileData(name = filename ?: "", url = it, size = fileSize, mimetype = fileMimetype ?: "") },
            replyTo = replyTo?.let { ReplyTo(it.id, it.text, it.senderName) },
            timestamp = nowTimestamp(),
            status = "sending",
            expiresAt = expiresAt
        )
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages + optimistic,
            replyToMessage = null,
            selfDestructSeconds = 0
        )
        socketManager.sendMessage(chat.id, text, replyJson, file, localId, expiresAt)
    }

    private fun isoFromNow(seconds: Int): String {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US)
        fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return fmt.format(java.util.Date(System.currentTimeMillis() + seconds * 1000L))
    }

    fun setSelfDestruct(seconds: Int) {
        _uiState.value = _uiState.value.copy(selfDestructSeconds = seconds)
    }

    fun showSelfDestructMenu() {
        _uiState.value = _uiState.value.copy(showSelfDestructPicker = true)
    }

    fun hideSelfDestructMenu() {
        _uiState.value = _uiState.value.copy(showSelfDestructPicker = false)
    }

    fun sendSticker(file: String) {
        val chat = _uiState.value.chat ?: return
        val localId = "local_${java.util.UUID.randomUUID()}"
        val me = _uiState.value.currentUser
        val text = StickerManager.wrapStickerText(file)
        val optimistic = Message(
            id = localId,
            localId = localId,
            chatId = chat.id,
            senderId = me?.id ?: "",
            senderName = me?.username ?: "",
            senderAvatar = me?.avatar,
            text = text,
            timestamp = nowTimestamp(),
            status = "sending"
        )
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages + optimistic,
            showStickerPicker = false
        )
        socketManager.sendMessage(chat.id, text, null, null, localId)
        rememberRecentSticker(file)
    }

    private fun rememberRecentSticker(file: String) {
        val catalog = StickerManager.loadCatalog(getApplication())
        val all = catalog.variants.values
            .flatMap { it.categories.values }
            .flatMap { it.stickers }
        val item = all.firstOrNull { it.file == file } ?: return
        StickerManager.addStickerToHistory(getApplication(), item)
    }

    fun retryMessage(message: Message) {
        val chat = _uiState.value.chat ?: return
        val localId = message.localId ?: return
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages.map {
                if (it.localId == localId) it.copy(status = "sending") else it
            }
        )
        val file = message.fileData?.let {
            JSONObject().apply {
                put("filename", it.name)
                put("url", it.url)
                put("size", it.size)
                put("mimetype", it.mimetype)
            }
        }
        socketManager.sendMessage(chat.id, message.text, message.replyTo?.let {
            JSONObject().apply {
                put("messageId", it.messageId)
                put("text", it.text)
                put("senderName", it.senderName)
            }
        }, file, localId)
    }

    fun loadOlder() {
        val state = _uiState.value
        val chat = state.chat ?: return
        if (!state.hasMore || state.isLoadingOlder) return
        val oldest = state.messages.firstOrNull { it.localId == null } ?: return
        _uiState.value = state.copy(isLoadingOlder = true)
        socketManager.getMessagesBefore(chat.id, oldest.timestamp)
    }

    private fun nowTimestamp(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
            .format(java.util.Date())

    fun startRecording(cacheDir: java.io.File) {
        try {
            audioRecorder.start(cacheDir)
            _uiState.value = _uiState.value.copy(isRecording = true, recordingDurationMs = 0L)
            recordingTimerJob?.cancel()
            recordingTimerJob = viewModelScope.launch {
                var elapsed = 0L
                while (audioRecorder.isRecording) {
                    delay(200)
                    elapsed += 200
                    _uiState.value = _uiState.value.copy(recordingDurationMs = elapsed)
                    if (elapsed > 60_000) {
                        stopRecordingAndSend()
                        break
                    }
                }
            }
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(isRecording = false)
        }
    }

    fun stopRecordingAndSend() {
        recordingTimerJob?.cancel()
        val result = audioRecorder.stop() ?: return
        val (file, durationMs, _) = result
        val audioFile = file ?: return
        _uiState.value = _uiState.value.copy(isRecording = false, recordingDurationMs = 0L)

        viewModelScope.launch {
            val uploadResult = audioUploader.upload(audioFile)
            if (uploadResult != null) {
                sendMessage(text = "", fileUrl = uploadResult.url, fileMimetype = uploadResult.mimetype, filename = uploadResult.filename, fileSize = uploadResult.size)
            }
        }
    }

    fun cancelRecording() {
        recordingTimerJob?.cancel()
        audioRecorder.cancel()
        _uiState.value = _uiState.value.copy(isRecording = false, recordingDurationMs = 0L)
    }

    fun sendTyping(isTyping: Boolean) {
        val chat = _uiState.value.chat ?: return
        if (isTyping == wasTyping) return
        wasTyping = isTyping

        typingJob?.cancel()
        typingJob = viewModelScope.launch {
            socketManager.sendTyping(chat.id, isTyping)
            if (isTyping) {
                delay(3000)
                wasTyping = false
                socketManager.sendTyping(chat.id, false)
            }
        }
    }

    fun setReplyTo(message: Message?) {
        _uiState.value = _uiState.value.copy(replyToMessage = message, editingMessage = null)
    }

    fun setEditing(message: Message?) {
        _uiState.value = _uiState.value.copy(editingMessage = message, replyToMessage = null)
    }

    fun deleteMessage(message: Message) {
        _uiState.value = _uiState.value.copy(showDeleteConfirm = message, showContextMenu = false)
    }

    /**
     * `mode=everyone` удаляет у всех, но сервер разрешает это автору только в
     * течение 2 часов (или админу), `mode=me` прячет сообщение локально.
     * Сокетный `delete_message` жёстко стирает запись у всех без окна — здесь
     * он больше не используется.
     */
    fun confirmDelete(forEveryone: Boolean = true) {
        val msg = _uiState.value.showDeleteConfirm ?: return
        val user = _uiState.value.currentUser ?: return
        _uiState.value = _uiState.value.copy(showDeleteConfirm = null)

        if (!forEveryone) {
            _uiState.value = _uiState.value.copy(
                messages = _uiState.value.messages.filter { it.id != msg.id }
            )
        }

        viewModelScope.launch {
            try {
                val mode = if (forEveryone) "everyone" else "me"
                val response = RetrofitClient.messagesApi.deleteMessage(
                    messageId = msg.id,
                    userId = user.id,
                    mode = mode,
                    adminId = if (user.isAdmin) user.id else null
                )
                if (!response.isSuccessful && forEveryone) {
                    // Откат оптимистичного состояния: сервер не дал удалить у всех
                    _uiState.value = _uiState.value.copy(
                        error = if (response.code() == 403)
                            "Удалить у всех можно только в течение 2 часов после отправки"
                        else "Не удалось удалить сообщение"
                    )
                }
            } catch (e: Exception) {
                Log.e("ChatVM", "deleteMessage failed", e)
                _uiState.value = _uiState.value.copy(error = "Не удалось удалить сообщение")
            }
        }
    }

    fun canDeleteForEveryone(message: Message): Boolean {
        val me = _uiState.value.currentUser ?: return false
        if (message.senderId != me.id && !me.isAdmin) return false
        if (me.isAdmin) return true
        val sentAt = parseIsoTimestamp(message.timestamp) ?: return false
        return System.currentTimeMillis() - sentAt <= TWO_HOURS_MS
    }

    fun deleteForEveryone(message: Message) {
        _uiState.value = _uiState.value.copy(showDeleteConfirm = message)
        confirmDelete(forEveryone = true)
    }

    // ── Треды ───────────────────────────────────────────────────────────────

    fun openThread(message: Message) {
        _uiState.value = _uiState.value.copy(threadLoading = true, threadError = null)
        viewModelScope.launch {
            val userId = _uiState.value.currentUser?.id ?: return@launch
            try {
                val response = RetrofitClient.messagesApi.thread(message.id, userId)
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    _uiState.value = _uiState.value.copy(
                        threadLoading = false,
                        threadOriginal = body.original ?: message,
                        threadReplies = body.replies
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        threadLoading = false,
                        threadError = "Не удалось загрузить обсуждение"
                    )
                }
            } catch (e: Exception) {
                Log.e("ChatVM", "openThread failed", e)
                _uiState.value = _uiState.value.copy(
                    threadLoading = false,
                    threadError = "Не удалось загрузить обсуждение"
                )
            }
        }
    }

    fun closeThread() {
        _uiState.value = _uiState.value.copy(
            threadOriginal = null,
            threadReplies = emptyList(),
            threadLoading = false,
            threadError = null
        )
    }

    fun sendThreadReply(text: String) {
        val original = _uiState.value.threadOriginal ?: return
        val chat = _uiState.value.chat ?: return
        val me = _uiState.value.currentUser ?: return
        if (text.isBlank()) return

        val localId = "thread_local_${java.util.UUID.randomUUID()}"
        val optimistic = Message(
            id = localId,
            localId = localId,
            chatId = chat.id,
            senderId = me.id,
            senderName = me.username,
            senderAvatar = me.avatar,
            text = text,
            timestamp = nowTimestamp(),
            status = "sending",
            replyTo = ReplyTo(original.id, original.text, original.senderName)
        )
        _uiState.value = _uiState.value.copy(threadReplies = _uiState.value.threadReplies + optimistic)

        viewModelScope.launch {
            try {
                // Ответ в треде помечается thread=1 и не попадает в основную ленту.
                val response = RetrofitClient.messagesApi.sendRest(
                    mapOf(
                        "chatId" to chat.id,
                        "senderId" to me.id,
                        "text" to text,
                        "replyTo" to mapOf(
                            "messageId" to original.id,
                            "text" to original.text,
                            "senderName" to original.senderName,
                            "thread" to true
                        )
                    )
                )
                val ok = response.isSuccessful
                _uiState.value = _uiState.value.copy(
                    threadReplies = _uiState.value.threadReplies.map {
                        if (it.localId == localId) it.copy(status = if (ok) "sent" else "failed") else it
                    }
                )
                if (ok) openThread(original)
            } catch (e: Exception) {
                Log.e("ChatVM", "sendThreadReply failed", e)
                _uiState.value = _uiState.value.copy(
                    threadReplies = _uiState.value.threadReplies.map {
                        if (it.localId == localId) it.copy(status = "failed") else it
                    }
                )
            }
        }
    }

    private fun parseIsoTimestamp(raw: String): Long? {
        if (raw.isBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (p in patterns) {
            val parsed = runCatching {
                java.text.SimpleDateFormat(p, java.util.Locale.US)
                    .apply { isLenient = false }
                    .parse(raw.replace(" ", "T"))?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun confirmDelete() {
        _uiState.value.showDeleteConfirm?.let { msg ->
            socketManager.deleteMessage(msg.id)
        }
        _uiState.value = _uiState.value.copy(showDeleteConfirm = null)
    }

    fun cancelDelete() {
        _uiState.value = _uiState.value.copy(showDeleteConfirm = null)
    }

    fun showForwardUI(message: Message) {
        _uiState.value = _uiState.value.copy(showForwardDialog = true, forwardMessage = message, showContextMenu = false)
        socketManager.getUsers()
    }

    fun cancelForward() {
        _uiState.value = _uiState.value.copy(showForwardDialog = false, forwardMessage = null)
    }

    fun forwardToUser(targetUserId: String) {
        _uiState.value.forwardMessage?.let { msg ->
            socketManager.forwardMessage(msg.id, targetUserId)
        }
        _uiState.value = _uiState.value.copy(showForwardDialog = false, forwardMessage = null)
    }

    fun pinMessage(message: Message) {
        if (message.isPinned) {
            socketManager.unpinMessage(message.id)
        } else {
            socketManager.pinMessage(message.id)
        }
        _uiState.value = _uiState.value.copy(showContextMenu = false, contextMenuMessage = null)
    }

    fun unpinCurrent() {
        _uiState.value.pinnedMessage?.let { msg ->
            socketManager.unpinMessage(msg.id)
        }
    }

    fun cyclePinnedMessage() {
        val pinned = _uiState.value.pinnedMessages
        if (pinned.isEmpty()) return
        val currentId = _uiState.value.pinnedMessage?.id
        val nextIndex = pinned.indexOfFirst { it.id == currentId } + 1
        val next = pinned[nextIndex % pinned.size]
        _uiState.value = _uiState.value.copy(pinnedMessage = next)
    }

    fun jumpToMessage(messageId: String) {
        _uiState.value = _uiState.value.copy(scrollToMessageId = messageId, scrollToToken = System.nanoTime())
    }

    fun consumeScrollRequest() {
        if (_uiState.value.scrollToMessageId != null) {
            _uiState.value = _uiState.value.copy(scrollToMessageId = null)
        }
    }

    fun showImageViewer(url: String) {
        _uiState.value = _uiState.value.copy(
            imageViewerUrls = listOf(url),
            imageViewerIndex = 0
        )
    }

    fun showImageViewer(urls: List<String>, startIndex: Int) {
        if (urls.isEmpty()) return
        _uiState.value = _uiState.value.copy(
            imageViewerUrls = urls,
            imageViewerIndex = startIndex.coerceIn(0, urls.size - 1)
        )
    }

    fun hideImageViewer() {
        _uiState.value = _uiState.value.copy(
            imageViewerUrls = emptyList(),
            imageViewerIndex = 0
        )
    }

    fun showUserInfo() {
        _uiState.value = _uiState.value.copy(showUserInfo = true)
    }

    fun hideUserInfo() {
        _uiState.value = _uiState.value.copy(showUserInfo = false)
    }

    fun showGroupInfo() {
        _uiState.value = _uiState.value.copy(showGroupInfo = true)
    }

    fun hideGroupInfo() {
        _uiState.value = _uiState.value.copy(showGroupInfo = false)
    }

    fun toggleStickerPicker() {
        _uiState.value = _uiState.value.copy(
            showStickerPicker = !_uiState.value.showStickerPicker,
            showEmojiPicker = false
        )
    }

    fun toggleEmojiPicker() {
        _uiState.value = _uiState.value.copy(
            showEmojiPicker = !_uiState.value.showEmojiPicker,
            showStickerPicker = false
        )
    }

    fun hidePickers() {
        _uiState.value = _uiState.value.copy(showStickerPicker = false, showEmojiPicker = false)
    }

    fun uploadAndSendFile(context: android.content.Context, uri: android.net.Uri, mimeType: String? = null) {
        uploadAndSendFiles(context, listOf(uri), _uiState.value.replyToMessage, mimeType)
    }

    /**
     * Мульти-загрузка. Как и в веб-версии текст и reply прикрепляются только
     * к первому сообщению — остальные файлы уходят отдельными сообщениями.
     */
    fun uploadAndSendFiles(
        context: android.content.Context,
        uris: List<android.net.Uri>,
        replyTo: Message? = _uiState.value.replyToMessage,
        firstMimeType: String? = null
    ) {
        if (uris.isEmpty()) return

        viewModelScope.launch {
            uris.forEachIndexed { index, uri ->
                val mime = when {
                    index == 0 && firstMimeType != null -> firstMimeType
                    else -> context.contentResolver.getType(uri) ?: "application/octet-stream"
                }
                val name = queryDisplayName(context, uri)
                val result = runCatching { fileUploader.upload(context, uri, mime, name) }.getOrNull()
                    ?: return@forEachIndexed

                // Как и в веб-версии reply прикрепляется только к первому файлу.
                sendMessage(
                    text = "",
                    fileUrl = result.url,
                    fileMimetype = result.mimetype,
                    filename = result.filename,
                    fileSize = result.size,
                    forceReply = if (index == 0) replyTo else null
                )
            }
        }
    }

    private fun queryDisplayName(context: android.content.Context, uri: android.net.Uri): String? =
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()

    fun startSearch() {
        _uiState.value = _uiState.value.copy(isSearching = true, searchQuery = "")
    }

    fun stopSearch() {
        _uiState.value = _uiState.value.copy(isSearching = false, searchQuery = "")
    }

    fun setSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun getFilteredMessages(): List<Message> {
        val q = _uiState.value.searchQuery.trim().lowercase()
        if (q.isEmpty() || !_uiState.value.isSearching) return _uiState.value.messages
        return _uiState.value.messages.filter { msg ->
            msg.text.lowercase().contains(q) ||
            msg.senderName.lowercase().contains(q) ||
            (msg.fileData?.name?.lowercase()?.contains(q) == true)
        }
    }

    fun fetchLinkPreview(url: String) {
        if (previewCache.containsKey(url)) return
        viewModelScope.launch {
            try {
                val api = RetrofitClient.apiService
                val response = api.linkPreview(url)
                if (response.isSuccessful) {
                    val preview = response.body() ?: return@launch
                    previewCache[url] = preview
                    _uiState.value = _uiState.value.copy(
                        linkPreviews = previewCache.toMap()
                    )
                }
            } catch (e: Exception) {
                Log.e("ChatVM", "fetchLinkPreview error for url=$url", e)
            }
        }
    }

    fun toggleReaction(messageId: String, emoji: String) {
        val msg = _uiState.value.messages.find { it.id == messageId } ?: return
        val userId = _uiState.value.currentUser?.id ?: return
        val hasReaction = msg.reactions.any { it.userId == userId && it.emoji == emoji }
        if (hasReaction) {
            removeReaction(messageId, emoji)
        } else {
            addReaction(messageId, emoji)
        }
        _uiState.value = _uiState.value.copy(showContextMenu = false, contextMenuMessage = null)
    }

    fun showContextMenu(message: Message) {
        _uiState.value = _uiState.value.copy(showContextMenu = true, contextMenuMessage = message)
    }

    fun hideContextMenu() {
        _uiState.value = _uiState.value.copy(showContextMenu = false, contextMenuMessage = null)
    }

    fun editSubmit(messageId: String, newText: String) {
        if (newText.isNotBlank()) {
            socketManager.editMessage(messageId, newText)
        }
        _uiState.value = _uiState.value.copy(editingMessage = null)
    }

    fun updateUsers(users: List<User>) {
        _uiState.value = _uiState.value.copy(users = users)
    }

    fun addReaction(messageId: String, emoji: String) {
        socketManager.addReaction(messageId, emoji)
    }

    fun removeReaction(messageId: String, emoji: String) {
        socketManager.removeReaction(messageId, emoji)
    }

    // ── Опросы ───────────────────────────────────────────────────────────────

fun createPoll(question: String, options: List<String>, isAnonymous: Boolean, allowsMultiple: Boolean) {
        val chat = _uiState.value.chat ?: return
        val userId = _uiState.value.currentUser?.id ?: return
        val cleanOptions = options.map { it.trim() }.filter { it.isNotEmpty() }.take(10)
        if (question.isBlank() || cleanOptions.size < 2) {
            _uiState.value = _uiState.value.copy(error = "Нужно минимум 2 варианта ответа")
            return
        }

        viewModelScope.launch {
            try {
                RetrofitClient.chatsApi.createPoll(
                    mapOf(
                        "chatId" to chat.id,
                        "userId" to userId,
                        "question" to question.trim(),
                        "options" to cleanOptions,
                        "isAnonymous" to isAnonymous,
                        "allowsMultiple" to allowsMultiple
                    )
                )
                _uiState.value = _uiState.value.copy(showPollCreator = false)
            } catch (e: Exception) {
                Log.e("ChatVM", "createPoll failed", e)
                _uiState.value = _uiState.value.copy(error = "Не удалось создать опрос")
            }
        }
    }

    fun vote(pollId: String, optionIndex: Int) {
        val userId = _uiState.value.currentUser?.id ?: return
        viewModelScope.launch {
            runCatching { RetrofitClient.chatsApi.vote(pollId, mapOf("userId" to userId, "optionIndex" to optionIndex)) }
        }
    }

    fun showPollCreator() {
        _uiState.value = _uiState.value.copy(showPollCreator = true)
    }

    fun hidePollCreator() {
        _uiState.value = _uiState.value.copy(showPollCreator = false)
    }

    fun applyPollUpdate(pollJson: JSONObject) {
        val pollId = pollJson.optString("id", "")
        if (pollId.isBlank()) return
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages.map { msg ->
                val current = msg.poll ?: return@map msg
                if (current.id != pollId) msg else msg.copy(poll = mergePoll(current, pollJson))
            }
        )
    }

    private fun mergePoll(current: MessagePoll, update: JSONObject): MessagePoll {
        val options = update.optJSONArray("options")?.let { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.optJSONObject(i) ?: return@map null
                PollOption(
                    index = o.optInt("index", i),
                    text = o.optString("text", ""),
                    votes = o.optInt("votes", o.optInt("count", 0))
                )
            }.filterNotNull()
        } ?: current.options

        val voted = update.optJSONArray("votedIndices")?.let { arr ->
            (0 until arr.length()).map { arr.optInt(it, -1) }
        } ?: current.votedIndices

        return current.copy(options = options, votedIndices = voted)
    }

    fun sendBotButtonText(text: String) {
        val chat = _uiState.value.chat ?: return
        sendMessage(text)
    }

    // ── Кто прочитал ────────────────────────────────────────────────────────

    fun toggleReadBy(message: Message) {
        val existing = _uiState.value.readByMessage
        if (existing?.id == message.id) {
            _uiState.value = _uiState.value.copy(readByMessage = null, readByUsers = emptyList())
            return
        }

        _uiState.value = _uiState.value.copy(
            readByMessage = message,
            readByLoading = true,
            readByUsers = emptyList()
        )

        viewModelScope.launch {
            runCatching {
                RetrofitClient.messagesApi.readBy(message.id).body()?.get("readers")
            }.onSuccess { readers ->
                _uiState.value = _uiState.value.copy(
                    readByLoading = false,
                    readByUsers = readers.orEmpty().map {
                        com.chatursa.app.data.model.ReadByEntry(
                            userId = it.userId,
                            username = it.username,
                            avatar = it.avatar,
                            readAt = it.readAt
                        )
                    }
                )
            }.onFailure {
                _uiState.value = _uiState.value.copy(readByLoading = false)
            }
        }
    }

    fun hideReadBy() {
        _uiState.value = _uiState.value.copy(
            readByMessage = null,
            readByUsers = emptyList(),
            readByLoading = false
        )
    }

    private val draftPrefs: SharedPreferences get() = Prefs.drafts

    fun loadDraft(chatId: String): String = draftPrefs.getString(chatId, "") ?: ""

    fun saveDraft(chatId: String, text: String) {
        if (text.isBlank()) draftPrefs.edit().remove(chatId).apply()
        else draftPrefs.edit().putString(chatId, text).apply()
    }

    fun reloadMessages() {
        _uiState.value.chat?.let { chat ->
            socketManager.joinChat(chat.id)
        }
    }

    fun disconnect() {
        collectJob?.cancel()
        // Сокет общий для приложения — здесь только отписка от событий экрана
        pendingChatId = null
    }

    private fun markMessagesAsRead(messages: List<Message>) {
        val userId = _uiState.value.currentUser?.id ?: return
        val hasUnreadFromOthers = messages.any { it.senderId != userId && it.readAt == null }
        if (!hasUnreadFromOthers) return
        _uiState.value.chat?.let { chat -> socketManager.markRead(chat.id) }
    }

    private fun updateReaction(messageId: String, userId: String, emoji: String, userName: String, add: Boolean) {
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages.map { msg ->
                if (msg.id == messageId) {
                    val reactions = msg.reactions.toMutableList()
                    if (add) {
                        val existingIndex = reactions.indexOfFirst { it.userId == userId && it.emoji == emoji }
                        if (existingIndex == -1) {
                            reactions.add(com.chatursa.app.data.model.Reaction(userId, emoji, userName))
                        }
                    } else {
                        reactions.removeAll { it.userId == userId && it.emoji == emoji }
                    }
                    msg.copy(reactions = reactions)
                } else msg
            }
        )
    }

    override fun onCleared() {
        super.onCleared()
        collectJob?.cancel()
    }
}
