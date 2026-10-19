package com.chatursa.app.data.network

import android.util.Log
import com.chatursa.app.AppConfig
import com.chatursa.app.data.model.BotButton
import com.chatursa.app.data.model.Chat
import com.chatursa.app.data.model.ChatParticipant
import com.chatursa.app.data.model.FileData
import com.chatursa.app.data.model.ForwardedFrom
import com.chatursa.app.data.model.Message
import com.chatursa.app.data.model.MessagePoll
import com.chatursa.app.data.model.PollOption
import com.chatursa.app.data.model.Reaction
import com.chatursa.app.data.model.ReplyTo
import com.chatursa.app.data.model.User
import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.engineio.client.transports.WebSocket
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class SocketEvent {
    data class Connected(val user: User, val chats: List<Chat>) : SocketEvent()
    data class NewMessage(val message: Message, val chat: Chat? = null) : SocketEvent()
    data class ChatHistory(val chatId: String, val messages: List<Message>, val chat: Chat? = null, val hasMore: Boolean = false) : SocketEvent()
    data class OlderMessages(val chatId: String, val messages: List<Message>, val hasMore: Boolean) : SocketEvent()
    data class ChatCreated(val chat: Chat) : SocketEvent()
    data class ChatUpdated(val chat: Chat) : SocketEvent()
    data class ChatsList(val chats: List<Chat>) : SocketEvent()
    data class UserStatusChanged(val userId: String, val status: String, val lastSeen: String? = null) : SocketEvent()
    data class UserTyping(val chatId: String, val userId: String, val userName: String, val isTyping: Boolean = true) : SocketEvent()
    data class BotTyping(val chatId: String, val isTyping: Boolean) : SocketEvent()
    data class UsersList(val users: List<User>) : SocketEvent()
    data class MessageDeleted(val chatId: String, val messageId: String, val deletedBy: String? = null, val deletedByName: String? = null) : SocketEvent()
    data class MessageHidden(val chatId: String, val messageId: String) : SocketEvent()
    data class MessageEdited(val chatId: String, val messageId: String, val text: String, val editedAt: String? = null) : SocketEvent()
    data class ReactionAdded(val messageId: String, val userId: String, val emoji: String, val userName: String) : SocketEvent()
    data class ReactionRemoved(val messageId: String, val userId: String, val emoji: String) : SocketEvent()
    data class MessagesRead(val chatId: String, val userId: String, val readAt: String? = null) : SocketEvent()
    data class UserProfileUpdated(val userId: String, val username: String, val statusText: String, val fullName: String, val mobilePhone: String, val workPhone: String) : SocketEvent()
    data class UserAvatarUpdated(val userId: String, val avatar: String?) : SocketEvent()
    data class ChatAvatarUpdated(val chatId: String, val avatar: String?, val chat: Chat? = null) : SocketEvent()
    data class MessagePinned(val chatId: String, val messageId: String, val message: Message? = null, val pinnedByName: String? = null) : SocketEvent()
    data class MessageUnpinned(val chatId: String, val messageId: String) : SocketEvent()
    data class PinnedMessages(val chatId: String, val messages: List<Message>) : SocketEvent()
    data class PinFailed(val unpin: Boolean, val message: String) : SocketEvent()
    data class MessageAck(val localId: String, val ok: Boolean, val messageId: String? = null, val error: String? = null) : SocketEvent()
    data class UserMentioned(val chatId: String, val messageId: String?, val senderName: String, val text: String) : SocketEvent()
    data class GroupEvent(val chatId: String, val messageId: String?, val text: String, val timestamp: String?) : SocketEvent()
    data class ParticipantAdded(val chat: Chat?) : SocketEvent()
    data class ParticipantLeft(val chat: Chat?) : SocketEvent()
    data class ParticipantRoleChanged(val chat: Chat?) : SocketEvent()
    data class OwnershipTransferred(val chat: Chat?) : SocketEvent()
    data class GroupSettingsUpdated(val chat: Chat?) : SocketEvent()
    data class RemovedFromChat(val chatId: String) : SocketEvent()
    data class PollVote(val pollId: String, val payload: JSONObject) : SocketEvent()
    data class UploadError(val message: String, val code: String?) : SocketEvent()
    data class NewAnnouncement(val payload: JSONObject) : SocketEvent()
    data class AdminNotification(val type: String, val title: String, val message: String, val requestId: String?) : SocketEvent()
    data class TaskChanged(val kind: String, val taskId: String?, val task: JSONObject?) : SocketEvent()
    data class SharedTask(val kind: String, val shareId: String?, val newTaskId: String?) : SocketEvent()
    data class ScheduledMessageEvent(val kind: String, val id: String?, val chatId: String?, val payload: JSONObject?) : SocketEvent()
    data class CallIncoming(val callId: String, val callType: String, val fromUserId: String, val fromName: String) : SocketEvent()
    data class CallEnded(val callId: String, val reason: String) : SocketEvent()
    data class RtcSignal(val fromUserId: String, val payload: JSONObject) : SocketEvent()
    data class Error(val message: String) : SocketEvent()
    object Disconnected : SocketEvent()
}

