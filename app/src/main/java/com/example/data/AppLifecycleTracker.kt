package com.example.data

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner

/**
 * Process-wide foreground/background & active-chat tracker backed by [ProcessLifecycleOwner].
 *
 * Prevents false foreground suppression when the user switches to another app or locks the screen:
 * - `onStart` -> [isAppInForeground] = true
 * - `onStop`  -> [isAppInForeground] = false AND clears [activeChatId] = null immediately
 */
object AppLifecycleTracker : DefaultLifecycleObserver {

    @Volatile
    private var initialized: Boolean = false

    @Volatile
    var isAppInForeground: Boolean = false
        private set

    @Volatile
    var activeChatId: String? = null
        private set

    @Synchronized
    fun init() {
        if (initialized) return
        initialized = true
        runCatching {
            ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        }
    }

    fun setActiveChat(chatId: String?) {
        activeChatId = chatId?.trim()?.takeIf { it.isNotBlank() }
    }

    fun isViewingChatInForeground(chatId: String?): Boolean {
        val clean = chatId?.trim().orEmpty()
        return clean.isNotBlank() && (
            (isAppInForeground && activeChatId == clean) ||
                ActiveChatTracker.isViewingChatInForeground(clean)
            )
    }

    override fun onStart(owner: LifecycleOwner) {
        isAppInForeground = true
        AppNotificationManager.setAppInForeground(true)
    }

    override fun onStop(owner: LifecycleOwner) {
        isAppInForeground = false
        activeChatId = null
        ActiveChatTracker.onAppBackgrounded()
        AppNotificationManager.setAppInForeground(false)
        AppNotificationManager.setCurrentlyOpenChat(null)
        ChatLockManager.clearSessionUnlocks()
    }
}
