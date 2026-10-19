package com.chatursa.app.data.notification

import android.app.Activity
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.AsyncTask
import com.chatursa.app.AppConfig
import com.chatursa.app.data.Prefs
import com.chatursa.app.data.model.User
import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_MARK_READ = "com.chatursa.app.MARK_READ"
        const val ACTION_REPLY = "com.chatursa.app.REPLY"
        const val EXTRA_CHAT_ID = "chatId"
        const val EXTRA_MESSAGE_ID = "messageId"
        const val EXTRA_SENDER_ID = "senderId"
        const val KEY_REPLY_TEXT = "reply_text"
        private const val TAG = "NotificationActionReceiver"

        private fun currentUser(): User? {
            val json = Prefs.auth.getString(Prefs.KEY_USER_DATA, null) ?: return null
            return try {
                Gson().fromJson(json, User::class.java)
            } catch (e: Exception) {
                null
            }
        }

        private fun httpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

        private fun fetchCsrfToken(): String {
            return try {
                val url = java.net.URL("${AppConfig.SERVER_URL}/api/csrf-token")
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                JSONObject(conn.inputStream.bufferedReader().readText()).optString("csrfToken", TAG)
            } catch (e: Exception) {
                android.util.Log.e(TAG, "CSRF token fetch failed", e)
                TAG
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val chatId = intent.getStringExtra(EXTRA_CHAT_ID)

        if (chatId == null) return

        when (action) {
            ACTION_MARK_READ -> {
                resultCode = Activity.RESULT_OK
                MarkReadTask(chatId, goAsync()).execute()
            }
            ACTION_REPLY -> {
                val results = RemoteInput.getResultsFromIntent(intent)
                val replyText = results?.getString(KEY_REPLY_TEXT)
                if (replyText.isNullOrBlank()) return

                resultCode = Activity.RESULT_OK
                ReplyTask(chatId, replyText, goAsync()).execute()
            }
        }
    }

    private fun currentUser(): User? {
        val json = Prefs.auth.getString(Prefs.KEY_USER_DATA, null) ?: return null
        return try {
            Gson().fromJson(json, User::class.java)
        } catch (e: Exception) {
            null
        }
    }

    private class MarkReadTask(
        private val chatId: String,
        private val pendingResult: PendingResult
    ) : AsyncTask<Void, Void, Void>() {
        override fun doInBackground(vararg params: Void?): Void? {
            try {
                val user = currentUser() ?: return null.also { pendingResult.finish() }

                val json = JSONObject().apply {
                    put("chatId", chatId)
                    put("userId", user.id)
                }

                val body = json.toString().toRequestBody("application/json".toMediaType())
                val request = Request.Builder()
                    .url("${AppConfig.SERVER_URL}/api/messages/read")
                    .header("X-CSRF-Token", fetchCsrfToken())
                    .post(body)
                    .build()

                httpClient().newCall(request).execute()
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Mark read failed", e)
            }
            pendingResult.finish()
            return null
        }
    }

    private class ReplyTask(
        private val chatId: String,
        private val replyText: String,
        private val pendingResult: PendingResult
    ) : AsyncTask<Void, Void, Void>() {
        override fun doInBackground(vararg params: Void?): Void? {
            try {
                val user = currentUser() ?: return null.also { pendingResult.finish() }

                val json = JSONObject().apply {
                    put("chatId", chatId)
                    put("senderId", user.id)
                    put("text", replyText)
                }

                val body = json.toString().toRequestBody("application/json".toMediaType())
                val request = Request.Builder()
                    .url("${AppConfig.SERVER_URL}/api/messages")
                    // Без заголовка бэкенд отвечает 403 и быстрый ответ молча теряется.
                    .header("X-CSRF-Token", fetchCsrfToken())
                    .post(body)
                    .build()

                httpClient().newCall(request).execute()
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Reply failed", e)
            }
            pendingResult.finish()
            return null
        }
    }
}