class SocketManager {

    companion object {
        private const val TAG = "SocketManager"
    }

    private var socket: Socket? = null
    private val _events = MutableSharedFlow<SocketEvent>(
        replay = 0,
        extraBufferCapacity = 512
    )
    val events: SharedFlow<SocketEvent> = _events.asSharedFlow()

    private var currentUserId: String? = null
    private var currentUsername: String? = null
    private var activeUser: User? = null

    fun connect(user: User) {
        disconnect()

        currentUserId = user.id
        currentUsername = user.username
        activeUser = user

        try {
            val options = IO.Options.builder()
                .setForceNew(true)
                .setReconnection(true)
                .setReconnectionAttempts(Int.MAX_VALUE)
                .setReconnectionDelay(1000)
                .setReconnectionDelayMax(5000)
                .setTimeout(30000)
                .setTransports(arrayOf(WebSocket.NAME))
                .build()

            Log.d(TAG, "Connecting to ${AppConfig.SOCKET_URL}")
            socket = IO.socket(AppConfig.SOCKET_URL, options)

            socket?.on(Socket.EVENT_CONNECT) {
                Log.d(TAG, "EVENT_CONNECT fired")
                val u = activeUser ?: return@on
                socket?.emit("user_joined", JSONObject().apply {
                    put("userId", u.id)
                    put("email", u.email)
                    put("username", u.username)
                    put("avatar", u.avatar ?: JSONObject.NULL)
                })
            }

            socket?.on(Socket.EVENT_DISCONNECT) {
                Log.d(TAG, "EVENT_DISCONNECT fired")
                _events.tryEmit(SocketEvent.Disconnected)
            }

            socket?.on("reconnect_attempt") { args ->
                val attempt = if (args.isNotEmpty()) args[0].toString() else "?"
                Log.d(TAG, "reconnect_attempt: $attempt")
            }

            socket?.on("reconnect") {
                Log.d(TAG, "reconnect fired")
                val u = activeUser ?: return@on
                socket?.emit("user_joined", JSONObject().apply {
                    put("userId", u.id)
                    put("email", u.email)
                    put("username", u.username)
                    put("avatar", u.avatar ?: JSONObject.NULL)
                })
            }

            socket?.on("reconnect_error") { args ->
                val err = if (args.isNotEmpty()) args[0].toString() else "Unknown"
                Log.e(TAG, "reconnect_error: $err")
            }

            socket?.on(Socket.EVENT_CONNECT_ERROR) { args ->
                val err = if (args.isNotEmpty()) args[0].toString() else "Unknown"
                Log.e(TAG, "EVENT_CONNECT_ERROR: $err")
                _events.tryEmit(SocketEvent.Error("$err"))
            }

            socket?.on("user_joined_success") { args ->
                try {
                    Log.d(TAG, "user_joined_success received")
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val userJson = data.getJSONObject("user")
                        val pUser = parseUser(userJson)
                        val chats = if (data.has("chats") && !data.isNull("chats")) {
                            parseChats(data.getJSONArray("chats"), currentUsername)
                        } else emptyList()
                        Log.d(TAG, "Loaded ${chats.size} chats")
                        _events.tryEmit(SocketEvent.Connected(pUser, chats))
                        socket?.emit("get_users")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "user_joined_success parse error", e)
                    _events.tryEmit(SocketEvent.Error("Ошибка данных: ${e.message}"))
                }
            }

            socket?.on("new_message") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val msgJson = if (data.has("message")) data.getJSONObject("message") else data
                        // Чат может быть незнакомым (первое сообщение в direct-чате,
                        // созданном другим пользователем) — передаём его для upsert
                        val chatJson = if (data.has("chat") && !data.isNull("chat"))
                            data.getJSONObject("chat") else null
                        _events.tryEmit(SocketEvent.NewMessage(
                            parseMessage(msgJson),
                            chatJson?.let { parseChat(it, currentUsername) }
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "new_message parse error", e) }
            }

