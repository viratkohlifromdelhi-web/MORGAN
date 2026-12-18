package com.example.data

import android.content.Context
import androidx.compose.runtime.*
import com.example.BuildConfig
import com.example.admin.SuperAdminIdentity
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

data class MorganRelease(
    val code: Int, val name: String, val apk: String, val page: String,
    val notes: String, val mandatory: Boolean = false, val sha256: String = ""
) {
    fun validate(): MorganRelease {
        require(code > 0 && name.matches(Regex("[A-Za-z0-9._-]{1,60}")))
        val uri = URI(apk)
        require(uri.scheme == "https" && uri.host == "github.com" && uri.userInfo == null &&
            uri.rawPath.matches(Regex("/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/releases/download/v" +
                Regex.escape(name) + "-" + code + "/Morgan-v" + Regex.escape(name) + "(?:-b" + code + ")?[.]apk")))
        val pageUri = URI(page)
        require(pageUri.scheme == "https" && !pageUri.host.isNullOrBlank() && pageUri.userInfo == null)
        require(sha256.isEmpty() || sha256.matches(Regex("^[0-9a-fA-F]{64}$"))) {
            "Invalid APK SHA-256 checksum format"
        }
        return this
    }

    fun needsPrompt(installed: Int, now: Long, until: Long) =
        code > installed && (mandatory || now >= until)
}

class UpdateManager(context: Context, private val uid: String, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private val prefs by lazy { app.getSharedPreferences("morgan_updates", Context.MODE_PRIVATE) }
    private val gate get() = FirebaseProvider.getFirestore().getOrThrow().document("app_config/release_gate")
    private val admin get() = uid == SuperAdminIdentity.SUPER_ADMIN_UID &&
        SuperAdminIdentity.isPrimarySuperAdminAuth(FirebaseProvider.getAuth().getOrNull()?.currentUser)
    private val retryKey = "broadcast_$uid"
    private var latest by mutableStateOf<MorganRelease?>(null)
    var approved by mutableStateOf<MorganRelease?>(null)
        private set
    var ready by mutableStateOf(false)
        private set
    val pending get() = latest?.takeIf { ready && it.code > (approved?.code ?: 0) }
    var message by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var retryCode by mutableIntStateOf(0)
        private set
    var until by mutableLongStateOf(0L)
        private set

    suspend fun listen() {
        val ref = withContext(Dispatchers.IO) { runCatching { gate }.getOrNull() } ?: return
        val registration = ref.addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { doc, error ->
            if (error != null || doc == null) {
                if (admin) message = "Release gate unavailable. Check Firestore permissions."
                return@addSnapshotListener
            }
            if (doc.metadata.hasPendingWrites()) return@addSnapshotListener
            val release = if (!doc.exists()) null else runCatching {
                MorganRelease(doc.getLong("approvedVersionCode")!!.toInt(),
                    doc.getString("approvedVersionName")!!, doc.getString("apkUrl")!!,
                    doc.getString("downloadPageUrl")!!, doc.getString("releaseNotes").orEmpty(),
                    doc.getBoolean("isMandatory") == true,
                    doc.getString("sha256").orEmpty().trim().lowercase()).validate()
            }.getOrNull() ?: return@addSnapshotListener
            approved = release
            until = prefs.getLong("later_${release?.code}", 0L)
            if (!doc.metadata.isFromCache) ready = true
            retryCode = prefs.getInt(retryKey, 0).takeIf { it == release?.code } ?: 0
        }
        try { awaitCancellation() } finally { registration.remove() }
    }

    fun later(release: MorganRelease) {
        if (release.mandatory) return
        until = System.currentTimeMillis() + 12 * 60 * 60 * 1000L
        prefs.edit().putLong("later_${release.code}", until).apply()
    }

    private suspend fun manifest() = withContext(Dispatchers.IO) {
        val page = BuildConfig.UPDATE_PAGE_URL.trimEnd('/')
        check(page.startsWith("https://")) { "Set UPDATE_PAGE_URL to your GitHub Pages site." }
        val request = Request.Builder().url("$page/latest.json?t=${System.currentTimeMillis()}").build()
        client.newCall(request).execute().use {
            check(it.isSuccessful) { "Manifest HTTP ${it.code}" }
            val json = JSONObject(it.body?.string().orEmpty())
            if (json.optInt("versionCode") == 0) return@use null
            MorganRelease(json.getInt("versionCode"), json.getString("versionName"),
                json.getString("apkUrl"), json.getString("downloadPageUrl"),
                json.optString("releaseNotes").take(2000),
                false,
                json.optString("sha256").trim().lowercase()).validate()
        }
    }

    suspend fun refresh() {
        if (!admin || busy) return
        try {
            latest = manifest()
            if (message.startsWith("Update check")) message = ""
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { message = "Update check failed. ${e.message.orEmpty().take(120)}" }
    }

    fun approve(release: MorganRelease, notes: String, mandatory: Boolean) {
        if (!admin || busy || pending != release) return
        runAdminAction {
            check(manifest() == release) { "New build detected. Refresh and test it first." }
            val ref = gate
            val fields = buildMap<String, Any> {
                put("approvedVersionCode", release.code)
                put("approvedVersionName", release.name)
                put("apkUrl", release.apk)
                put("downloadPageUrl", release.page)
                put("releaseNotes", notes.trim().take(2000))
                put("approvedBy", uid)
                put("approvedAt", System.currentTimeMillis())
                put("isMandatory", mandatory)
                if (release.sha256.isNotEmpty()) put("sha256", release.sha256)
            }
            ref.firestore.runTransaction { tx ->
                check((tx.get(ref).getLong("approvedVersionCode") ?: 0L) < release.code) { "Already approved." }
                tx.set(ref, fields)
                true
            }.await()
            prefs.edit().putInt(retryKey, release.code).apply()
            retryCode = release.code
            send(release.code)
        }
    }

    fun retry() {
        if (admin && !busy && retryCode > 0 && approved?.code == retryCode) runAdminAction { send(retryCode) }
    }

    private suspend fun send(code: Int) {
        message = "Approved. Sending notifications…"
        PushDispatcher.broadcastUpdate(code).getOrThrow()
        prefs.edit().remove(retryKey).apply()
        retryCode = 0
        message = "Approved. Broadcast request succeeded."
    }

    private fun runAdminAction(action: suspend () -> Unit) {
        busy = true
        message = ""
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                message = if (retryCode > 0) "Approved. Broadcast incomplete. Retry delivery."
                    else "Approval failed. ${e.message.orEmpty().take(100)}"
            } finally { busy = false }
        }
    }

    fun clearSnooze(code: Int) {
        prefs.edit().remove("later_$code").apply()
        until = 0
        notificationRequested = false
    }

    companion object {
        var notificationRequested by mutableStateOf(false)
            private set
        fun openFromNotification() { notificationRequested = true }

        private val client by lazy { MorganHttpClient.base.newBuilder().callTimeout(12, TimeUnit.SECONDS).build() }
    }
}
