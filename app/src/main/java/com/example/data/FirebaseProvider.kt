package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

/**
 * Thread-safe, lazy, crash-safe Firebase initializer for Auth, Firestore, and Realtime Database.
 *
 * - Never calls FirebaseAuth / FirebaseFirestore / FirebaseDatabase eagerly on app launch.
 * - NEVER calls bare FirebaseDatabase.getInstance() without an explicit RTDB URL, preventing
 *   runtime DatabaseException crashes when google-services.json lacks a firebase_url entry.
 */
object FirebaseProvider {
    private const val TAG = "FirebaseProvider"
    private const val PLACEHOLDER_PROJECT_ID = "remixed-project-id"

    /**
     * Explicit Realtime Database URL for the gen-lang-client-0754090753 Firebase project.
     * Can also be overridden via FIREBASE_RTDB_URL in .env / Secrets or google-services.json firebase_url.
     */
    const val RTDB_URL = "https://gen-lang-client-0754090753-default-rtdb.firebaseio.com"

    /**
     * Explicit lowercase Firestore database ID for the original gen-lang-client-0754090753 database.
     */
    const val FIRESTORE_DATABASE_ID = "ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81"

    @SuppressLint("StaticFieldLeak")
    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var cachedAuth: FirebaseAuth? = null

    @Volatile
    private var firestoreSettingsApplied: Boolean = false

    @Volatile
    private var cachedRealtimeDb: FirebaseDatabase? = null

    @Volatile
    var lastRealtimeError: String? = null
        private set

    fun bindContext(context: Context) {
        if (appContextRef == null) {
            appContextRef = context.applicationContext
        }
    }

