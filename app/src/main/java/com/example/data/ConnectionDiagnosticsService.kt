package com.example.data

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

enum class DiagnosticStatus {
    RUNNING,
    PASS,
    FAIL
}

data class DiagnosticCheckItem(
    val id: String,
    val title: String,
    val status: DiagnosticStatus,
    val detail: String
)

/**
 * Formats exceptions with exact class name, Firebase error code (when available), and message
 * so network/database/storage failures are never hidden behind generic fallbacks.
 */
object DiagnosticErrorFormatter {
    fun format(throwable: Throwable, prefix: String? = null): String {
        val cls = throwable.javaClass.simpleName.ifBlank { "Exception" }
        val codeSuffix = when (throwable) {
            is FirebaseAuthException -> " [${throwable.errorCode}]"
            is FirebaseFirestoreException -> " [${throwable.code.name}]"
            else -> ""
        }
        val msg = throwable.localizedMessage?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: throwable.message?.trim()?.takeIf { it.isNotBlank() }
            ?: "No error message provided"
        val core = "$cls$codeSuffix: $msg"
        return if (!prefix.isNullOrBlank()) "$prefix — $core" else core
    }
}

/**
 * Runs live end-to-end reachability checks for:
 * 1. google-services.json & FirebaseApp initialization
 * 2. Firebase Authentication session/readiness
 * 3. Cloud Firestore server read
 * 4. Firebase Realtime Database (.info/connected + path probe)
 * 5. Supabase Storage (chat bucket HTTP probe)
 */
object ConnectionDiagnosticsService {

    fun initialRunningItems(): List<DiagnosticCheckItem> = listOf(
        DiagnosticCheckItem("firebase_init", "1. google-services.json & FirebaseApp", DiagnosticStatus.RUNNING, "Checking config…"),
        DiagnosticCheckItem("firebase_auth", "2. Firebase Auth Status", DiagnosticStatus.RUNNING, "Checking Auth…"),
        DiagnosticCheckItem("firestore", "3. Cloud Firestore Reachability", DiagnosticStatus.RUNNING, "Testing server read…"),
        DiagnosticCheckItem("rtdb", "4. Realtime Database (RTDB)", DiagnosticStatus.RUNNING, "Testing WebSocket & rules…"),
        DiagnosticCheckItem("supabase", "5. Supabase Storage (chat)", DiagnosticStatus.RUNNING, "Testing bucket HTTP endpoint…")
    )

    suspend fun runAllChecks(
        context: Context,
        storageService: MediaStorageService = MediaStorageService(),
        onUpdate: (List<DiagnosticCheckItem>) -> Unit
    ): List<DiagnosticCheckItem> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val items = initialRunningItems().toMutableList()
        onUpdate(items.toList())

        // 1. google-services.json & FirebaseApp Init
        items[0] = checkFirebaseInit(appContext)
        onUpdate(items.toList())

        // 2. Firebase Auth Status
        items[1] = checkFirebaseAuth(appContext)
        onUpdate(items.toList())

        // 3. Cloud Firestore Reachability (real SERVER read)
        items[2] = checkFirestore(appContext)
        onUpdate(items.toList())

        // 4. Firebase Realtime Database Reachability
        items[3] = checkRealtimeDatabase(appContext)
        onUpdate(items.toList())

        // 5. Supabase Storage Reachability
        items[4] = checkSupabaseStorage(storageService)
        onUpdate(items.toList())

