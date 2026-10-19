package com.chatursa.app

import android.app.Application
import com.chatursa.app.data.Prefs
import com.chatursa.app.data.repository.ChatRepository

object AppGraph {

    @Volatile
    private var repo: ChatRepository? = null

    fun init(app: Application) {
        Prefs.init(app)
        if (repo == null) {
            synchronized(this) {
                if (repo == null) repo = ChatRepository(app)
            }
        }
    }

    val chats: ChatRepository
        get() = repo ?: error("AppGraph.init() has not been called")
}