    fun ensureInitialized(context: Context): FirebaseStartupState {
        val appContext = context.applicationContext
        bindContext(appContext)
        return runCatching {
            val existing = FirebaseApp.getApps(appContext)
            if (existing.isNotEmpty()) {
                val projectId = existing.first().options.projectId.orEmpty()
                if (projectId == PLACEHOLDER_PROJECT_ID) {
                    return@runCatching FirebaseStartupState.Unavailable(
                        "Placeholder Firebase configuration detected (project_id = $PLACEHOLDER_PROJECT_ID)."
                    )
                }
                return@runCatching FirebaseStartupState.Ready
            }

            // Standard auto-init from google-services.json generated resources
            val defaultApp = FirebaseApp.initializeApp(appContext)
            if (defaultApp != null) {
                val projectId = defaultApp.options.projectId.orEmpty()
                if (projectId == PLACEHOLDER_PROJECT_ID) {
                    return@runCatching FirebaseStartupState.Unavailable(
                        "Placeholder Firebase configuration detected (project_id = $PLACEHOLDER_PROJECT_ID)."
                    )
                }
                return@runCatching FirebaseStartupState.Ready
            }

            // Fallback lookup across both applicationId and library namespace packages
            val appId = readStringResource(appContext, "google_app_id")
            val apiKey = readStringResource(appContext, "google_api_key")
            val projectId = readStringResource(appContext, "project_id")
            val senderId = readStringResource(appContext, "gcm_defaultSenderId")
            val storageBucket = readStringResource(appContext, "google_storage_bucket")
            val dbUrl = readStringResource(appContext, "firebase_database_url")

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
                optionsBuilder.setDatabaseUrl(RTDB_URL)
                FirebaseApp.initializeApp(appContext, optionsBuilder.build())
                FirebaseStartupState.Ready
            } else {
                Log.e(TAG, "Firebase resources missing (app/google-services.json was not bundled in this APK).")
                FirebaseStartupState.Unavailable(
                    "app/google-services.json was not bundled when this APK was built."
                )
            }
        }.getOrElse { err ->
            Log.e(TAG, "Firebase initialization failed", err)
            FirebaseStartupState.Unavailable(
                err.localizedMessage ?: "Firebase failed to initialize on startup."
            )
        }
    }

    /**
     * Returns a compact diagnostic summary of the active default [FirebaseApp] options
     * (never logs secret key values, only presence booleans and project ID).
     */
    fun diagnosticFcmConfigSummary(context: Context? = appContextRef): String {
        val ctx = context?.applicationContext ?: appContextRef
        if (ctx != null) {
            ensureInitialized(ctx)
        }
        return runCatching {
            val opts = FirebaseApp.getInstance().options
            val hasSender = !opts.gcmSenderId.isNullOrBlank()
            val hasApiKey = !opts.apiKey.isNullOrBlank()
            val hasAppId = !opts.applicationId.isNullOrBlank()
            val projectId = opts.projectId.orEmpty().ifBlank { "missing" }
            "gcmSenderIdPresent=$hasSender apiKeyPresent=$hasApiKey appIdPresent=$hasAppId project=$projectId"
        }.getOrElse { err ->
            "firebaseAppMissing=${err.javaClass.simpleName}:${err.message}"
        }
    }

    fun getAuth(context: Context? = appContextRef): Result<FirebaseAuth> = runCatching {
        cachedAuth?.let { return@runCatching it }
        synchronized(this) {
            cachedAuth?.let { return@runCatching it }
            context?.let { ctx ->
                val state = ensureInitialized(ctx)
                if (state is FirebaseStartupState.Unavailable) {
                    throw IllegalStateException(state.reason)
                }
            }
            val instance = FirebaseAuth.getInstance()
            cachedAuth = instance
            instance
        }
    }

    const val FIRESTORE_CACHE_BYTES = 100L * 1024L * 1024L
    const val RTDB_CACHE_BYTES = 50L * 1024L * 1024L

    fun getFirestore(context: Context? = appContextRef): Result<FirebaseFirestore> = runCatching {
        val ctx = context?.applicationContext ?: appContextRef
            ?: throw IllegalStateException("Application context not bound before Firestore access.")
        val state = ensureInitialized(ctx)
        if (state is FirebaseStartupState.Unavailable) {
            throw IllegalStateException(state.reason)
        }
        val firebaseApp = FirebaseApp.getInstance()
        val databaseId = runCatching { ctx.getString(R.string.firestore_database_id) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: FIRESTORE_DATABASE_ID
        val firestore = FirebaseFirestore.getInstance(firebaseApp, databaseId)
        if (!firestoreSettingsApplied) {
            synchronized(this) {
                if (!firestoreSettingsApplied) {
                    runCatching {
                        firestore.firestoreSettings = firestoreSettings {
                            setLocalCacheSettings(
                                persistentCacheSettings {
                                    setSizeBytes(FIRESTORE_CACHE_BYTES)
                                }
                            )
                        }
                    }.onFailure { e ->
                        Log.d(TAG, "Firestore settings already configured: ${e.message}")
                    }
                    firestoreSettingsApplied = true
                }
            }
        }
        firestore
    }

    fun resolveRealtimeDatabaseUrl(@Suppress("UNUSED_PARAMETER") context: Context? = appContextRef): String =
        RTDB_URL

    /**
     * Canonical single Realtime Database accessor. NEVER calls bare FirebaseDatabase.getInstance().
     */
    fun rtdb(context: Context? = appContextRef): FirebaseDatabase =
        getRealtimeDatabase(context).getOrThrow()

    /**
     * Re-establishes sleeping Firebase Realtime Database sockets cleanly after prolonged
     * backgrounding or inactivity when entering presence or real-time game sessions.
     */
    fun wakeRealtimeDatabase(context: Context? = appContextRef) {
        runCatching {
            getRealtimeDatabase(context).getOrNull()?.goOnline()
        }.onFailure { err ->
            Log.w(TAG, "RTDB goOnline() skipped: ${err.message}")
        }
    }

    /**
     * Lazily creates the Realtime Database instance using the explicit RTDB_URL constant.
     * NEVER calls bare FirebaseDatabase.getInstance().
     */
    fun getRealtimeDatabase(context: Context? = appContextRef): Result<FirebaseDatabase> = runCatching {
        cachedRealtimeDb?.let { return@runCatching it }
        synchronized(this) {
            cachedRealtimeDb?.let { return@runCatching it }
            val ctx = context?.applicationContext ?: appContextRef
            if (ctx != null) {
                val state = ensureInitialized(ctx)
                if (state is FirebaseStartupState.Unavailable) {
                    throw IllegalStateException(state.reason)
                }
            }
            val db = FirebaseDatabase.getInstance(RTDB_URL)
            runCatching { db.setPersistenceEnabled(true) }
                .onFailure { Log.d(TAG, "RTDB persistence already configured: ${it.message}") }
            runCatching { db.setPersistenceCacheSizeBytes(RTDB_CACHE_BYTES) }
                .onFailure { Log.d(TAG, "RTDB cache size already configured: ${it.message}") }
            cachedRealtimeDb = db
            lastRealtimeError = null
            db
        }
    }.onFailure { err ->
        lastRealtimeError = err.localizedMessage ?: "Realtime Database is unavailable."
        Log.e(TAG, "Failed to initialize Firebase Realtime Database", err)
    }

    /**
     * Calls keepSynced(true) ONLY on lightweight user-scoped invite & game config references
     * so game invites & dice engine config resolve instantly even on shaky mobile networks
     * without downloading global RTDB room subtrees.
     */
    fun keepSyncedUserInvites(uid: String, enabled: Boolean = true) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val db = getRealtimeDatabase().getOrNull() ?: return
        listOf(
            "ludoInvites/$cleanUid",
            "snakesInvites/$cleanUid",
            "chessInvites/$cleanUid",
            "dotsInvites/$cleanUid",
            "config/ludoDiceEngine"
        ).forEach { path ->
            runCatching { db.reference.child(path).keepSynced(enabled) }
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
