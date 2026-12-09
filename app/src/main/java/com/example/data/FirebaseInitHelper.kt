package com.example.data

import android.content.Context

sealed interface FirebaseStartupState {
    data object Ready : FirebaseStartupState
    data class Unavailable(val reason: String) : FirebaseStartupState
}

object FirebaseInitHelper {
    fun ensureInitialized(context: Context): FirebaseStartupState =
        FirebaseProvider.ensureInitialized(context)
}
