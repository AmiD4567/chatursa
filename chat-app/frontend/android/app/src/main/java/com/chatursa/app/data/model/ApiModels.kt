package com.chatursa.app.data.model

import com.google.gson.annotations.SerializedName

data class LoginRequest(
    val email: String,
    val password: String,
    @SerializedName("totpCode") val totpCode: String? = null
)

data class RegisterRequest(
    val username: String,
    val email: String,
    val password: String,
    @SerializedName("confirmPassword") val confirmPassword: String,
    @SerializedName("birthDate") val birthDate: String
)

data class LoginResponse(
    val user: User? = null,
    val error: String? = null,
    @SerializedName("require2FA") val require2FA: Boolean = false,
    @SerializedName("userId") val userId: String? = null
)

data class ProfileResponse(
    val id: String = "",
    val username: String = "",
    val email: String = "",
    val avatar: String? = null,
    @SerializedName("full_name") val fullName: String? = null,
    @SerializedName("status_text") val statusText: String? = null,
    @SerializedName("is_admin") val isAdmin: Boolean = false,
    @SerializedName("can_edit_wiki") val canEditWiki: Boolean = false,
    @SerializedName("can_book_meeting_room") val canBookMeetingRoom: Boolean = false,
    @SerializedName("mobile_phone") val mobilePhone: String? = null,
    @SerializedName("work_phone") val workPhone: String? = null,
    @SerializedName("birth_date") val birthDate: String? = null,
    val about: String? = null,
    val status: String = "offline"
)

data class UserListResponse(
    val id: String = "",
    val username: String = "",
    val avatar: String? = null
)

data class MessagesResponse(
    val messages: List<Message> = emptyList(),
    @SerializedName("hasMore") val hasMore: Boolean = false
)

data class HealthResponse(
    val status: String = "",
    val uptime: Double = 0.0,
    @SerializedName("usersOnline") val usersOnline: Int = 0
)

data class LinkPreview(
    val success: Boolean = false,
    val title: String = "",
    val description: String? = null,
    val image: String? = null,
    val url: String = ""
)

data class ApiError(
    val error: String? = null,
    val message: String? = null
)

// ── Сессии устройств ────────────────────────────────────────────────────────

data class DeviceSession(
    val id: String = "",
    @SerializedName("device_name") val deviceName: String? = null,
    @SerializedName("ip_address") val ipAddress: String? = null,
    @SerializedName("login_time") val loginTime: String? = null,
    @SerializedName("last_seen") val lastSeen: String? = null,
    @SerializedName("socket_count") val socketCount: Int = 0,
    @SerializedName("is_current") val isCurrent: Boolean = false,
    val browser: String? = null,
    @SerializedName("lastActivity") val lastActivity: String? = null
)

// ── Календарь ───────────────────────────────────────────────────────────────

data class CalendarTask(
    val id: String = "",
    val user_id: String = "",
    val title: String = "",
    val description: String? = null,
    val task_date: String = "",
    val task_time: String? = null,
    val task_end_time: String? = null,
    val color: String? = null,
    val reminder_time: String? = null,
    val kind: String = "task",
    val source_chat_id: String? = null,
    val source_message_id: String? = null,
    val source_message_preview: String? = null,
    val created_at: String? = null
)

data class TaskShare(
    val id: String = "",
    val task_id: String = "",
    val from_user_id: String = "",
    val to_user_id: String = "",
    val status: String = "pending",
    val task_date: String? = null,
    val task_time: String? = null,
    val color: String? = null,
    val created_at: String? = null
)

data class MeetingBooking(
    val id: String = "",
    val title: String = "",
    val description: String? = null,
    val meeting_date: String = "",
    val start_time: String = "",
    val end_time: String = "",
    val organizer_id: String = "",
    @SerializedName("organizer_name") val organizerName: String? = null,
    @SerializedName("reminder_minutes") val reminderMinutes: Int? = null,
    val participants_list: List<BookingParticipant>? = null
)

