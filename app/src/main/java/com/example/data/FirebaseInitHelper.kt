package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

sealed interface FirebaseStartupState {
    data object Ready : FirebaseStartupState
    data class Unavailable(val reason: String) : FirebaseStartupState
}

object FirebaseInitHelper {
    fun ensureInitialized(context: Context): FirebaseStartupState =
        FirebaseProvider.ensureInitialized(context)
}
