package com.chatursa.app.data.network

import com.chatursa.app.data.model.DeviceSession
import com.chatursa.app.data.model.E2eeGroupKeyResponse
import com.chatursa.app.data.model.E2eeMembersResponse
import com.chatursa.app.data.model.E2eePublicKeyResponse
import com.chatursa.app.data.model.E2eeStatusResponse
import com.chatursa.app.data.model.HealthResponse
import com.chatursa.app.data.model.LinkPreview
import com.chatursa.app.data.model.LoginRequest
import com.chatursa.app.data.model.LoginResponse
import com.chatursa.app.data.model.MessagesResponse
import com.chatursa.app.data.model.ProfileResponse
import com.chatursa.app.data.model.RegisterRequest
import com.chatursa.app.data.model.UserListResponse
import com.chatursa.app.data.model.VersionResponse
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Ядро API: аутентификация, профиль, устройства, превью ссылок, push, E2EE.
 * Идентификация — query/параметр `userId`: сервер не проверяет владение токеном.
 */
interface CoreApi {

    @POST("api/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("api/register")
    suspend fun register(@Body request: RegisterRequest): Response<LoginResponse>

    @GET("api/version")
    suspend fun version(): Response<VersionResponse>

    @GET("api/health")
    suspend fun health(): Response<HealthResponse>

    @GET("api/users")
    suspend fun users(): Response<Map<String, List<UserListResponse>>>

    @GET("api/csrf-token")
    suspend fun csrfToken(): Response<Map<String, String>>

    @GET("api/profile/{userId}")
    suspend fun profile(@Path("userId") userId: String): Response<ProfileResponse>

    @PUT("api/profile")
    suspend fun updateProfile(@Body body: Map<String, String?>): Response<Map<String, Any>>

    @POST("api/upload-avatar")
    suspend fun uploadAvatar(
        @Part("userId") userId: RequestBody,
        @Part avatar: MultipartBody.Part
    ): Response<Map<String, Any>>

    @POST("api/remove-avatar")
    suspend fun removeAvatar(@Body body: Map<String, String>): Response<Map<String, Any>>

    @GET("api/link-preview")
    suspend fun linkPreview(@Query("url") url: String): Response<LinkPreview>

    @GET("api/spellcheck")
    suspend fun spellcheck(
        @Query("text") text: String,
        @Query("lang") lang: String = "ru,en"
    ): Response<Map<String, Any>>

    @GET("api/sessions/{userId}")
    suspend fun sessions(@Path("userId") userId: String): Response<Map<String, List<DeviceSession>>>

    @DELETE("api/sessions/{sessionId}")
    suspend fun terminateSession(
        @Path("sessionId") sessionId: String,
        @Query("userId") userId: String
    ): Response<Map<String, Any>>

    @POST("api/push/fcm/register")
    suspend fun registerFcmToken(@Body body: Map<String, String>): Response<Map<String, Any>>

    // ── E2EE ─────────────────────────────────────────────────────────────────

    @GET("api/e2ee/key/{userId}")
    suspend fun e2eePublicKey(@Path("userId") userId: String): Response<E2eePublicKeyResponse>

    @PUT("api/e2ee/key")
    suspend fun putE2eePublicKey(@Body body: Map<String, String>): Response<Map<String, Any>>

    @GET("api/e2ee/status/{userId}")
    suspend fun e2eeStatus(@Path("userId") userId: String): Response<E2eeStatusResponse>

    @GET("api/e2ee/group-key/{chatId}")
    suspend fun e2eeGroupKey(
        @Path("chatId") chatId: String,
        @Query("userId") userId: String
    ): Response<E2eeGroupKeyResponse>

    @PUT("api/e2ee/group-key")
    suspend fun putE2eeGroupKey(@Body body: Map<String, Any>): Response<Map<String, Any>>

    @DELETE("api/e2ee/group-key/{chatId}")
    suspend fun deleteE2eeGroupKey(@Path("chatId") chatId: String): Response<Map<String, Any>>

    @GET("api/e2ee/group-key/{chatId}/members")
    suspend fun e2eeGroupMembers(@Path("chatId") chatId: String): Response<E2eeMembersResponse>
}

/** Сообщения, треды, поиск, модерация сообщений. */
interface MessagesApi {

