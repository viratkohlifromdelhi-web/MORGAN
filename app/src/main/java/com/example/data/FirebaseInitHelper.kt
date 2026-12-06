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
    private const val TAG = "FirebaseInitHelper"
    private const val PLACEHOLDER_PROJECT_ID = "remixed-project-id"

    fun ensureInitialized(context: Context): FirebaseStartupState {
        val appContext = context.applicationContext
        return try {
            val existing = FirebaseApp.getApps(appContext)
            if (existing.isNotEmpty()) {
                val projectId = existing.first().options.projectId.orEmpty()
                if (projectId == PLACEHOLDER_PROJECT_ID) {
                    return FirebaseStartupState.Unavailable(
                        "Placeholder Firebase configuration detected (project_id = $PLACEHOLDER_PROJECT_ID)."
                    )
                }
                return FirebaseStartupState.Ready
            }

            // Try standard Firebase auto-init from google-services.json generated resources
            val defaultApp = FirebaseApp.initializeApp(appContext)
            if (defaultApp != null) {
                val projectId = defaultApp.options.projectId.orEmpty()
                if (projectId == PLACEHOLDER_PROJECT_ID) {
                    return FirebaseStartupState.Unavailable(
                        "Placeholder Firebase configuration detected (project_id = $PLACEHOLDER_PROJECT_ID)."
                    )
                }
                return FirebaseStartupState.Ready
            }

            // Fallback lookup across both applicationId and library namespace packages
            val appId = readStringResource(appContext, "google_app_id")
            val apiKey = readStringResource(appContext, "google_api_key")
            val projectId = readStringResource(appContext, "project_id")
            val senderId = readStringResource(appContext, "gcm_defaultSenderId")
            val storageBucket = readStringResource(appContext, "google_storage_bucket")

            if (!appId.isNullOrBlank() &&
                !apiKey.isNullOrBlank() &&
                !projectId.isNullOrBlank() &&
                projectId != PLACEHOLDER_PROJECT_ID
            ) {
                val optionsBuilder = FirebaseOptions.Builder()
                    .setApplicationId(appId)
                    .setApiKey(apiKey)
                    .setProjectId(projectId)
                if (!senderId.isNullOrBlank()) {
                    optionsBuilder.setGcmSenderId(senderId)
                }
                if (!storageBucket.isNullOrBlank()) {
                    optionsBuilder.setStorageBucket(storageBucket)
                }
                FirebaseApp.initializeApp(appContext, optionsBuilder.build())
                FirebaseStartupState.Ready
            } else {
                Log.e(TAG, "Firebase resources missing (app/google-services.json was not bundled in this APK).")
                FirebaseStartupState.Unavailable(
                    "app/google-services.json was not bundled when this APK was built."
                )
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Firebase initialization failed", t)
            FirebaseStartupState.Unavailable(
                t.localizedMessage ?: "Firebase failed to initialize on startup."
            )
        }
    }

    private fun readStringResource(context: Context, name: String): String? {
        val packages = listOf(context.packageName, "com.example").distinct()
        for (pkg in packages) {
            val resId = context.resources.getIdentifier(name, "string", pkg)
            if (resId != 0) {
                val value = runCatching { context.getString(resId) }.getOrNull()
                if (!value.isNullOrBlank()) return value
            }
        }
        return null
    }
}
