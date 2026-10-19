package com.chatursa.app.data

import android.content.Context
import android.content.SharedPreferences

object Prefs {

    private const val FILE_AUTH = "chat_ursa"
    private const val FILE_SESSION = "chat_prefs"
    private const val FILE_THEME = "chat_ursa_theme"
    private const val FILE_BIOMETRIC = "chat_ursa_biometric"
    private const val FILE_DRAFTS = "chat_drafts"

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    private fun file(name: String): SharedPreferences {
        val ctx = appContext ?: error("Prefs.init() has not been called")
        return ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
    }

    val auth: SharedPreferences get() = file(FILE_AUTH)
    val session: SharedPreferences get() = file(FILE_SESSION)
    val theme: SharedPreferences get() = file(FILE_THEME)
    val biometric: SharedPreferences get() = file(FILE_BIOMETRIC)
    val drafts: SharedPreferences get() = file(FILE_DRAFTS)

    fun userId(): String? = session.getString(KEY_USER_ID, null)

    fun fcmToken(): String? =
        session.getString(KEY_FCM_TOKEN, null) ?: auth.getString(KEY_FCM_TOKEN, null)

    fun setFcmToken(token: String) {
        session.edit().putString(KEY_FCM_TOKEN, token).apply()
        auth.edit().putString(KEY_FCM_TOKEN, token).apply()
    }

    fun clearSession() {
        session.edit().clear().apply()
        auth.edit().clear().apply()
    }

    const val KEY_USER_ID = "user_id"
    const val KEY_FCM_TOKEN = "fcm_token"
    const val KEY_USER_DATA = "user_data"
}