            socket?.on("chat_history") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val chatId = data.getString("chatId")
                        val msgs = if (data.has("messages") && !data.isNull("messages")) {
                            val arr = data.getJSONArray("messages")
                            (0 until arr.length()).map { parseMessage(arr.getJSONObject(it)) }
                        } else emptyList()
                        val chatObj = if (data.has("chat") && !data.isNull("chat")) {
                            parseChat(data.getJSONObject("chat"), currentUsername)
                        } else null
                        _events.tryEmit(SocketEvent.ChatHistory(chatId, msgs, chatObj, data.optBoolean("hasMore", false)))
                    }
                } catch (e: Exception) { Log.e(TAG, "chat_history parse error", e) }
            }

            socket?.on("chat_created") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val chatJson = if (data.has("chat")) data.getJSONObject("chat") else data
                        _events.tryEmit(SocketEvent.ChatCreated(parseChat(chatJson, currentUsername)))
                    }
                } catch (e: Exception) { Log.e(TAG, "chat_created parse error", e) }
            }

            socket?.on("chat_updated") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val chatJson = if (data.has("chat")) data.getJSONObject("chat") else data
                        _events.tryEmit(SocketEvent.ChatUpdated(parseChat(chatJson, currentUsername)))
                    }
                } catch (e: Exception) { Log.e(TAG, "chat_updated parse error", e) }
            }

            socket?.on("user_status_changed") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.UserStatusChanged(
                            data.getString("userId"),
                            data.optString("status", "offline"),
                            data.optString("last_seen", null)?.ifEmpty { null }
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "user_status_changed parse error", e) }
            }

            socket?.on("user_typing") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.UserTyping(
                            data.getString("chatId"),
                            data.optString("userId", ""),
                            data.optString("username", data.optString("userName", "")),
                            data.optBoolean("isTyping", true)
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "user_typing parse error", e) }
            }

            socket?.on("users_list") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val arr = args[0] as JSONArray
                        val users = (0 until arr.length()).map { parseUserListUser(arr.getJSONObject(it)) }
                        _events.tryEmit(SocketEvent.UsersList(users))
                    }
                } catch (e: Exception) { Log.e(TAG, "users_list parse error", e) }
            }

            socket?.on("message_deleted") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.MessageDeleted(
                            data.optString("chatId", data.optString("chat_id", "")),
                            data.optString("messageId", data.optString("id", "")),
                            data.optString("deletedBy", data.optString("deleted_by", null))?.ifEmpty { null },
                            data.optString("deletedByName", null)?.ifEmpty { null }
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "message_deleted parse error", e) }
            }

            socket?.on("message_hidden") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.MessageHidden(
                            data.optString("chatId", ""), data.optString("messageId", "")
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "message_hidden parse error", e) }
            }

            socket?.on("message_edited") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.MessageEdited(
                            data.optString("chatId", ""),
                            data.optString("messageId", ""),
                            data.optString("newText", ""),
                            data.optString("editedAt", null)?.ifEmpty { null }
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "message_edited parse error", e) }
            }

            socket?.on("user_profile_updated") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.UserProfileUpdated(
                            data.getString("userId"),
                            data.optString("username", ""),
                            data.optString("status_text", ""),
                            data.optString("full_name", ""),
                            data.optString("mobile_phone", ""),
                            data.optString("work_phone", "")
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "user_profile_updated parse error", e) }
            }

            socket?.on("reaction_added") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.ReactionAdded(
                            data.getString("messageId"), data.getString("userId"),
                            data.getString("emoji"), data.optString("userName", "")
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "reaction_added parse error", e) }
            }

            socket?.on("reaction_removed") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.ReactionRemoved(
                            data.getString("messageId"), data.getString("userId"), data.getString("emoji")
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "reaction_removed parse error", e) }
            }

            socket?.on("messages_read") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.MessagesRead(
                            data.getString("chatId"),
                            data.optString("readBy", data.optString("userId", "")),
                            data.optString("readAt", null)?.ifEmpty { null }
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "messages_read parse error", e) }
            }

            socket?.on("message_pinned") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val chatId = data.optString("chatId", "")
                        val messageId = data.optString("messageId", "")
                        val msg = if (data.has("message") && !data.isNull("message"))
                            parseMessage(data.getJSONObject("message")) else null
                        _events.tryEmit(SocketEvent.MessagePinned(
                            chatId, messageId, msg,
                            data.optString("pinnedByName", null)?.ifEmpty { null }
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "message_pinned parse error", e) }
            }

            socket?.on("message_unpinned") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.MessageUnpinned(
                            data.optString("chatId", ""), data.optString("messageId", "")
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "message_unpinned parse error", e) }
            }

            socket?.on("user_avatar_updated") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.UserAvatarUpdated(
                            data.getString("userId"),
                            data.optString("avatar", null)?.ifEmpty { null }
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "user_avatar_updated parse error", e) }
            }

            socket?.on("chat_avatar_updated") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val chatObj = if (data.has("chat") && !data.isNull("chat"))
                            parseChat(data.getJSONObject("chat"), currentUsername) else null
                        _events.tryEmit(SocketEvent.ChatAvatarUpdated(
                            data.optString("chatId", ""),
                            data.optString("avatar", null)?.ifEmpty { null },
                            chatObj
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "chat_avatar_updated parse error", e) }
            }

            socket?.on("pinned_messages_list") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val msgs = if (data.has("messages") && !data.isNull("messages")) {
                            val arr = data.getJSONArray("messages")
                            (0 until arr.length()).map { parseMessage(arr.getJSONObject(it)) }
                        } else emptyList()
                        _events.tryEmit(SocketEvent.PinnedMessages(data.optString("chatId", ""), msgs))
                    }
                } catch (e: Exception) { Log.e(TAG, "pinned_messages_list parse error", e) }
            }

            socket?.on("chats_list") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val chats = if (data.has("chats") && !data.isNull("chats")) {
                            parseChats(data.getJSONArray("chats"), currentUsername)
                        } else emptyList()
                        _events.tryEmit(SocketEvent.ChatsList(chats))
                    }
                } catch (e: Exception) { Log.e(TAG, "chats_list parse error", e) }
            }

            socket?.on("bot_typing") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.BotTyping(
                            data.optString("chatId", ""), data.optBoolean("isTyping", false)
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "bot_typing parse error", e) }
            }

            socket?.on("user_mentioned") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.UserMentioned(
                            data.optString("chatId", ""),
                            data.optString("messageId", null)?.ifEmpty { null },
                            data.optString("senderName", ""),
                            data.optString("text", "")
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "user_mentioned parse error", e) }
            }

            socket?.on("group_event") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.GroupEvent(
                            data.optString("chatId", ""),
                            data.optString("messageId", null)?.ifEmpty { null },
                            data.optString("text", ""),
                            data.optString("timestamp", null)?.ifEmpty { null }
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "group_event parse error", e) }
            }

            onChatPayloadEvent("participant_added", SocketEvent::ParticipantAdded)
            onChatPayloadEvent("participant_left", SocketEvent::ParticipantLeft)
            onChatPayloadEvent("participant_role_changed", SocketEvent::ParticipantRoleChanged)
            onChatPayloadEvent("ownership_transferred", SocketEvent::OwnershipTransferred)
            onChatPayloadEvent("group_settings_updated", SocketEvent::GroupSettingsUpdated)

            socket?.on("removed_from_chat") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.RemovedFromChat(data.optString("chatId", "")))
                    }
                } catch (e: Exception) { Log.e(TAG, "removed_from_chat parse error", e) }
            }

            socket?.on("poll_vote") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val poll = data.optJSONObject("poll") ?: data
                        _events.tryEmit(SocketEvent.PollVote(
                            poll.optString("id", ""), poll
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "poll_vote parse error", e) }
            }

            socket?.on("upload_error") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.UploadError(
                            data.optString("error", "Ошибка загрузки файла"),
                            data.optString("code", null)?.ifEmpty { null }
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "upload_error parse error", e) }
            }

            socket?.on("pin_error") { args -> emitPinFailure(args, false) }
            socket?.on("unpin_error") { args -> emitPinFailure(args, true) }

            socket?.on("new_announcement") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val payload = data.optJSONObject("announcement") ?: data
                        _events.tryEmit(SocketEvent.NewAnnouncement(payload))
                    }
                } catch (e: Exception) { Log.e(TAG, "new_announcement parse error", e) }
            }

            socket?.on("admin_notification") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.AdminNotification(
                            data.optString("type", ""),
                            data.optString("title", ""),
                            data.optString("message", ""),
                            data.optString("requestId", null)?.ifEmpty { null }
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "admin_notification parse error", e) }
            }

            socket?.on("task_created") { args -> emitTaskChange(args, "created") }
            socket?.on("task_updated") { args -> emitTaskChange(args, "updated") }
            socket?.on("task_deleted") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.TaskChanged(
                            "deleted", data.optString("taskId", ""), null
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "task_deleted parse error", e) }
            }

            onShareEvent("shared_task_received", "received")
            onShareEvent("shared_task_accepted", "accepted")
            onShareEvent("shared_task_declined", "declined")

            socket?.on("scheduled_message_created") { args -> emitScheduled("created", args) }
            socket?.on("scheduled_message_cancelled") { args -> emitScheduled("cancelled", args) }
            socket?.on("scheduled_message_sent") { args -> emitScheduled("sent", args) }
            socket?.on("scheduled_message_failed") { args -> emitScheduled("failed", args) }

            socket?.on("call_incoming") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        val from = data.optJSONObject("from")
                        _events.tryEmit(SocketEvent.CallIncoming(
                            data.optString("callId", ""),
                            data.optString("callType", "audio"),
                            from?.optString("id", "") ?: "",
                            from?.optString("username", "") ?: ""
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "call_incoming parse error", e) }
            }

            listOf("call_accepted", "call_declined", "call_cancelled", "call_missed", "call_ended")
                .forEach { evt ->
                    socket?.on(evt) { args ->
                        try {
                            if (args.isNotEmpty()) {
                                val data = args[0] as JSONObject
                                _events.tryEmit(SocketEvent.CallEnded(
                                    data.optString("callId", ""), evt.removePrefix("call_")
                                ))
                            }
                        } catch (e: Exception) { Log.e(TAG, "$evt parse error", e) }
                    }
                }

            socket?.on("rtc_signal") { args ->
                try {
                    if (args.isNotEmpty()) {
                        val data = args[0] as JSONObject
                        _events.tryEmit(SocketEvent.RtcSignal(
                            data.optString("fromUserId", ""),
                            data.optJSONObject("payload") ?: JSONObject()
                        ))
                    }
                } catch (e: Exception) { Log.e(TAG, "rtc_signal parse error", e) }
            }

            socket?.connect()
            Log.d(TAG, "Socket connect() called")
        } catch (e: Exception) {
            Log.e(TAG, "Error creating socket", e)
            _events.tryEmit(SocketEvent.Error("Ошибка: ${e.message}"))
        }
    }

    fun disconnect() {
        socket?.off()
        socket?.disconnect()
        socket = null
        currentUserId = null
        currentUsername = null
        activeUser = null
    }

    private fun onChatPayloadEvent(name: String, wrap: (Chat?) -> SocketEvent) {
        socket?.on(name) { args ->
            try {
                if (args.isNotEmpty()) {
                    val data = args[0] as JSONObject
                    val chatJson = data.optJSONObject("chat")
                    val chat = chatJson?.let { parseChat(it, currentUsername) }
                    if (chat != null) _events.tryEmit(wrap(chat))
                    else Log.d(TAG, "$name without chat payload, chatId=${data.optString("chatId", "?")}")
                }
            } catch (e: Exception) { Log.e(TAG, "$name parse error", e) }
        }
    }

    private fun emitPinFailure(args: Array<out Any?>, unpin: Boolean) {
        try {
            if (args.isEmpty()) return
            val data = args[0]
            val text = when (data) {
                is JSONObject -> data.optString("error", "Не удалось изменить закрепление")
                else -> data?.toString().orEmpty().ifBlank { "Не удалось изменить закрепление" }
            }
            _events.tryEmit(SocketEvent.PinFailed(unpin, text))
        } catch (e: Exception) { Log.e(TAG, "pin_error parse error", e) }
    }

    private fun emitTaskChange(args: Array<out Any?>, kind: String) {
        try {
            if (args.isEmpty()) return
            val data = args[0] as JSONObject
            _events.tryEmit(SocketEvent.TaskChanged(
                kind,
                data.optString("taskId", data.optJSONObject("task")?.optString("id", "") ?: ""),
                data.optJSONObject("task")
            ))
        } catch (e: Exception) { Log.e(TAG, "task_$kind parse error", e) }
    }

    private fun onShareEvent(name: String, kind: String) {
        socket?.on(name) { args ->
            try {
                if (args.isNotEmpty()) {
                    val data = args[0] as JSONObject
                    _events.tryEmit(SocketEvent.SharedTask(
                        kind,
                        data.optString("shareId", null)?.ifEmpty { null },
                        data.optString("new_task_id", data.optString("newTaskId", null))?.ifEmpty { null }
                    ))
                }
            } catch (e: Exception) { Log.e(TAG, "$name parse error", e) }
        }
    }

    private fun emitScheduled(kind: String, args: Array<out Any?>) {
        try {
            if (args.isEmpty()) return
            val data = args[0] as JSONObject
            _events.tryEmit(SocketEvent.ScheduledMessageEvent(
                kind,
                data.optString("id", null)?.ifEmpty { null },
                data.optString("chatId", null)?.ifEmpty { null },
                data.optJSONObject("item")
            ))
        } catch (e: Exception) { Log.e(TAG, "scheduled_message_$kind parse error", e) }
    }

    fun getChats() {
        socket?.emit("get_chats")
    }

    fun unhideChat(chatId: String) {
        socket?.emit("unhide_chat", JSONObject().apply { put("chatId", chatId) })
    }

    fun reportActivity() {
        socket?.emit("user_activity")
    }

    fun wikiShare(articleId: String, articleTitle: String, targetUserId: String) {
        socket?.emit("wiki_share", JSONObject().apply {
            put("articleId", articleId)
            put("articleTitle", articleTitle)
            put("targetUserId", targetUserId)
        })
    }

    fun callInvite(targetUserId: String, callType: String, ack: (Map<String, Any?>) -> Unit) {
        socket?.emit("call_invite", JSONObject().apply {
            put("targetUserId", targetUserId)
            put("callType", callType)
        }, Ack { args ->
            val data = args.getOrNull(0) as? JSONObject
            ack(
                mapOf(
                    "ok" to (data?.optBoolean("ok", false) ?: false),
                    "callId" to data?.optString("callId", null),
                    "reason" to data?.optString("reason", null)
                )
            )
        })
    }

    fun callAccept(callId: String) = socket?.emit("call_accept", JSONObject().apply { put("callId", callId) })

    fun callDecline(callId: String) = socket?.emit("call_decline", JSONObject().apply { put("callId", callId) })

    fun callCancel(callId: String) = socket?.emit("call_cancel", JSONObject().apply { put("callId", callId) })

    fun callHangup(callId: String) = socket?.emit("call_hangup", JSONObject().apply { put("callId", callId) })

    fun rtcRelay(toUserId: String, payload: JSONObject) {
        socket?.emit("rtc_relay", JSONObject().apply {
            put("toUserId", toUserId)
            put("payload", payload)
        })
    }

    fun joinChat(chatId: String) {
        socket?.emit("join_chat", chatId)
    }

    fun sendMessage(
        chatId: String,
        text: String,
        replyTo: JSONObject? = null,
        file: JSONObject? = null,
        localId: String? = null,
        expiresAt: String? = null,
        forwardedFrom: JSONObject? = null,
        e2ee: Boolean = false,
        e2eeNonce: String? = null,
        e2eeEphemeral: JSONObject? = null
    ) {
        val payload = JSONObject().apply {
            put("chatId", chatId)
            put("senderId", currentUserId)
            put("text", text)
            if (replyTo != null) put("replyTo", replyTo)
            if (file != null) put("file", file)
            if (expiresAt != null) put("expiresAt", expiresAt)
            if (forwardedFrom != null) put("forwardedFrom", forwardedFrom)
            if (e2ee) {
                put("e2ee", true)
                if (e2eeNonce != null) put("e2ee_nonce", e2eeNonce)
                if (e2eeEphemeral != null) put("e2ee_ephemeral", e2eeEphemeral)
            }
        }
        if (localId == null) {
            socket?.emit("send_message", payload)
        } else {
            socket?.emit("send_message", payload, Ack { args ->
                try {
                    val data = args.getOrNull(0) as? JSONObject
                    val ok = data?.optBoolean("ok", false) ?: false
                    _events.tryEmit(SocketEvent.MessageAck(
                        localId, ok,
                        data?.optString("messageId", null)?.ifEmpty { null },
                        data?.optString("error", null)?.ifEmpty { null }
                    ))
                } catch (e: Exception) {
                    _events.tryEmit(SocketEvent.MessageAck(localId, false, null, e.message))
                }
            })
        }
    }

    fun getMessagesBefore(chatId: String, before: String, limit: Int = 50) {
        val payload = JSONObject().apply {
            put("chatId", chatId)
            put("before", before)
            put("limit", limit)
        }
        socket?.emit("get_messages_before", payload, Ack { args ->
            try {
                val data = args.getOrNull(0) as? JSONObject ?: return@Ack
                val msgs = if (data.has("messages") && !data.isNull("messages")) {
                    val arr = data.getJSONArray("messages")
                    (0 until arr.length()).map { parseMessage(arr.getJSONObject(it)) }
                } else emptyList()
                _events.tryEmit(SocketEvent.OlderMessages(chatId, msgs, data.optBoolean("hasMore", false)))
            } catch (e: Exception) {
                Log.e(TAG, "get_messages_before ack error", e)
                _events.tryEmit(SocketEvent.OlderMessages(chatId, emptyList(), false))
            }
        })
    }

    fun getPinnedMessages(chatId: String) {
        socket?.emit("get_pinned_messages", JSONObject().apply { put("chatId", chatId) })
    }

    fun markRead(chatId: String) {
        socket?.emit("mark_read", JSONObject().apply {
            put("chatId", chatId)
            put("userId", currentUserId)
        })
    }

    fun sendTyping(chatId: String, isTyping: Boolean) {
        socket?.emit("typing", JSONObject().apply {
            put("chatId", chatId)
            put("userId", currentUserId)
            put("isTyping", isTyping)
        })
    }

    fun createChat(participants: List<String>, type: String = "direct", name: String? = null) {
        socket?.emit("create_chat", JSONObject().apply {
            put("type", type)
            put("participants", JSONArray(participants))
            if (name != null) put("name", name)
        })
    }

    fun addReaction(messageId: String, emoji: String) {
        socket?.emit("add_reaction", JSONObject().apply {
            put("messageId", messageId)
            put("userId", currentUserId)
            put("emoji", emoji)
        })
    }

    fun removeReaction(messageId: String, emoji: String) {
        socket?.emit("remove_reaction", JSONObject().apply {
            put("messageId", messageId)
            put("userId", currentUserId)
            put("emoji", emoji)
        })
    }

    fun editMessage(messageId: String, newText: String) {
        socket?.emit("edit_message", JSONObject().apply {
            put("messageId", messageId)
            put("newText", newText)
        })
    }

    fun deleteMessage(messageId: String) {
        socket?.emit("delete_message", JSONObject().apply {
            put("messageId", messageId)
        })
    }

    fun forwardMessage(messageId: String, targetUserId: String) {
        socket?.emit("forward_message", JSONObject().apply {
            put("messageId", messageId)
            put("targetUserId", targetUserId)
        })
    }

    fun pinMessage(messageId: String) {
        socket?.emit("pin_message", JSONObject().apply {
            put("messageId", messageId)
        })
    }

    fun unpinMessage(messageId: String) {
        socket?.emit("unpin_message", JSONObject().apply {
            put("messageId", messageId)
        })
    }

    fun getUsers() {
        socket?.emit("get_users")
    }

    private fun parseUser(json: JSONObject) = User(
        id = json.getString("id"),
        username = json.getString("username"),
        email = json.optString("email", ""),
        avatar = json.optString("avatar", null)?.ifEmpty { null },
        status = json.optString("status", "offline")
    )

    private fun parseUserListUser(json: JSONObject) = User(
        id = json.getString("id"),
        username = json.getString("username"),
        avatar = json.optString("avatar", null)?.ifEmpty { null },
        email = json.optString("email", ""),
        fullName = json.optString("full_name", null)?.ifEmpty { null },
        statusText = json.optString("status_text", null)?.ifEmpty { null },
        status = json.optString("status", "offline"),
        mobilePhone = json.optString("mobile_phone", null)?.ifEmpty { null },
        workPhone = json.optString("work_phone", null)?.ifEmpty { null },
        birthDate = json.optString("birth_date", null)?.ifEmpty { null },
        about = json.optString("about", null)?.ifEmpty { null },
        lastSeen = json.optString("last_seen", null)?.ifEmpty { null },
        isAdmin = json.optBoolean("is_admin", false) || json.optInt("is_admin", 0) == 1,
        canEditWiki = json.optBoolean("can_edit_wiki", false) || json.optInt("can_edit_wiki", 0) == 1,
        canBookMeetingRoom = json.optBoolean("can_book_meeting_room", false) ||
            json.optInt("can_book_meeting_room", 0) == 1
    )

    private fun parseChat(json: JSONObject, opUsername: String? = null): Chat {
        val participants = if (json.has("participants") && !json.isNull("participants")) {
            val arr = json.getJSONArray("participants")
            (0 until arr.length()).map { arr.getString(it) }
        } else emptyList()

        val pNames = if (json.has("participantNames") && !json.isNull("participantNames")) {
            val obj = json.getJSONObject("participantNames")
            val keys = obj.keys()
            val m = mutableMapOf<String, String>()
            while (keys.hasNext()) { val k = keys.next() as String; m[k] = obj.getString(k) }
            m
        } else emptyMap()

        val details = if (json.has("participantsDetails") && !json.isNull("participantsDetails")) {
            val arr = json.getJSONArray("participantsDetails")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ChatParticipant(
                    id = o.optString("id", ""),
                    username = o.optString("username", ""),
                    avatar = o.optString("avatar", null)?.ifEmpty { null },
                    status = o.optString("status", "offline"),
                    statusText = o.optString("status_text", null)?.ifEmpty { null },
                    fullName = o.optString("full_name", null)?.ifEmpty { null },
                    lastSeen = o.optString("last_seen", null)?.ifEmpty { null },
                    role = o.optString("role", "member")
                )
            }
        } else emptyList()

        val type = json.optString("type", "direct")
        var name = json.optString("name", "")
        var avatar = json.optString("avatar", null)?.ifEmpty { null }

        var otherStatus: String? = null
        var lastSeen: String? = null

        if (type == "direct") {
            // Match the peer by id first (usernames can be blank/duplicated);
            // fall back to username comparison only when the id is unavailable.
            val meId = currentUserId
            val meName = (opUsername ?: currentUsername ?: "").trim()
            val other = details.firstOrNull { d ->
                when {
                    meId != null && d.id.isNotEmpty() -> d.id != meId
                    else -> !d.username.equals(meName, ignoreCase = true)
                } && (d.id.isNotEmpty() || d.username.isNotEmpty())
            } ?: details.firstOrNull { d ->
                // single-participant edge case: nothing to exclude
                details.size == 1
            }

            if (other != null) {
                name = other.fullName?.takeIf { it.isNotBlank() } ?: other.username
                if (avatar.isNullOrBlank()) avatar = other.avatar
                otherStatus = other.status
                lastSeen = other.lastSeen
            } else if (name.isBlank() && participants.size > 1) {
                val idx = participants.indexOfFirst { it.trim().equals(meName, ignoreCase = true) }
                name = if (idx == 0) participants[1] else participants.firstOrNull() ?: ""
            } else if (name.isBlank() && participants.size == 1) {
                name = participants.first()
            }
        }

        return Chat(
            id = json.getString("id"),
            type = type,
            name = name,
            avatar = avatar,
            lastMessage = if (json.has("lastMessage") && !json.isNull("lastMessage"))
                parseMessage(json.getJSONObject("lastMessage")) else null,
            unreadCount = json.optInt("unreadCount", 0),
            participants = participants,
            participantNames = pNames,
            participantsDetails = details,
            lastActivity = json.optString("lastActivity", null),
            createdBy = json.optString("createdBy", json.optString("created_by", null))?.ifEmpty { null },
            isOnline = otherStatus == "online",
            lastSeen = lastSeen,
            pinned = json.optBoolean("pinned", false),
            muted = json.optBoolean("muted", false),
            forceUnread = json.optBoolean("forceUnread", json.optBoolean("force_unread", false)),
            restricted = json.optBoolean("restricted", false),
            description = json.optString("description", null)?.ifEmpty { null },
            announcement = json.optString("announcement", null)?.ifEmpty { null },
            e2ee = json.optBoolean("e2ee", false)
        )
    }

    private fun parseChats(arr: JSONArray, opUsername: String? = null) =
        (0 until arr.length()).map { parseChat(arr.getJSONObject(it), opUsername) }

    private fun parseMessage(json: JSONObject): Message {
        val reactions: List<Reaction> = if (json.has("reactions") && !json.isNull("reactions")) {
            val raw = json.get("reactions")
            val list = mutableListOf<Reaction>()
            if (raw is JSONObject) {
                val keys = raw.keys()
                while (keys.hasNext()) {
                    val emoji = keys.next() as String
                    val users = raw.getJSONArray(emoji)
                    for (i in 0 until users.length()) {
                        val u = users.getJSONObject(i)
                        list.add(Reaction(u.getString("userId"), emoji, u.optString("username", "")))
                    }
                }
            } else if (raw is JSONArray) {
                for (i in 0 until raw.length()) {
                    val r = raw.getJSONObject(i)
                    list.add(Reaction(r.getString("userId"), r.getString("emoji"), r.optString("userName", "")))
                }
            }
            list
        } else emptyList()

        // Parse file field (server sends "file", not "fileData")
        val fileData: FileData? = if (json.has("file") && !json.isNull("file")) {
            val f = json.getJSONObject("file")
            FileData(
                name = f.optString("name", f.optString("filename", "")),
                url = f.optString("url", ""),
                size = f.optLong("size", 0),
                mimetype = f.optString("mimetype", f.optString("mime_type", ""))
            )
        } else null

        // Parse reply_to
        val replyTo: ReplyTo? = if (json.has("reply_to") && !json.isNull("reply_to")) {
            try {
                val r = json.getJSONObject("reply_to")
                ReplyTo(
                    messageId = r.optString("messageId", r.optString("id", "")),
                    text = r.optString("text", ""),
                    senderName = r.optString("senderName", r.optString("sender_name", ""))
                )
            } catch (e: Exception) { null }
        } else null

        // Parse forwarded_from
        val forwardedFrom: ForwardedFrom? = if (json.has("forwarded_from") && !json.isNull("forwarded_from")) {
            try {
                val f = json.getJSONObject("forwarded_from")
                ForwardedFrom(
                    senderId = f.optString("senderId", f.optString("sender_id", "")),
                    senderName = f.optString("senderName", f.optString("sender_name", "")),
                    messageId = f.optString("messageId", f.optString("id", ""))
                )
            } catch (e: Exception) { null }
        } else null

        return Message(
            id = json.optString("id", ""),
            chatId = json.optString("chatId", ""),
            senderId = json.optString("senderId", ""),
            senderName = json.optString("senderName", ""),
            senderAvatar = json.optString("senderAvatar", null)?.ifEmpty { null },
            text = json.optString("text", ""),
            fileData = fileData,
            replyTo = replyTo,
            forwardedFrom = forwardedFrom,
            timestamp = json.optString("timestamp", ""),
            readAt = json.optString("readAt", json.optString("read_at", null)),
            edited = json.optBoolean("edited", false),
            reactions = reactions,
            isPinned = json.optBoolean("isPinned", json.optBoolean("is_pinned", false)),
            isSystem = json.optBoolean("isSystem", json.optBoolean("is_system", false)),
            expiresAt = json.optString("expiresAt", json.optString("expires_at", null))?.ifEmpty { null },
            replyCount = json.optInt("replyCount", json.optInt("reply_count", 0)),
            poll = json.optJSONObject("poll")?.let { parsePoll(it) },
            buttons = parseButtons(json)
        )
    }

    private fun parsePoll(json: JSONObject): MessagePoll {
        val options = mutableListOf<PollOption>()
        val raw = json.optJSONArray("options")
        if (raw != null) {
            for (i in 0 until raw.length()) {
                when (val item = raw.get(i)) {
                    is JSONObject -> options.add(
                        PollOption(
                            index = item.optInt("index", i),
                            text = item.optString("text", ""),
                            votes = item.optInt("votes", item.optInt("count", 0))
                        )
                    )
                    is String -> options.add(PollOption(index = i, text = item))
                    else -> Unit
                }
            }
        }

        val voted = mutableListOf<Int>()
        json.optJSONArray("votedIndices")?.let { arr ->
            for (i in 0 until arr.length()) voted.add(arr.optInt(i, -1))
        }

        return MessagePoll(
            id = json.optString("id", ""),
            question = json.optString("question", ""),
            options = options,
            isAnonymous = json.optBoolean("isAnonymous", json.optBoolean("is_anonymous", false)),
            allowsMultiple = json.optBoolean("allowsMultiple", json.optBoolean("allows_multiple", false)),
            closesAt = json.optString("closesAt", json.optString("closes_at", null))?.ifEmpty { null },
            hideResultsUntilClose = json.optBoolean(
                "hideResultsUntilClose",
                json.optBoolean("hide_results_until_close", false)
            ),
            votedIndices = voted
        )
    }

    private fun parseButtons(json: JSONObject): List<BotButton> {
        val raw = json.opt("buttons") ?: return emptyList()
        return try {
            when (raw) {
                is JSONArray -> (0 until raw.length()).mapNotNull { i ->
                    val b = raw.optJSONObject(i) ?: return@mapNotNull null
                    BotButton(
                        text = b.optString("text", ""),
                        action = b.optString("action", ""),
                        payload = b.optString("payload", b.optString("data", ""))
                    )
                }
                is JSONObject -> raw.keys().asSequence().map { key ->
                    val b = raw.optJSONObject(key)
                    BotButton(
                        text = b?.optString("text", key) ?: key,
                        action = b?.optString("action", key) ?: key,
                        payload = b?.optString("payload", "") ?: ""
                    )
                }.toList()
                else -> emptyList()
            }
        } catch (e: Exception) {
            Log.e(TAG, "buttons parse error", e)
            emptyList()
        }
    }
}