data class BookingParticipant(
    val user_id: String = "",
    val username: String = ""
)

// ── База знаний ─────────────────────────────────────────────────────────────

data class WikiCategory(
    val id: String = "",
    val name: String = "",
    val description: String? = null,
    @SerializedName("parent_id") val parentId: String? = null,
    @SerializedName("sort_order") val sortOrder: Int = 0,
    val editors: List<WikiEditor>? = null
)

data class WikiEditor(
    val user_id: String = "",
    val username: String? = null
)

data class WikiArticle(
    val id: String = "",
    @SerializedName("category_id") val categoryId: String? = null,
    val title: String = "",
    val content: String? = null,
    @SerializedName("created_by") val createdBy: String? = null,
    @SerializedName("updated_by") val updatedBy: String? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null,
    val views: Int = 0,
    @SerializedName("access_level") val accessLevel: String = "public",
    @SerializedName("allowed_users") val allowedUsers: List<String>? = null
)

data class WikiArticleFile(
    val id: String = "",
    @SerializedName("file_name") val fileName: String = "",
    @SerializedName("file_size") val fileSize: Long = 0,
    @SerializedName("mime_type") val mimeType: String? = null,
    @SerializedName("created_at") val createdAt: String? = null
)

// ── Объявления ──────────────────────────────────────────────────────────────

data class Announcement(
    val id: String = "",
    val title: String = "",
    val content: String = "",
    @SerializedName("created_by") val createdBy: String? = null,
    @SerializedName("creator_name") val creatorName: String? = null,
    val priority: String = "normal",
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("readCount") val readCount: Int = 0,
    @SerializedName("isRead") val isRead: Boolean = false
)

// ── HR ──────────────────────────────────────────────────────────────────────

data class HrRequest(
    val id: String = "",
    val user_id: String = "",
    val username: String? = null,
    val type: String = "vacation",
    val start_date: String = "",
    val end_date: String = "",
    val reason: String? = null,
    val status: String = "pending",
    @SerializedName("created_at") val createdAt: String? = null
)

// ── Опросы ──────────────────────────────────────────────────────────────

data class PollOption(
    val index: Int = 0,
    val text: String = "",
    val votes: Int = 0
)

data class Poll(
    val id: String = "",
    @SerializedName("chat_id") val chatId: String = "",
    @SerializedName("creator_id") val creatorId: String = "",
    val question: String = "",
    val options: List<PollOption> = emptyList(),
    @SerializedName("is_anonymous") val isAnonymous: Boolean = false,
    @SerializedName("allows_multiple") val allowsMultiple: Boolean = false,
    @SerializedName("closes_at") val closesAt: String? = null,
    @SerializedName("hide_results_until_close") val hideResultsUntilClose: Boolean = false,
    @SerializedName("votedIndices") val votedIndices: List<Int> = emptyList(),
    @SerializedName("total_votes") val totalVotes: Int = 0
)

// ── Админка ─────────────────────────────────────────────────────────────────

data class AdminStats(
    val users: Int = 0,
    val messages: Int = 0,
    val files: Int = 0,
    val online: Int = 0,
    @SerializedName("uploadsSize") val uploadsSize: Long = 0,
    @SerializedName("serverVersion") val serverVersion: String? = null
)

data class DailyMessageStat(
    val date: String = "",
    val count: Int = 0
)

data class AdminUser(
    val id: String = "",
    val username: String = "",
    val email: String = "",
    val avatar: String? = null,
    @SerializedName("full_name") val fullName: String? = null,
    @SerializedName("is_admin") val isAdmin: Boolean = false,
    @SerializedName("can_edit_wiki") val canEditWiki: Boolean = false,
    @SerializedName("can_book_meeting_room") val canBookMeetingRoom: Boolean = false,
    @SerializedName("status") val status: String = "offline",
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("host") val host: String? = null,
    @SerializedName("sessions_count") val sessionsCount: Int = 0
)