    @GET("api/messages/{chatId}")
    suspend fun history(
        @Path("chatId") chatId: String,
        @Query("userId") userId: String,
        @Query("before") before: String? = null,
        @Query("limit") limit: Int = 50
    ): Response<MessagesResponse>

    @GET("api/messages/{chatId}/images")
    suspend fun images(
        @Path("chatId") chatId: String,
        @Query("userId") userId: String
    ): Response<Map<String, Any>>

    @GET("api/messages/{messageId}/read-by")
    suspend fun readBy(@Path("messageId") messageId: String): Response<Map<String, List<com.chatursa.app.data.model.ReadByEntry>>>

    @GET("api/thread/{messageId}")
    suspend fun thread(
        @Path("messageId") messageId: String,
        @Query("userId") userId: String
    ): Response<com.chatursa.app.data.model.ThreadResponse>

    @POST("api/messages")
    suspend fun sendRest(@Body body: Map<String, Any?>): Response<Map<String, Any>>

    @POST("api/messages/read")
    suspend fun markRead(@Body body: Map<String, String>): Response<Map<String, Any>>

    @POST("api/messages/{messageId}/forward")
    suspend fun forwardToChat(
        @Path("messageId") messageId: String,
        @Body body: Map<String, String>
    ): Response<Map<String, Any>>

    @DELETE("api/admin/messages/{messageId}")
    suspend fun deleteMessage(
        @Path("messageId") messageId: String,
        @Query("userId") userId: String,
        @Query("mode") mode: String,
        @Query("adminId") adminId: String? = null
    ): Response<Map<String, Any>>

    @GET("api/search/messages")
    suspend fun searchMessages(
        @Query("userId") userId: String,
        @Query("query") query: String,
        @Query("chatId") chatId: String? = null
    ): Response<com.chatursa.app.data.model.SearchMessagesResponse>

    @GET("api/search/files")
    suspend fun searchFiles(
        @Query("userId") userId: String,
        @Query("query") query: String
    ): Response<com.chatursa.app.data.model.FileSearchResponse>
}

/** Чаты, группы, роли, опросы. */
interface ChatsApi {