        items.toList()
    }

    private fun checkFirebaseInit(context: Context): DiagnosticCheckItem {
        val state = FirebaseProvider.ensureInitialized(context)
        val apps = runCatching { FirebaseApp.getApps(context) }.getOrDefault(emptyList())
        val dbId = runCatching { context.getString(R.string.firestore_database_id) }.getOrDefault("(default)")
        return when (state) {
            is FirebaseStartupState.Ready -> {
                val opts = apps.firstOrNull()?.options
                val projectId = opts?.projectId ?: "unknown"
                val mobileAppId = opts?.applicationId ?: "unknown"
                DiagnosticCheckItem(
                    id = "firebase_init",
                    title = "1. google-services.json & FirebaseApp",
                    status = DiagnosticStatus.PASS,
                    detail = "projectId=$projectId | package=${BuildConfig.APPLICATION_ID} | appId=$mobileAppId | firestoreDb=$dbId"
                )
            }
            is FirebaseStartupState.Unavailable -> {
                DiagnosticCheckItem(
                    id = "firebase_init",
                    title = "1. google-services.json & FirebaseApp",
                    status = DiagnosticStatus.FAIL,
                    detail = "${state.reason} (package=${BuildConfig.APPLICATION_ID})"
                )
            }
        }
    }

    private fun checkFirebaseAuth(context: Context): DiagnosticCheckItem {
        return FirebaseProvider.getAuth(context).fold(
            onSuccess = { auth ->
                val user = auth.currentUser
                val detail = if (user != null) {
                    "Signed in | uid=${user.uid} | email=${user.email ?: "none"}"
                } else {
                    "Ready (signed out — ready for Sign Up / Log In)"
                }
                DiagnosticCheckItem(
                    id = "firebase_auth",
                    title = "2. Firebase Auth Status",
                    status = DiagnosticStatus.PASS,
                    detail = detail
                )
            },
            onFailure = { err ->
                DiagnosticCheckItem(
                    id = "firebase_auth",
                    title = "2. Firebase Auth Status",
                    status = DiagnosticStatus.FAIL,
                    detail = DiagnosticErrorFormatter.format(err)
                )
            }
        )
    }

    private suspend fun checkFirestore(context: Context): DiagnosticCheckItem {
        val db = FirebaseProvider.getFirestore(context).getOrElse { err ->
            return DiagnosticCheckItem(
                id = "firestore",
                title = "3. Cloud Firestore Reachability",
                status = DiagnosticStatus.FAIL,
                detail = DiagnosticErrorFormatter.format(err)
            )
        }
        return try {
            // `usernames/healthcheck_ping` matches `isValidUsername` so it succeeds both signed-out and signed-in.
            val snap = withTimeoutOrNull(8_000L) {
                db.collection("usernames")
                    .document("healthcheck_ping")
                    .get(Source.SERVER)
                    .await()
            }
            if (snap != null) {
                DiagnosticCheckItem(
                    id = "firestore",
                    title = "3. Cloud Firestore Reachability",
                    status = DiagnosticStatus.PASS,
                    detail = "Server read OK (exists=${snap.exists()}, fromCache=${snap.metadata.isFromCache})"
                )
            } else {
                DiagnosticCheckItem(
                    id = "firestore",
                    title = "3. Cloud Firestore Reachability",
                    status = DiagnosticStatus.FAIL,
                    detail = "TimeoutException: Cloud Firestore server read timed out after 8s. Check internet connection or Firestore database setup."
                )
            }
        } catch (e: Exception) {
            DiagnosticCheckItem(
                id = "firestore",
                title = "3. Cloud Firestore Reachability",
                status = DiagnosticStatus.FAIL,
                detail = DiagnosticErrorFormatter.format(e)
            )
        }
    }

    private suspend fun checkRealtimeDatabase(context: Context): DiagnosticCheckItem {
        val url = FirebaseProvider.resolveRealtimeDatabaseUrl(context)
        val db = FirebaseProvider.getRealtimeDatabase(context).getOrElse { err ->
            return DiagnosticCheckItem(
                id = "rtdb",
                title = "4. Realtime Database (RTDB)",
                status = DiagnosticStatus.FAIL,
                detail = "${DiagnosticErrorFormatter.format(err)} | url=$url"
            )
        }

        val connected = withTimeoutOrNull(6_000L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val ref = db.getReference(".info/connected")
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val isConn = snapshot.getValue(Boolean::class.java) == true
                        if (isConn && cont.isActive) {
                            ref.removeEventListener(this)
                            cont.resume(true)
                        }
                    }

                    override fun onCancelled(error: DatabaseError) {
                        if (cont.isActive) {
                            ref.removeEventListener(this)
                            cont.resume(false)
                        }
                    }
                }
                ref.addValueEventListener(listener)
                cont.invokeOnCancellation { ref.removeEventListener(listener) }
            }
        } ?: false

        if (!connected) {
            return DiagnosticCheckItem(
                id = "rtdb",
                title = "4. Realtime Database (RTDB)",
                status = DiagnosticStatus.FAIL,
                detail = "Connection timed out on .info/connected (6s). Verify RTDB exists at $url"
            )
        }

        val signedInUid = FirebaseProvider.getAuth(context).getOrNull()?.currentUser?.uid
        if (signedInUid == null) {
            return DiagnosticCheckItem(
                id = "rtdb",
                title = "4. Realtime Database (RTDB)",
                status = DiagnosticStatus.PASS,
                detail = "Connected (.info/connected=true) | url=$url (sign in to test authenticated ludoRooms read)"
            )
        }

        return try {
            val probe = withTimeoutOrNull(6_000L) {
                db.getReference("ludoRooms").child("HEALTHCHECK").child("meta").get().await()
            }
            if (probe != null) {
                DiagnosticCheckItem(
                    id = "rtdb",
                    title = "4. Realtime Database (RTDB)",
                    status = DiagnosticStatus.PASS,
                    detail = "Connected & ludoRooms read OK (exists=${probe.exists()}) | url=$url"
                )
            } else {
                DiagnosticCheckItem(
                    id = "rtdb",
                    title = "4. Realtime Database (RTDB)",
                    status = DiagnosticStatus.FAIL,
                    detail = "WebSocket connected, but ludoRooms read timed out after 6s | url=$url"
                )
            }
        } catch (e: Exception) {
            DiagnosticCheckItem(
                id = "rtdb",
                title = "4. Realtime Database (RTDB)",
                status = DiagnosticStatus.FAIL,
                detail = "${DiagnosticErrorFormatter.format(e)} | url=$url"
            )
        }
    }

    private suspend fun checkSupabaseStorage(storageService: MediaStorageService): DiagnosticCheckItem {
        val result = storageService.checkSupabaseBucketReachability()
        return DiagnosticCheckItem(
            id = "supabase",
            title = "5. Supabase Storage (chat)",
            status = if (result.isReachable) DiagnosticStatus.PASS else DiagnosticStatus.FAIL,
            detail = result.detail
        )
    }

    fun buildReportText(context: Context, items: List<DiagnosticCheckItem>): String {
        val header = buildString {
            appendLine("=== Morgan Connection Diagnostics ===")
            appendLine("App: ${BuildConfig.APPLICATION_ID} v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("RTDB_URL: ${FirebaseProvider.resolveRealtimeDatabaseUrl(context)}")
            appendLine()
        }
        val body = items.joinToString("\n") { item ->
            "[${item.status.name}] ${item.title}\n  ${item.detail}"
        }
        return header + body
    }
}
