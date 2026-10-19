package com.chatursa.app.data.network

import android.util.Log

class ChatActionsRepository {

    private val api get() = RetrofitClient.chatsApi

    suspend fun setPinned(chatId: String, userId: String, pinned: Boolean): Boolean =
        run(chatId) { api.pin(chatId, mapOf("userId" to userId, "pinned" to pinned)).isSuccessful }

    suspend fun setMuted(chatId: String, userId: String, muted: Boolean): Boolean =
        run(chatId) { api.mute(chatId, mapOf("userId" to userId, "muted" to muted)).isSuccessful }

    suspend fun setUnread(chatId: String, userId: String, forceUnread: Boolean): Boolean =
        run(chatId) { api.markUnread(chatId, mapOf("userId" to userId, "forceUnread" to forceUnread)).isSuccessful }

    suspend fun clear(chatId: String, userId: String): Boolean =
        run(chatId) { api.clear(chatId, mapOf("userId" to userId)).isSuccessful }

    suspend fun hide(chatId: String, userId: String): Boolean =
        run(chatId) { api.hide(chatId, mapOf("userId" to userId)).isSuccessful }

    suspend fun delete(chatId: String, userId: String): Boolean =
        run(chatId) { api.delete(chatId, userId).isSuccessful }

    suspend fun leave(chatId: String, userId: String): Boolean =
        run(chatId) { api.leave(chatId, mapOf("userId" to userId)).isSuccessful }

    suspend fun rename(chatId: String, requesterId: String, name: String): Boolean =
        run(chatId) { api.rename(chatId, mapOf("requesterId" to requesterId, "name" to name)).isSuccessful }

    suspend fun setDescription(chatId: String, requesterId: String, description: String): Boolean =
        run(chatId) {
            api.setDescription(chatId, mapOf("requesterId" to requesterId, "description" to description)).isSuccessful
        }

    suspend fun setRestricted(chatId: String, requesterId: String, restricted: Boolean): Boolean =
        run(chatId) {
            api.setRestricted(chatId, mapOf("requesterId" to requesterId, "restricted" to restricted)).isSuccessful
        }

    suspend fun setAnnouncement(chatId: String, requesterId: String, announcement: String): Boolean =
        run(chatId) {
            api.setAnnouncement(chatId, mapOf("requesterId" to requesterId, "announcement" to announcement)).isSuccessful
        }

    suspend fun addParticipant(chatId: String, requesterId: String, targetUserId: String): Boolean =
        run(chatId) {
            api.addParticipant(chatId, mapOf("requesterId" to requesterId, "userId" to targetUserId)).isSuccessful
        }

    suspend fun removeParticipant(chatId: String, requesterId: String, targetUserId: String): Boolean =
        run(chatId) { api.removeParticipant(chatId, targetUserId, requesterId).isSuccessful }

    suspend fun promoteAdmin(chatId: String, requesterId: String, targetUserId: String): Boolean =
        run(chatId) {
            api.promoteAdmin(chatId, mapOf("requesterId" to requesterId, "targetUserId" to targetUserId)).isSuccessful
        }

    suspend fun demoteAdmin(chatId: String, requesterId: String, targetUserId: String): Boolean =
        run(chatId) { api.demoteAdmin(chatId, targetUserId, requesterId).isSuccessful }

    suspend fun transferOwnership(chatId: String, requesterId: String, targetUserId: String): Boolean =
        run(chatId) {
            api.transferOwnership(chatId, mapOf("requesterId" to requesterId, "targetUserId" to targetUserId)).isSuccessful
        }

    private inline fun run(chatId: String, block: () -> Boolean): Boolean =
        try {
            block()
        } catch (e: Exception) {
            Log.e("ChatActions", "Action failed for chat $chatId", e)
            false
        }
}