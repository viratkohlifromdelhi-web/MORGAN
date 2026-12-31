package com.example.ludo.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Properties

data class FirebaseRuntimeConfig(
    val apiKey: String,
    val projectId: String,
    val rtdbUrl: String,
    val firestoreDatabaseId: String,
    val agoraAppId: String = "",
    val agoraAppCertificate: String = "",
    val versionName: String,
    val versionCode: Int
) {
    val isConfigured: Boolean
        get() = apiKey.isNotBlank() && projectId.isNotBlank() && rtdbUrl.isNotBlank()

    val isAgoraConfigured: Boolean
        get() = DesktopAgoraTokenBuilder.isValidHex32(agoraAppId) &&
            DesktopAgoraTokenBuilder.isValidHex32(agoraAppCertificate)
}

data class SavedDesktopSession(
    val uid: String = "",
    val email: String = "",
    val username: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val idToken: String = "",
    val refreshToken: String = "",
    val expiresAtMs: Long = 0L
) {
    val isValid: Boolean
        get() = uid.isNotBlank() && refreshToken.isNotBlank()
}

data class DesktopPreferences(
    val darkTheme: Boolean = false,
    val soundEnabled: Boolean = true
)

object DesktopConfig {
    const val DEFAULT_RTDB_URL = "https://gen-lang-client-0754090753-default-rtdb.firebaseio.com"
    const val DEFAULT_FIRESTORE_DB_ID = "ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81"

    fun loadFirebaseConfig(): FirebaseRuntimeConfig {
        val props = Properties()
        DesktopConfig::class.java.classLoader
            ?.getResourceAsStream("firebase-config.properties")
            ?.use { props.load(it) }

        val envApiKey = System.getenv("FIREBASE_API_KEY")?.trim().orEmpty()
        val envProjectId = System.getenv("FIREBASE_PROJECT_ID")?.trim().orEmpty()
        val envRtdbUrl = System.getenv("FIREBASE_RTDB_URL")?.trim().orEmpty()
        val envFirestoreDb = System.getenv("FIREBASE_FIRESTORE_DB_ID")?.trim().orEmpty()
        val envAgoraAppId = System.getenv("AGORA_APP_ID")?.trim().orEmpty()
        val envAgoraAppCert = System.getenv("AGORA_APP_CERTIFICATE")?.trim().orEmpty()

        return FirebaseRuntimeConfig(
            apiKey = envApiKey.ifBlank { props.getProperty("firebase.apiKey", "").trim() },
            projectId = envProjectId.ifBlank { props.getProperty("firebase.projectId", "").trim() },
            rtdbUrl = envRtdbUrl.ifBlank { props.getProperty("firebase.rtdbUrl", DEFAULT_RTDB_URL).trim() }.trimEnd('/'),
            firestoreDatabaseId = envFirestoreDb.ifBlank {
                props.getProperty("firebase.firestoreDatabaseId", DEFAULT_FIRESTORE_DB_ID).trim()
            },
            agoraAppId = DesktopAgoraTokenBuilder.sanitizeCredential(
                envAgoraAppId.ifBlank { props.getProperty("agora.appId", "").trim() }
            ).orEmpty(),
            agoraAppCertificate = DesktopAgoraTokenBuilder.sanitizeCredential(
                envAgoraAppCert.ifBlank { props.getProperty("agora.appCertificate", "").trim() }
            ).orEmpty(),
            versionName = props.getProperty("app.versionName", "2.45").trim(),
            versionCode = props.getProperty("app.versionCode", "174").trim().toIntOrNull() ?: 174
        )
    }

    /**
     * Resolves `%APPDATA%\MorganLudo\` on Windows, or XDG / home config directory on Linux/macOS.
     */
    fun appDataDir(): Path {
        val appData = System.getenv("APPDATA")?.trim().orEmpty()
        if (appData.isNotBlank()) {
            return Paths.get(appData, "MorganLudo")
        }
        val xdg = System.getenv("XDG_CONFIG_HOME")?.trim().orEmpty()
        if (xdg.isNotBlank()) {
            return Paths.get(xdg, "MorganLudo")
        }
        return Paths.get(System.getProperty("user.home", "."), ".config", "MorganLudo")
    }

    private fun sessionFile(): Path = appDataDir().resolve("session.properties")
    private fun prefsFile(): Path = appDataDir().resolve("prefs.properties")

    fun loadSession(): SavedDesktopSession? = runCatching {
        val path = sessionFile()
        if (!Files.exists(path)) return null
        val props = Properties()
        Files.newInputStream(path).use { props.load(it) }
        SavedDesktopSession(
            uid = props.getProperty("uid", "").trim(),
            email = props.getProperty("email", "").trim(),
            username = props.getProperty("username", "").trim(),
            displayName = props.getProperty("displayName", "").trim(),
            photoUrl = props.getProperty("photoUrl", "").trim(),
            idToken = props.getProperty("idToken", "").trim(),
            refreshToken = props.getProperty("refreshToken", "").trim(),
            expiresAtMs = props.getProperty("expiresAtMs", "0").trim().toLongOrNull() ?: 0L
        ).takeIf { it.isValid }
    }.getOrNull()

    fun saveSession(session: SavedDesktopSession) {
        runCatching {
            val dir = appDataDir()
            Files.createDirectories(dir)
            val props = Properties().apply {
                setProperty("uid", session.uid)
                setProperty("email", session.email)
                setProperty("username", session.username)
                setProperty("displayName", session.displayName)
                setProperty("photoUrl", session.photoUrl)
                setProperty("idToken", session.idToken)
                setProperty("refreshToken", session.refreshToken)
                setProperty("expiresAtMs", session.expiresAtMs.toString())
            }
            Files.newOutputStream(sessionFile()).use { props.store(it, "Morgan Ludo Desktop session") }
        }
    }

    fun clearSession() {
        runCatching {
            Files.deleteIfExists(sessionFile())
        }
    }

    fun loadPreferences(): DesktopPreferences = runCatching {
        val path = prefsFile()
        if (!Files.exists(path)) return DesktopPreferences()
        val props = Properties()
        Files.newInputStream(path).use { props.load(it) }
        DesktopPreferences(
            darkTheme = props.getProperty("darkTheme", "false").toBoolean(),
            soundEnabled = props.getProperty("soundEnabled", "true").toBoolean()
        )
    }.getOrDefault(DesktopPreferences())

    fun savePreferences(prefs: DesktopPreferences) {
        runCatching {
            val dir = appDataDir()
            Files.createDirectories(dir)
            val props = Properties().apply {
                setProperty("darkTheme", prefs.darkTheme.toString())
                setProperty("soundEnabled", prefs.soundEnabled.toString())
            }
            Files.newOutputStream(prefsFile()).use { props.store(it, "Morgan Ludo Desktop preferences") }
        }
    }
}