data class SecurityLog(
    val id: String = "",
    @SerializedName("event_type") val eventType: String = "",
    val event: String? = null,
    @SerializedName("user_id") val userId: String? = null,
    val username: String? = null,
    @SerializedName("ip_address") val ipAddress: String? = null,
    val status: String? = null,
    val timestamp: String? = null
)

data class UploadedFile(
    val id: String = "",
    @SerializedName("file_name") val fileName: String = "",
    @SerializedName("file_path") val filePath: String = "",
    @SerializedName("file_size") val fileSize: Long = 0,
    @SerializedName("mime_type") val mimeType: String? = null,
    @SerializedName("uploaded_at") val uploadedAt: String? = null,
    val username: String? = null
)

data class SupportRequest(
    val id: String = "",
    val user_id: String = "",
    val username: String? = null,
    val problem: String = "",
    val status: String = "open",
    @SerializedName("created_at") val createdAt: String? = null
)

// ── Отложенные сообщения ───────────────────────────────────────────────────

data class ScheduledMessage(
    val id: String = "",
    @SerializedName("chat_id") val chatId: String = "",
    val preview: String = "",
    @SerializedName("scheduledAt") val scheduledAt: String = "",
    @SerializedName("scheduledAtMs") val scheduledAtMs: Long = 0,
    val status: String = "pending"
)

// ── Поиск ───────────────────────────────────────────────────────────────────

data class SearchMessagesResponse(
    val messages: List<Message> = emptyList(),
    val total: Int = 0,
    val truncated: Boolean = false
)

data class ChatFileSearchItem(
    val messageId: String = "",
    val chatId: String = "",
    val filename: String = "",
    val url: String = "",
    val size: Long = 0,
    val mimetype: String = "",
    val senderName: String? = null,
    val timestamp: String? = null
)

data class FileSearchResponse(
    val chatFiles: List<ChatFileSearchItem> = emptyList(),
    val wikiFiles: List<ChatFileSearchItem> = emptyList()
)

data class ReadByEntry(
    @SerializedName("user_id") val userId: String = "",
    val username: String = "",
    val avatar: String? = null,
    @SerializedName("read_at") val readAt: String? = null
)

data class ThreadResponse(
    val original: Message? = null,
    val replies: List<Message> = emptyList()
)

// ── E2EE ───────────────────────────────────────────────────────────────────

data class E2eePublicKeyResponse(
    @SerializedName("publicKey") val publicKey: String? = null
)

data class E2eeGroupKeyResponse(
    @SerializedName("encryptedKey") val encryptedKey: String? = null
)

data class E2eeStatusResponse(
    @SerializedName("hasKey") val hasKey: Boolean = false
)

data class E2eeMembersResponse(
    val members: List<String> = emptyList()
)

// ── Звонки ──────────────────────────────────────────────────────────────────

data class CallHistoryEntry(
    val id: String = "",
    val type: String = "audio",
    val partner_id: String = "",
    val partner_username: String? = null,
    val status: String = "ended",
    val outgoing: Boolean = false,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("answered_at") val answeredAt: String? = null,
    @SerializedName("ended_at") val endedAt: String? = null
)

// ── Бот ────────────────────────────────────────────────────────────────────

data class BotSettings(
    @SerializedName("wiki_search_enabled") val wikiSearchEnabled: Boolean = false,
    @SerializedName("file_search_enabled") val fileSearchEnabled: Boolean = false,
    @SerializedName("task_creation_enabled") val taskCreationEnabled: Boolean = false,
    @SerializedName("booking_enabled") val bookingEnabled: Boolean = false,
    @SerializedName("poll_creation_enabled") val pollCreationEnabled: Boolean = false,
    @SerializedName("support_enabled") val supportEnabled: Boolean = false,
    @SerializedName("birthday_notifications_enabled") val birthdayNotificationsEnabled: Boolean = false,
    @SerializedName("daily_thought_notifications_enabled") val dailyThoughtNotificationsEnabled: Boolean = false
)

// ── Обновления / версии ─────────────────────────────────────────────────────

data class VersionResponse(
    val version: String? = null
)