    @PUT("api/chats/{chatId}/pin")
    suspend fun pin(@Path("chatId") chatId: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @PUT("api/chats/{chatId}/mute")
    suspend fun mute(@Path("chatId") chatId: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @PUT("api/chats/{chatId}/unread")
    suspend fun markUnread(@Path("chatId") chatId: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @POST("api/chats/{chatId}/clear")
    suspend fun clear(@Path("chatId") chatId: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @POST("api/chats/{chatId}/hide")
    suspend fun hide(@Path("chatId") chatId: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @POST("api/chats/{chatId}/leave")
    suspend fun leave(@Path("chatId") chatId: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @DELETE("api/chats/{chatId}")
    suspend fun delete(@Path("chatId") chatId: String, @Query("userId") userId: String): Response<Map<String, Any>>

    @PATCH("api/chats/{chatId}")
    suspend fun rename(@Path("chatId") chatId: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @PATCH("api/chats/{chatId}/description")
    suspend fun setDescription(@Path("chatId") chatId: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @PATCH("api/chats/{chatId}/restricted")
    suspend fun setRestricted(@Path("chatId") chatId: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @PATCH("api/chats/{chatId}/announcement")
    suspend fun setAnnouncement(@Path("chatId") chatId: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @POST("api/chats/{chatId}/participants")
    suspend fun addParticipant(@Path("chatId") chatId: String, @Body body: Map<String, String>): Response<Map<String, Any>>

    @DELETE("api/chats/{chatId}/participants/{userId}")
    suspend fun removeParticipant(
        @Path("chatId") chatId: String,
        @Path("userId") targetUserId: String,
        @Query("requesterId") requesterId: String
    ): Response<Map<String, Any>>

    @POST("api/chats/{chatId}/admins")
    suspend fun promoteAdmin(@Path("chatId") chatId: String, @Body body: Map<String, String>): Response<Map<String, Any>>

    @DELETE("api/chats/{chatId}/admins/{userId}")
    suspend fun demoteAdmin(
        @Path("chatId") chatId: String,
        @Path("userId") targetUserId: String,
        @Query("requesterId") requesterId: String
    ): Response<Map<String, Any>>

    @POST("api/chats/{chatId}/transfer")
    suspend fun transferOwnership(@Path("chatId") chatId: String, @Body body: Map<String, String>): Response<Map<String, Any>>

    @Multipart
    @POST("api/upload-group-chat-avatar")
    suspend fun uploadGroupAvatar(
        @Part("chatId") chatId: RequestBody,
        @Part("userId") userId: RequestBody,
        @Part avatar: MultipartBody.Part
    ): Response<Map<String, Any>>

    // ── Опросы ───────────────────────────────────────────────────────────────

    @GET("api/chats/{chatId}/polls")
    suspend fun chatPolls(
        @Path("chatId") chatId: String,
        @Query("userId") userId: String
    ): Response<Map<String, Any>>

    @GET("api/polls/{pollId}")
    suspend fun poll(
        @Path("pollId") pollId: String,
        @Query("userId") userId: String
    ): Response<com.chatursa.app.data.model.Poll>

    @POST("api/polls")
    suspend fun createPoll(@Body body: Map<String, Any?>): Response<Map<String, Any>>

    @POST("api/polls/{pollId}/vote")
    suspend fun vote(
        @Path("pollId") pollId: String,
        @Body body: Map<String, Any>
    ): Response<Map<String, Any>>

    @POST("api/polls/{pollId}/revoke")
    suspend fun revokeVote(
        @Path("pollId") pollId: String,
        @Body body: Map<String, String>
    ): Response<Map<String, Any>>
}

/** Файлы: загрузка, аватары, скачивание. */
interface FilesApi {

    @Multipart
    @POST("upload")
    suspend fun upload(@Part file: MultipartBody.Part): Response<Map<String, Any>>

    @Multipart
    @POST("api/upload-helper-avatar")
    suspend fun uploadHelperAvatar(
        @Part("userId") userId: RequestBody,
        @Part avatar: MultipartBody.Part
    ): Response<Map<String, Any>>

    @Multipart
    @POST("api/upload-general-chat-avatar")
    suspend fun uploadGeneralChatAvatar(
        @Part("userId") userId: RequestBody,
        @Part avatar: MultipartBody.Part
    ): Response<Map<String, Any>>
}

/** Календарь: задачи, общие задачи, переговорная. */
interface CalendarApi {

    @GET("api/calendar/tasks")
    suspend fun tasks(
        @Query("userId") userId: String,
        @Query("startDate") startDate: String,
        @Query("endDate") endDate: String
    ): Response<Map<String, List<com.chatursa.app.data.model.CalendarTask>>>

    @POST("api/calendar/tasks")
    suspend fun createTask(@Body body: Map<String, Any?>): Response<Map<String, Any>>

    @PUT("api/calendar/tasks/{taskId}")
    suspend fun updateTask(@Path("taskId") taskId: String, @Body body: Map<String, Any?>): Response<Map<String, Any>>

    @DELETE("api/calendar/tasks/{taskId}")
    suspend fun deleteTask(@Path("taskId") taskId: String): Response<Map<String, Any>>

    @POST("api/calendar/tasks/{taskId}/share")
    suspend fun shareTask(@Path("taskId") taskId: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @GET("api/calendar/tasks/shared/received")
    suspend fun receivedShares(@Query("userId") userId: String): Response<Map<String, Any>>

    @GET("api/calendar/tasks/shared/sent")
    suspend fun sentShares(@Query("userId") userId: String): Response<Map<String, Any>>

    @POST("api/calendar/tasks/shared/{shareId}/accept")
    suspend fun acceptShare(@Path("shareId") shareId: String, @Body body: Map<String, String>): Response<Map<String, Any>>

    @POST("api/calendar/tasks/shared/{shareId}/decline")
    suspend fun declineShare(@Path("shareId") shareId: String, @Body body: Map<String, String>): Response<Map<String, Any>>

    @GET("api/meeting-room/bookings")
    suspend fun bookings(
        @Query("startDate") startDate: String,
        @Query("endDate") endDate: String
    ): Response<Map<String, Any>>

    @POST("api/meeting-room/bookings")
    suspend fun createBooking(@Body body: Map<String, Any?>): Response<Map<String, Any>>

    @PUT("api/meeting-room/bookings/{id}")
    suspend fun updateBooking(@Path("id") id: String, @Body body: Map<String, Any?>): Response<Map<String, Any>>

    @DELETE("api/meeting-room/bookings/{id}")
    suspend fun deleteBooking(
        @Path("id") id: String,
        @Query("adminId") adminId: String
    ): Response<Map<String, Any>>
}

/** База знаний. */
interface WikiApi {

    @GET("api/wiki/categories")
    suspend fun categories(): Response<Map<String, List<com.chatursa.app.data.model.WikiCategory>>>

    @POST("api/wiki/categories")
    suspend fun createCategory(@Body body: Map<String, Any?>): Response<Map<String, Any>>

    @PUT("api/wiki/categories/{id}")
    suspend fun updateCategory(@Path("id") id: String, @Body body: Map<String, Any?>): Response<Map<String, Any>>

    @DELETE("api/wiki/categories/{id}")
    suspend fun deleteCategory(@Path("id") id: String): Response<Map<String, Any>>

    @GET("api/wiki/categories/{id}/editors")
    suspend fun categoryEditors(@Path("id") id: String): Response<Map<String, List<String>>>

    @PUT("api/wiki/categories/{id}/editors")
    suspend fun setCategoryEditors(@Path("id") id: String, @Body body: Map<String, Any>): Response<Map<String, Any>>

    @GET("api/wiki/articles")
    suspend fun articles(
        @Query("userId") userId: String,
        @Query("categoryId") categoryId: String? = null
    ): Response<Map<String, List<com.chatursa.app.data.model.WikiArticle>>>

    @GET("api/wiki/articles/{id}")
    suspend fun article(
        @Path("id") id: String,
        @Query("userId") userId: String
    ): Response<com.chatursa.app.data.model.WikiArticle>

    @POST("api/wiki/articles")
    suspend fun createArticle(@Body body: Map<String, Any?>): Response<Map<String, Any>>

    @PUT("api/wiki/articles/{id}")
    suspend fun updateArticle(@Path("id") id: String, @Body body: Map<String, Any?>): Response<Map<String, Any>>

    @DELETE("api/wiki/articles/{id}")
    suspend fun deleteArticle(@Path("id") id: String, @Body body: Map<String, String>): Response<Map<String, Any>>

    @GET("api/wiki/articles/{id}/files")
    suspend fun articleFiles(@Path("id") id: String): Response<Map<String, List<com.chatursa.app.data.model.WikiArticleFile>>>

    @Multipart
    @POST("api/wiki/articles/{id}/files")
    suspend fun uploadArticleFile(
        @Path("id") id: String,
        @Part("userId") userId: RequestBody,
        @Part file: MultipartBody.Part
    ): Response<Map<String, Any>>

    @DELETE("api/wiki/articles/{id}/files/{fileId}")
    suspend fun deleteArticleFile(
        @Path("id") id: String,
        @Path("fileId") fileId: String,
        @Body body: Map<String, String>
    ): Response<Map<String, Any>>

    @GET("api/wiki/search")
    suspend fun searchWiki(
        @Query("userId") userId: String,
        @Query("q") query: String,
        @Query("limit") limit: Int = 10
    ): Response<Map<String, List<com.chatursa.app.data.model.WikiArticle>>>
}

/** Админ-панель. */
interface AdminApi {

    @GET("api/admin/check")
    suspend fun check(@Query("userId") userId: String): Response<Map<String, Boolean>>

    @GET("api/admin/stats")
    suspend fun stats(@Query("userId") userId: String): Response<com.chatursa.app.data.model.AdminStats>

    @GET("api/admin/messages-daily")
    suspend fun messagesDaily(
        @Query("userId") userId: String,
        @Query("days") days: Int = 7
    ): Response<Map<String, List<com.chatursa.app.data.model.DailyMessageStat>>>

    @GET("api/admin/users")
    suspend fun adminUsers(@Query("userId") userId: String): Response<Map<String, Any>>

    @POST("api/admin/users")
    suspend fun createUser(@Body body: Map<String, Any>): Response<Map<String, Any>>

    @PUT("api/admin/users/{userId}")
    suspend fun updateUser(
        @Path("userId") userId: String,
        @Query("adminId") adminId: String,
        @Body body: Map<String, Any?>
    ): Response<Map<String, Any>>

    @DELETE("api/admin/users/{userId}")
    suspend fun deleteUser(
        @Path("userId") userId: String,
        @Query("adminId") adminId: String
    ): Response<Map<String, Any>>

    @PUT("api/admin/users/{userId}/status")
    suspend fun setUserStatus(
        @Path("userId") userId: String,
        @Query("adminId") adminId: String,
        @Body body: Map<String, String>
    ): Response<Map<String, Any>>

    @PUT("api/admin/users/{userId}/rights")
    suspend fun setRights(
        @Path("userId") userId: String,
        @Query("adminId") adminId: String,
        @Body body: Map<String, Any>
    ): Response<Map<String, Any>>

    @PUT("api/admin/users/{userId}/meeting-room-rights")
    suspend fun setMeetingRoomRights(
        @Path("userId") userId: String,
        @Query("adminId") adminId: String,
        @Body body: Map<String, Any>
    ): Response<Map<String, Any>>

    @PUT("api/admin/users/{userId}/wiki-rights")
    suspend fun setWikiRights(
        @Path("userId") userId: String,
        @Query("adminId") adminId: String,
        @Body body: Map<String, Any>
    ): Response<Map<String, Any>>

    @PUT("api/admin/users/{userId}/reset-password")
    suspend fun resetPassword(
        @Path("userId") userId: String,
        @Query("adminId") adminId: String,
        @Body body: Map<String, String>
    ): Response<Map<String, Any>>

    @POST("api/admin/2fa/generate")
    suspend fun generate2fa(@Body body: Map<String, String>): Response<Map<String, String>>

    @POST("api/admin/2fa/verify")
    suspend fun verify2fa(@Body body: Map<String, String>): Response<Map<String, Any>>

    @POST("api/admin/2fa/disable")
    suspend fun disable2fa(@Body body: Map<String, String>): Response<Map<String, Any>>

    @GET("api/admin/sessions")
    suspend fun adminSessions(@Query("userId") userId: String): Response<Map<String, Any>>

    @DELETE("api/admin/sessions/{sessionId}")
    suspend fun terminateAdminSession(
        @Path("sessionId") sessionId: String,
        @Query("adminId") adminId: String
    ): Response<Map<String, Any>>

    @GET("api/admin/files")
    suspend fun adminFiles(@Query("userId") userId: String): Response<Map<String, List<com.chatursa.app.data.model.UploadedFile>>>

    @DELETE("api/admin/files/{fileId}")
    suspend fun deleteFile(
        @Path("fileId") fileId: String,
        @Query("adminId") adminId: String
    ): Response<Map<String, Any>>

    @GET("api/admin/security-logs")
    suspend fun securityLogs(@Query("userId") userId: String): Response<Map<String, List<com.chatursa.app.data.model.SecurityLog>>>

    @GET("api/admin/support-requests")
    suspend fun supportRequests(
        @Query("userId") userId: String,
        @Query("status") status: String? = null
    ): Response<Map<String, List<com.chatursa.app.data.model.SupportRequest>>>

    @POST("api/admin/support-requests/{id}/close")
    suspend fun closeSupportRequest(
        @Path("id") id: String,
        @Body body: Map<String, String>
    ): Response<Map<String, Any>>
}

/** Объявления, HR, отложенные сообщения, звонки, бот. */
interface MiscApi {

    @GET("api/announcements")
    suspend fun announcements(@Query("userId") userId: String): Response<Map<String, Any>>

    @POST("api/announcements")
    suspend fun createAnnouncement(@Body body: Map<String, Any?>): Response<Map<String, Any>>

    @POST("api/announcements/{id}/read")
    suspend fun markAnnouncementRead(@Path("id") id: String, @Body body: Map<String, String>): Response<Map<String, Any>>

    @GET("api/hr/requests")
    suspend fun hrRequests(@Query("userId") userId: String): Response<Map<String, Any>>

    @GET("api/hr/requests/pending")
    suspend fun hrPending(@Query("userId") userId: String): Response<Map<String, Any>>

    @POST("api/hr/requests")
    suspend fun createHrRequest(@Body body: Map<String, Any?>): Response<Map<String, Any>>

    @POST("api/hr/requests/{id}/approve")
    suspend fun approveHrRequest(
        @Path("id") id: String,
        @Body body: Map<String, String>
    ): Response<Map<String, Any>>

    @GET("api/scheduled-messages")
    suspend fun scheduledMessages(
        @Query("userId") userId: String,
        @Query("chatId") chatId: String? = null
    ): Response<Map<String, List<com.chatursa.app.data.model.ScheduledMessage>>>

    @POST("api/scheduled-messages")
    suspend fun createScheduled(@Body body: Map<String, Any?>): Response<Map<String, Any>>

    @DELETE("api/scheduled-messages/{id}")
    suspend fun cancelScheduled(
        @Path("id") id: String,
        @Query("userId") userId: String
    ): Response<Map<String, Any>>

    @GET("api/calls/history/{userId}")
    suspend fun callHistory(
        @Path("userId") userId: String,
        @Query("limit") limit: Int = 50
    ): Response<Map<String, List<com.chatursa.app.data.model.CallHistoryEntry>>>

    @GET("api/bot/settings")
    suspend fun botSettings(): Response<Map<String, com.chatursa.app.data.model.BotSettings>>

    @POST("api/bot/settings")
    suspend fun setBotSettings(@Body body: Map<String, Any>): Response<Map<String, Any>>

    @GET("api/bot/analytics")
    suspend fun botAnalytics(@Query("userId") userId: String): Response<Map<String, Any>>

    @POST("api/bot/analytics/reset")
    suspend fun resetBotAnalytics(@Body body: Map<String, String>): Response<Map<String, Any>>

    @GET("api/bot/broadcast/recipients")
    suspend fun broadcastRecipients(@Query("userId") userId: String): Response<Map<String, Any>>

    @POST("api/bot/broadcast")
    suspend fun broadcast(@Body body: Map<String, Any?>): Response<Map<String, Any>>

    @GET("api/bot/today/{userId}")
    suspend fun botToday(@Path("userId") userId: String): Response<Map<String, Any>>

    @GET("api/bot/stats/{userId}")
    suspend fun botStats(@Path("userId") userId: String): Response<Map<String, Any>>
}