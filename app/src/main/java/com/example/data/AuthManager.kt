package com.example.data

import android.util.Log
import com.example.admin.SuperAdminIdentity
import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

private const val AUTH_TAG = "MorganAuth"

/**
 * Holds non-fatal post-signup/login Firestore warnings so the user stays signed in
 * and sees a dismissible, copyable warning banner in the workspace instead of being signed out.
 */
object AuthSyncWarningStore {
    private val _warning = MutableStateFlow<String?>(null)
    val warning: StateFlow<String?> = _warning.asStateFlow()

    fun post(message: String) {
        if (message.isNotBlank()) {
            _warning.value = message
        }
    }

    fun clear() {
        _warning.value = null
    }
}

sealed interface AuthOutcome {
    data class Success(val uid: String, val isNewSignup: Boolean) : AuthOutcome
    data class Failure(val message: String) : AuthOutcome
}

sealed interface GmailVerifyOutcome {
    data class VerificationSent(val gmail: String) : GmailVerifyOutcome
    data object RequiresReauth : GmailVerifyOutcome
    data class StatusUpdated(val isVerified: Boolean, val activeAuthEmail: String) : GmailVerifyOutcome
    data class Failure(val message: String) : GmailVerifyOutcome
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

object UserIdAuthService {

    suspend fun signUpWithUserId(
        db: FirebaseFirestore,
        rawUserId: String,
        password: String,
        rawDisplayName: String
    ): AuthOutcome {
        val userId = AuthIdentityHelper.normalizeUserId(rawUserId)
        if (!ChatSchemaConstants.USERNAME_REGEX.matches(userId)) {
            return AuthOutcome.Failure("User ID must be 3–20 characters using only lowercase letters, numbers, or underscores.")
        }
        if (password.length < ChatSchemaConstants.MIN_PASSWORD_LENGTH) {
            return AuthOutcome.Failure("Password must be at least ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} characters.")
        }
        val displayName = rawDisplayName.trim()
            .ifBlank { userId }
            .take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)

        val authEmail = AuthIdentityHelper.toSyntheticEmail(userId)

        return try {
            // 1. Create Firebase Auth account FIRST. Password is passed unmodified.
            val authResult = Firebase.auth
                .createUserWithEmailAndPassword(authEmail, password)
                .await()
            val firebaseUser = authResult.user
                ?: return AuthOutcome.Failure("FirebaseAuthException: Account creation returned null user.")
            val uid = firebaseUser.uid

            // 2. Keep the user authenticated unconditionally. Run all profile/directory writes inside
            // NonCancellable with separate runCatching blocks so UI navigation away from AuthScreen
            // never cancels writes and a Firestore error NEVER signs out or deletes the Auth account.
            withContext(NonCancellable) {
                runCatching {
                    firebaseUser.updateProfile(
                        userProfileChangeRequest { this.displayName = displayName }
                    ).await()
                }

                val device = DeviceMetadataCollector.collect()
                val usernameDocRef = db.collection("usernames").document(userId)
                val userDocRef = db.collection("users").document(uid)
                val privateDetailsRef = userDocRef.collection("private").document("details")
                val sessionRef = userDocRef.collection("sessions").document()
                val searchKeywords = ChatSchemaConstants.buildSearchKeywords(
                    username = userId,
                    displayName = displayName
                )

                val warnings = mutableListOf<String>()

                runCatching {
                    val existingUsername = runCatching { usernameDocRef.get().await() }.getOrNull()
                    if (existingUsername == null || !existingUsername.exists()) {
                        usernameDocRef.set(
                            mapOf(
                                "uid" to uid,
                                "authEmail" to authEmail,
                                "pendingEmail" to null,
                                "createdAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        ).await()
                    } else if (existingUsername.getString("uid") == uid) {
                        usernameDocRef.set(
                            mapOf(
                                "authEmail" to authEmail,
                                "pendingEmail" to null
                            ),
                            SetOptions.merge()
                        ).await()
                    } else {
                        throw IllegalStateException("Username @$userId is already claimed by another user record in Firestore.")
                    }
                }.onFailure { err ->
                    Log.w(AUTH_TAG, "Non-fatal usernames/$userId write failed on signup", err)
                    warnings += DiagnosticErrorFormatter.format(err, "Firestore usernames/$userId write failed")
                }

                runCatching {
                    val existingUser = runCatching { userDocRef.get().await() }.getOrNull()
                    val userPayload = mutableMapOf<String, Any>(
                        "uid" to uid,
                        "username" to userId,
                        "displayName" to displayName,
                        "photoURL" to "",
                        "bio" to "",
                        "statusMessage" to "",
                        "city" to "",
                        "interests" to emptyList<String>(),
                        "searchKeywords" to searchKeywords,
                        "theme" to "noir",
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "lastScreen" to "Auth",
                        "updatedAt" to FieldValue.serverTimestamp(),
                        "totalChats" to 0,
                        "totalChatsStarted" to 0,
                        "totalLogins" to 1,
                        "totalMessagesSent" to 0,
                        "totalMediaUploaded" to 0,
                        "ludoMatchesPlayed" to 0,
                        "ludoWins" to 0
                    )
                    if (SuperAdminIdentity.isPrimarySuperAdminAuth(firebaseUser)) {
                        userPayload["isAdmin"] = true
                        userPayload["isSuperAdmin"] = true
                    }
                    if (existingUser == null || !existingUser.exists()) {
                        userPayload["createdAt"] = FieldValue.serverTimestamp()
                    }
                    userDocRef.set(userPayload, SetOptions.merge()).await()
                }.onFailure { err ->
                    Log.w(AUTH_TAG, "Non-fatal users/$uid write failed on signup", err)
                    warnings += DiagnosticErrorFormatter.format(err, "Firestore users/$uid write failed")
                }

                runCatching {
                    privateDetailsRef.set(
                        mapOf(
                            "username" to userId,
                            "phoneNumber" to "",
                            "gmail" to "",
                            "emailVerified" to false,
                            "dateOfBirth" to "",
                            "gender" to "",
                            "city" to "",
                            "deviceManufacturer" to device.deviceManufacturer,
                            "deviceModel" to device.deviceModel,
                            "deviceBrand" to device.deviceBrand,
                            "androidVersion" to device.androidVersion,
                            "sdkInt" to device.sdkInt,
                            "locale" to device.locale,
                            "timeZone" to device.timeZone,
                            "appVersion" to device.appVersion,
                            "loginCount" to 1,
                            "lastLoginAt" to FieldValue.serverTimestamp(),
                            "accountCreatedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                }.onFailure { err ->
                    Log.w(AUTH_TAG, "Non-fatal private/details write failed on signup", err)
                    warnings += DiagnosticErrorFormatter.format(err, "Firestore private/details write failed")
                }

                runCatching {
                    sessionRef.set(
                        mapOf(
                            "loggedInAt" to FieldValue.serverTimestamp(),
                            "deviceModel" to device.deviceModel,
                            "androidVersion" to device.androidVersion,
                            "timeZone" to device.timeZone,
                            "locale" to device.locale,
                            "loginMethod" to "signup"
                        ),
                        SetOptions.merge()
                    ).await()
                }.onFailure { err ->
                    Log.w(AUTH_TAG, "Non-fatal session log write failed on signup", err)
                    warnings += DiagnosticErrorFormatter.format(err, "Firestore session log write failed")
                }

                if (warnings.isNotEmpty()) {
                    AuthSyncWarningStore.post(
                        "Account created ($authEmail), but some profile sync writes reported errors:\n" +
                            warnings.joinToString("\n")
                    )
                }

                ActivityLogger.updateActiveUsername(userId)
                ActivityLogger.log(
                    eventType = ActivityLogEvent.SIGN_UP,
                    screen = "Auth",
                    payload = mapOf(
                        "method" to "userid",
                        "username" to userId,
                        "displayName" to displayName,
                        "syncWarnings" to warnings.size
                    ),
                    uidOverride = uid,
                    usernameOverride = userId,
                    dbOverride = db
                )
            }

            AuthOutcome.Success(uid = uid, isNewSignup = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Sign-up failed: ${e.message}")
            ActivityLogger.log(
                eventType = ActivityLogEvent.DB_ERROR,
                screen = "Auth",
                payload = mapOf(
                    "action" to "signup",
                    "errorClass" to e.javaClass.simpleName,
                    "error" to (e.localizedMessage ?: "Sign-up failed")
                ),
                dbOverride = db
            )
            AuthOutcome.Failure("${mapAuthError(e, isSignup = true)}\nEmail: $authEmail")
        }
    }

    suspend fun signInWithUserIdOrGmail(
        db: FirebaseFirestore,
        rawIdentifier: String,
        password: String
    ): AuthOutcome {
        val cleaned = rawIdentifier.trim().lowercase(Locale.US)
        if (cleaned.isEmpty()) {
            return AuthOutcome.Failure("Enter your User ID or verified Gmail.")
        }
        if (password.isEmpty()) {
            return AuthOutcome.Failure("Enter your password.")
        }

        val isDirectEmail = AuthIdentityHelper.isEmailInput(cleaned)
        val normalizedUserId = if (isDirectEmail) null else AuthIdentityHelper.normalizeUserId(cleaned)
        if (!isDirectEmail && (normalizedUserId == null || !ChatSchemaConstants.USERNAME_REGEX.matches(normalizedUserId))) {
            return AuthOutcome.Failure("Enter a valid User ID (3–20 lowercase letters, numbers, underscores) or Gmail.")
        }

        val auth = FirebaseProvider.getAuth().getOrElse { Firebase.auth }
        var storedAuthEmail: String? = null
        var storedPendingEmail: String? = null
        val fallbackPrefixUserId = if (isDirectEmail) {
            AuthIdentityHelper.normalizeUserId(cleaned.substringBefore("@"))
                .takeIf { ChatSchemaConstants.USERNAME_REGEX.matches(it) }
        } else {
            null
        }
        if (!isDirectEmail && normalizedUserId != null) {
            // Check usernames/{userId} inside runCatching with a 3-second timeout.
            // Never abort login if the lookup fails, times out, or does not exist yet.
            val usernameSnap = runCatching {
                withTimeoutOrNull(3_000L) {
                    db.collection("usernames").document(normalizedUserId).get().await()
                }
            }.getOrNull()
            if (usernameSnap != null && usernameSnap.exists()) {
                storedAuthEmail = usernameSnap.getString("authEmail")
                storedPendingEmail = usernameSnap.getString("pendingEmail")
            }
        }

        val candidates = AuthIdentityHelper.buildLoginEmailCandidates(
            rawInput = cleaned,
            storedAuthEmail = storedAuthEmail,
            storedPendingEmail = storedPendingEmail
        ).toMutableList()
        if (candidates.isEmpty()) {
            return AuthOutcome.Failure("Enter a valid User ID or Gmail.")
        }

        val attemptedEmails = mutableListOf<String>()
        var signedInUser: FirebaseUser? = null
        var matchedEmail: String? = null
        var lastException: Exception? = null
        var triedDirectPrefixFallback = false

        var index = 0
        while (index < candidates.size) {
            val candidate = candidates[index]
            index++
            attemptedEmails += candidate
            try {
                // Password is passed unmodified to Firebase Auth.
                val result = auth.signInWithEmailAndPassword(candidate, password).await()
                val user = result.user
                if (user != null) {
                    signedInUser = user
                    matchedEmail = candidate
                    break
                } else {
                    lastException = IllegalStateException("Firebase Auth returned null user for $candidate")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastException = e
                val canTryNext = e is FirebaseAuthInvalidCredentialsException ||
                    e is FirebaseAuthInvalidUserException
                if (!canTryNext) {
                    break
                }
                // If direct Gmail login failed, also check whether a matching User ID handle
                // exists in usernames/{prefix} (e.g. account registered via @<prefix> / @chatapp.local).
                if (isDirectEmail && !triedDirectPrefixFallback && fallbackPrefixUserId != null) {
                    triedDirectPrefixFallback = true
                    val prefixSnap = runCatching {
                        withTimeoutOrNull(3_000L) {
                            db.collection("usernames").document(fallbackPrefixUserId).get().await()
                        }
                    }.getOrNull()
                    if (prefixSnap != null && prefixSnap.exists()) {
                        val prefixAuthEmail = prefixSnap.getString("authEmail")?.trim()?.lowercase(Locale.US)
                        val prefixPendingEmail = prefixSnap.getString("pendingEmail")?.trim()?.lowercase(Locale.US)
                        val extraCandidates = listOfNotNull(
                            prefixAuthEmail?.takeIf { AuthIdentityHelper.isEmailInput(it) },
                            prefixPendingEmail?.takeIf { AuthIdentityHelper.isEmailInput(it) },
                            AuthIdentityHelper.toSyntheticEmail(fallbackPrefixUserId)
                        )
                        for (extra in extraCandidates) {
                            if (extra !in candidates && extra !in attemptedEmails) {
                                candidates.add(extra)
                            }
                        }
                    }
                }
            }
        }

        val firebaseUser = signedInUser
        if (firebaseUser == null) {
            val err = lastException ?: IllegalStateException("Sign-in failed.")
            Log.w(AUTH_TAG, "Sign-in failed for candidates $attemptedEmails: ${err.message}")
            ActivityLogger.log(
                eventType = ActivityLogEvent.LOGIN_FAILED,
                screen = "Auth",
                payload = mapOf(
                    "identifier" to cleaned.take(64),
                    "tried" to attemptedEmails.joinToString(", ").take(180),
                    "errorClass" to err.javaClass.simpleName,
                    "error" to (err.localizedMessage ?: "Sign-in failed")
                ),
                dbOverride = db
            )
            val activeProjectId = runCatching {
                com.google.firebase.FirebaseApp.getInstance().options.projectId
            }.getOrNull().orEmpty()
            val mapped = mapAuthError(err, isSignup = false, isEmailInput = isDirectEmail, projectId = activeProjectId)
            return AuthOutcome.Failure(
                "$mapped\nTried: ${attemptedEmails.joinToString(", ")}"
            )
        }

        val loginMethod = if (isDirectEmail) "gmail" else "userid"
        val normalizedPending = storedPendingEmail?.trim()?.lowercase(Locale.US)
        val promotedUsername = if (!isDirectEmail && matchedEmail != null && matchedEmail == normalizedPending) {
            normalizedUserId
        } else {
            null
        }
        val promotedEmail = if (promotedUsername != null) matchedEmail else null
        val effectiveUserId = normalizedUserId
            ?: matchedEmail?.substringBefore("@")
                ?.let { AuthIdentityHelper.normalizeUserId(it) }
                ?.takeIf { ChatSchemaConstants.USERNAME_REGEX.matches(it) }

        // Ensure users/{uid} and usernames/{userId} exist via SetOptions.merge() and record telemetry
        // inside NonCancellable so navigation never interrupts post-login provisioning.
        withContext(NonCancellable) {
            ensurePostLoginDocuments(
                db = db,
                firebaseUser = firebaseUser,
                userId = effectiveUserId,
                matchedEmail = matchedEmail ?: firebaseUser.email?.trim()?.lowercase(Locale.US).orEmpty(),
                loginMethod = loginMethod,
                promotedUsername = promotedUsername,
                promotedEmail = promotedEmail
            )

            if (!effectiveUserId.isNullOrBlank()) {
                ActivityLogger.updateActiveUsername(effectiveUserId)
            }
            ActivityLogger.log(
                eventType = ActivityLogEvent.LOGIN_SUCCESS,
                screen = "Auth",
                payload = mapOf(
                    "method" to loginMethod,
                    "identifier" to cleaned.take(64)
                ),
                uidOverride = firebaseUser.uid,
                usernameOverride = effectiveUserId,
                dbOverride = db
            )
        }

        return AuthOutcome.Success(uid = firebaseUser.uid, isNewSignup = false)
    }

    suspend fun signInWithGoogleIdToken(
        db: FirebaseFirestore,
        idToken: String,
        fallbackDisplayName: String?,
        fallbackPhotoUrl: String?,
        onStageChange: (String) -> Unit = {}
    ): AuthOutcome {
        return try {
            onStageChange("2/3 Signing into Firebase...")
            val auth = FirebaseProvider.getAuth().getOrElse { Firebase.auth }
            val authResult = auth
                .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                .await()
            val firebaseUser = authResult.user
                ?: return AuthOutcome.Failure("FirebaseAuthException: Google sign-in returned null user.")
            val uid = firebaseUser.uid
            val email = firebaseUser.email?.trim()?.lowercase(Locale.US).orEmpty()
            val displayName = (firebaseUser.displayName ?: fallbackDisplayName)
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)
                ?: email.substringBefore("@").ifBlank { "Morgan User" }
            val photoUrl = (firebaseUser.photoUrl?.toString() ?: fallbackPhotoUrl)
                .orEmpty()
                .take(1000)

            onStageChange("3/3 Loading profile...")
            var isNewGoogleSignup = false
            withContext(NonCancellable) {
                try {
                    withTimeout(10_000L) {
                        val userDocRef = db.collection("users").document(uid)
                        val existingUser = runCatching { userDocRef.get().await() }.getOrNull()

                        if (existingUser != null && existingUser.exists()) {
                            val existingUsername = existingUser.getString("username").orEmpty()
                            ensurePostLoginDocuments(
                                db = db,
                                firebaseUser = firebaseUser,
                                userId = existingUsername.takeIf { it.isNotBlank() },
                                matchedEmail = email,
                                loginMethod = "gmail",
                                promotedUsername = null,
                                promotedEmail = null
                            )
                        } else {
                    isNewGoogleSignup = true
                    val claimedUsername = allocateUniqueUsername(db, email, displayName)
                    val device = DeviceMetadataCollector.collect()
                    val privateDetailsRef = userDocRef.collection("private").document("details")
                    val sessionRef = userDocRef.collection("sessions").document()

                    if (claimedUsername != null) {
                        val lookupEmail = email.ifBlank { AuthIdentityHelper.toSyntheticEmail(claimedUsername) }
                        runCatching {
                            db.collection("usernames").document(claimedUsername).set(
                                mapOf(
                                    "uid" to uid,
                                    "authEmail" to lookupEmail,
                                    "pendingEmail" to null,
                                    "createdAt" to FieldValue.serverTimestamp()
                                ),
                                SetOptions.merge()
                            ).await()
                        }
                    }

                    val googleSearchKeywords = ChatSchemaConstants.buildSearchKeywords(
                        username = claimedUsername.orEmpty(),
                        displayName = displayName
                    )
                    runCatching {
                        userDocRef.set(
                            mapOf(
                                "uid" to uid,
                                "username" to (claimedUsername ?: ""),
                                "displayName" to displayName,
                                "email" to email,
                                "photoURL" to photoUrl,
                                "bio" to "",
                                "statusMessage" to "",
                                "city" to "",
                                "interests" to emptyList<String>(),
                                "searchKeywords" to googleSearchKeywords,
                                "theme" to "noir",
                                "lastSeen" to FieldValue.serverTimestamp(),
                                "lastActiveAt" to FieldValue.serverTimestamp(),
                                "lastScreen" to "Auth",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                                "totalChats" to 0,
                                "totalChatsStarted" to 0,
                                "totalLogins" to 1,
                                "totalMessagesSent" to 0,
                                "totalMediaUploaded" to 0,
                                "ludoMatchesPlayed" to 0,
                                "ludoWins" to 0
                            ),
                            SetOptions.merge()
                        ).await()
                    }
                    runCatching {
                        privateDetailsRef.set(
                            mapOf(
                                "username" to (claimedUsername ?: ""),
                                "phoneNumber" to "",
                                "gmail" to email,
                                "emailVerified" to (email.isNotBlank()),
                                "dateOfBirth" to "",
                                "gender" to "",
                                "city" to "",
                                "deviceManufacturer" to device.deviceManufacturer,
                                "deviceModel" to device.deviceModel,
                                "deviceBrand" to device.deviceBrand,
                                "androidVersion" to device.androidVersion,
                                "sdkInt" to device.sdkInt,
                                "locale" to device.locale,
                                "timeZone" to device.timeZone,
                                "appVersion" to device.appVersion,
                                "loginCount" to 1,
                                "lastLoginAt" to FieldValue.serverTimestamp(),
                                "accountCreatedAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        ).await()
                    }
                    runCatching {
                        sessionRef.set(
                            mapOf(
                                "loggedInAt" to FieldValue.serverTimestamp(),
                                "deviceModel" to device.deviceModel,
                                "androidVersion" to device.androidVersion,
                                "timeZone" to device.timeZone,
                                "locale" to device.locale,
                                "loginMethod" to "gmail"
                            ),
                            SetOptions.merge()
                        ).await()
                    }

                    if (!claimedUsername.isNullOrBlank()) {
                        ActivityLogger.updateActiveUsername(claimedUsername)
                    }
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.SIGN_UP,
                        screen = "Auth",
                        payload = mapOf(
                            "method" to "google",
                            "username" to (claimedUsername ?: ""),
                            "displayName" to displayName
                        ),
                        uidOverride = uid,
                        usernameOverride = claimedUsername,
                        dbOverride = db
                    )
                        }
                    }
                } catch (e: TimeoutCancellationException) {
                    Log.w(AUTH_TAG, "Google post-login profile lookup timed out after 10s", e)
                    AuthSyncWarningStore.post(
                        "Signed in with Google, but profile sync timed out after 10s (${e::class.java.simpleName}: ${e.message})."
                    )
                }
            }

            AuthOutcome.Success(uid = uid, isNewSignup = isNewGoogleSignup)
        } catch (e: TimeoutCancellationException) {
            Log.w(AUTH_TAG, "Google sign-in timed out: ${e.message}", e)
            AuthOutcome.Failure("${e::class.java.simpleName}: ${e.message}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Google sign-in failed: ${e.message}", e)
            ActivityLogger.log(
                eventType = ActivityLogEvent.LOGIN_FAILED,
                screen = "Auth",
                payload = mapOf(
                    "method" to "google",
                    "errorClass" to e.javaClass.simpleName,
                    "error" to (e.localizedMessage ?: "Google sign-in failed")
                ),
                dbOverride = db
            )
            AuthOutcome.Failure("${e::class.java.simpleName}: ${e.message}")
        }
    }

    private suspend fun allocateUniqueUsername(
        db: FirebaseFirestore,
        email: String,
        displayName: String
    ): String? {
        val rawSeed = email.substringBefore("@").ifBlank { displayName }
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .let { base ->
                when {
                    base.length >= 3 -> base.take(15)
                    base.isNotEmpty() -> "${base}_user".take(15)
                    else -> "morgan_user"
                }
            }
        val candidates = listOf(rawSeed) + (1..5).map { attempt ->
            val suffix = (1000 + ((System.currentTimeMillis() + attempt * 97) % 8999)).toString()
            "${rawSeed.take(15)}_$suffix".take(20)
        }
        for (candidate in candidates) {
            if (!ChatSchemaConstants.USERNAME_REGEX.matches(candidate)) continue
            val exists = runCatching {
                db.collection("usernames").document(candidate).get().await().exists()
            }.getOrDefault(true)
            if (!exists) return candidate
        }
        return null
    }

    private suspend fun ensurePostLoginDocuments(
        db: FirebaseFirestore,
        firebaseUser: FirebaseUser,
        userId: String?,
        matchedEmail: String,
        loginMethod: String,
        promotedUsername: String?,
        promotedEmail: String?
    ) {
        val uid = firebaseUser.uid
        val device = DeviceMetadataCollector.collect()
        val userRef = db.collection("users").document(uid)
        val privateRef = userRef.collection("private").document("details")
        val sessionRef = userRef.collection("sessions").document()

        // 1. Ensure usernames/{userId} exists (or update promoted email) via SetOptions.merge()
        val targetUsername = promotedUsername ?: userId
        if (!targetUsername.isNullOrBlank() && ChatSchemaConstants.USERNAME_REGEX.matches(targetUsername)) {
            runCatching {
                val usernameRef = db.collection("usernames").document(targetUsername)
                val existingSnap = runCatching { usernameRef.get().await() }.getOrNull()
                if (existingSnap == null || !existingSnap.exists()) {
                    val effectiveEmail = (promotedEmail ?: matchedEmail)
                        .ifBlank { AuthIdentityHelper.toSyntheticEmail(targetUsername) }
                    usernameRef.set(
                        mapOf(
                            "uid" to uid,
                            "authEmail" to effectiveEmail,
                            "pendingEmail" to null,
                            "createdAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                } else if (promotedUsername != null && promotedEmail != null) {
                    usernameRef.set(
                        mapOf(
                            "authEmail" to promotedEmail,
                            "pendingEmail" to null
                        ),
                        SetOptions.merge()
                    ).await()
                } else if (existingSnap.getString("uid") == uid) {
                    val liveEmail = (matchedEmail.ifBlank { firebaseUser.email.orEmpty() })
                        .trim()
                        .lowercase(Locale.US)
                    val currentStoredEmail = existingSnap.getString("authEmail")?.trim()?.lowercase(Locale.US).orEmpty()
                    if (liveEmail.isNotBlank() && AuthIdentityHelper.isEmailInput(liveEmail) && liveEmail != currentStoredEmail) {
                        usernameRef.set(
                            mapOf(
                                "authEmail" to liveEmail,
                                "pendingEmail" to null
                            ),
                            SetOptions.merge()
                        ).await()
                    }
                }
            }.onFailure { err ->
                Log.w(AUTH_TAG, "Non-fatal usernames/$targetUsername merge skipped on login: ${err.message}")
            }
        }

        // 2. Ensure users/{uid} exists cleanly via SetOptions.merge()
        runCatching {
            val existingUser = runCatching { userRef.get().await() }.getOrNull()
            if (existingUser == null || !existingUser.exists()) {
                val fallbackName = firebaseUser.displayName
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: targetUsername?.ifBlank { null }
                    ?: "Morgan User"
                val safeName = fallbackName.take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)
                val safePhoto = firebaseUser.photoUrl?.toString()?.take(1000).orEmpty()
                val keywords = ChatSchemaConstants.buildSearchKeywords(
                    username = targetUsername.orEmpty(),
                    displayName = safeName
                )
                val newUserPayload = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "username" to targetUsername.orEmpty(),
                    "displayName" to safeName,
                    "photoURL" to safePhoto,
                    "bio" to "",
                    "statusMessage" to "",
                    "city" to "",
                    "interests" to emptyList<String>(),
                    "searchKeywords" to keywords,
                    "theme" to "noir",
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "lastScreen" to "Auth",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "totalChats" to 0,
                    "totalChatsStarted" to 0,
                    "totalLogins" to 1,
                    "totalMessagesSent" to 0,
                    "totalMediaUploaded" to 0,
                    "ludoMatchesPlayed" to 0,
                    "ludoWins" to 0
                )
                if (SuperAdminIdentity.isPrimarySuperAdminAuth(firebaseUser)) {
                    newUserPayload["isAdmin"] = true
                    newUserPayload["isSuperAdmin"] = true
                }
                userRef.set(newUserPayload, SetOptions.merge()).await()
            } else {
                val loginUpdate = mutableMapOf<String, Any>(
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "lastScreen" to "Auth",
                    "totalLogins" to FieldValue.increment(1L)
                )
                if (SuperAdminIdentity.isPrimarySuperAdminAuth(firebaseUser)) {
                    loginUpdate["isAdmin"] = true
                    loginUpdate["isSuperAdmin"] = true
                }
                userRef.set(loginUpdate, SetOptions.merge()).await()
            }
        }.onFailure { err ->
            Log.w(AUTH_TAG, "Non-fatal users/$uid merge skipped on login: ${err.message}")
        }

        // 3. Merge private/details telemetry
        runCatching {
            val privatePayload = mutableMapOf<String, Any>(
                "deviceManufacturer" to device.deviceManufacturer,
                "deviceModel" to device.deviceModel,
                "deviceBrand" to device.deviceBrand,
                "androidVersion" to device.androidVersion,
                "sdkInt" to device.sdkInt,
                "locale" to device.locale,
                "timeZone" to device.timeZone,
                "appVersion" to device.appVersion,
                "loginCount" to FieldValue.increment(1L),
                "lastLoginAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!targetUsername.isNullOrBlank()) {
                privatePayload["username"] = targetUsername
            }
            if (promotedEmail != null) {
                privatePayload["gmail"] = promotedEmail
                privatePayload["emailVerified"] = true
            }
            privateRef.set(privatePayload, SetOptions.merge()).await()
        }.onFailure { err ->
            Log.w(AUTH_TAG, "Non-fatal private/details merge skipped on login: ${err.message}")
        }

        // 4. Write session log
        runCatching {
            sessionRef.set(
                mapOf(
                    "loggedInAt" to FieldValue.serverTimestamp(),
                    "deviceModel" to device.deviceModel,
                    "androidVersion" to device.androidVersion,
                    "timeZone" to device.timeZone,
                    "locale" to device.locale,
                    "loginMethod" to loginMethod
                ),
                SetOptions.merge()
            ).await()
        }.onFailure { err ->
            Log.w(AUTH_TAG, "Non-fatal session log write skipped on login: ${err.message}")
        }
    }

    suspend fun requestGmailVerification(
        db: FirebaseFirestore,
        username: String,
        rawGmail: String,
        reauthPassword: String? = null
    ): GmailVerifyOutcome {
        val currentUser = Firebase.auth.currentUser
            ?: return GmailVerifyOutcome.Failure("Sign in again to verify your Gmail.")
        val normalizedGmail = rawGmail.trim().lowercase(Locale.US)
        if (!normalizedGmail.contains("@") || !normalizedGmail.contains(".") || normalizedGmail.length !in 5..254) {
            return GmailVerifyOutcome.Failure("Enter a valid Gmail address before verifying.")
        }

        return try {
            if (!reauthPassword.isNullOrEmpty()) {
                val activeEmail = currentUser.email
                    ?: return GmailVerifyOutcome.Failure("Current login email unavailable for re-authentication.")
                val credential = EmailAuthProvider.getCredential(activeEmail, reauthPassword)
                currentUser.reauthenticate(credential).await()
            }

            currentUser.verifyBeforeUpdateEmail(normalizedGmail).await()

            val normalizedUsername = ChatSchemaConstants.normalizeUsername(username)
            val batch = db.batch()
            if (ChatSchemaConstants.USERNAME_REGEX.matches(normalizedUsername)) {
                batch.update(
                    db.collection("usernames").document(normalizedUsername),
                    mapOf("pendingEmail" to normalizedGmail)
                )
            }
            batch.set(
                db.collection("users").document(currentUser.uid).collection("private").document("details"),
                mapOf(
                    "gmail" to normalizedGmail,
                    "emailVerified" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            batch.commit().await()

            ActivityLogger.log(
                eventType = ActivityLogEvent.GMAIL_VERIFY_SENT,
                screen = "Profile",
                payload = mapOf("gmail" to normalizedGmail),
                uidOverride = currentUser.uid,
                usernameOverride = normalizedUsername,
                dbOverride = db
            )

            GmailVerifyOutcome.VerificationSent(normalizedGmail)
        } catch (e: CancellationException) {
            throw e
        } catch (_: FirebaseAuthRecentLoginRequiredException) {
            GmailVerifyOutcome.RequiresReauth
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Gmail verification request failed: ${e.message}")
            GmailVerifyOutcome.Failure(mapAuthError(e, isSignup = false))
        }
    }

    suspend fun checkGmailVerificationStatus(
        db: FirebaseFirestore,
        username: String,
        savedGmail: String
    ): GmailVerifyOutcome {
        val currentUser = Firebase.auth.currentUser
            ?: return GmailVerifyOutcome.Failure("You are signed out.")
        return try {
            currentUser.reload().await()
            val refreshedUser = Firebase.auth.currentUser ?: currentUser
            val activeAuthEmail = refreshedUser.email?.trim()?.lowercase(Locale.US).orEmpty()
            val targetGmail = savedGmail.trim().lowercase(Locale.US)
            val isVerified = refreshedUser.isEmailVerified &&
                activeAuthEmail.isNotBlank() &&
                !activeAuthEmail.endsWith("@${ChatSchemaConstants.INTERNAL_AUTH_DOMAIN}") &&
                (targetGmail.isBlank() || activeAuthEmail == targetGmail)

            val batch = db.batch()
            val privateUpdate = mutableMapOf<String, Any>(
                "emailVerified" to isVerified,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isVerified && activeAuthEmail.isNotBlank()) {
                privateUpdate["gmail"] = activeAuthEmail
            }
            batch.set(
                db.collection("users").document(refreshedUser.uid).collection("private").document("details"),
                privateUpdate,
                SetOptions.merge()
            )

            val normalizedUsername = ChatSchemaConstants.normalizeUsername(username)
            if (isVerified && ChatSchemaConstants.USERNAME_REGEX.matches(normalizedUsername) && activeAuthEmail.isNotBlank()) {
                batch.update(
                    db.collection("usernames").document(normalizedUsername),
                    mapOf(
                        "authEmail" to activeAuthEmail,
                        "pendingEmail" to null
                    )
                )
            }
            batch.commit().await()

            if (isVerified) {
                ActivityLogger.log(
                    eventType = ActivityLogEvent.GMAIL_VERIFIED,
                    screen = "Profile",
                    payload = mapOf("gmail" to activeAuthEmail),
                    uidOverride = refreshedUser.uid,
                    usernameOverride = normalizedUsername,
                    dbOverride = db
                )
            }

            GmailVerifyOutcome.StatusUpdated(
                isVerified = isVerified,
                activeAuthEmail = activeAuthEmail
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Status check failed: ${e.message}")
            GmailVerifyOutcome.Failure(e.localizedMessage ?: "Couldn't refresh verification status.")
        }
    }

    /**
     * Re-authenticates the signed-in Firebase Auth user with [currentPassword] and updates
     * their Firebase Auth password to [newPassword]. Passwords are NEVER logged or stored in Firestore.
     */
    suspend fun changeCurrentUserPassword(
        db: FirebaseFirestore?,
        currentPassword: String,
        newPassword: String
    ): Result<Unit> {
        val currentUser = Firebase.auth.currentUser
            ?: return Result.failure(IllegalStateException("You must be signed in to change your password."))
        val activeEmail = currentUser.email?.trim()?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Account email is unavailable for password re-authentication."))
        if (currentPassword.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your current password."))
        }
        if (newPassword.length < ChatSchemaConstants.MIN_PASSWORD_LENGTH) {
            return Result.failure(
                IllegalArgumentException("New password must be at least ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} characters.")
            )
        }
        if (newPassword == currentPassword) {
            return Result.failure(IllegalArgumentException("Choose a new password different from your current password."))
        }

        return try {
            val credential = EmailAuthProvider.getCredential(activeEmail, currentPassword)
            currentUser.reauthenticate(credential).await()
            currentUser.updatePassword(newPassword).await()

            ActivityLogger.log(
                eventType = ActivityLogEvent.ADMIN_PASSWORD_CHANGED,
                screen = "AdminPanel",
                payload = mapOf("status" to "updated"),
                uidOverride = currentUser.uid,
                dbOverride = db
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Password update failed: ${e.message}")
            Result.failure(Exception(mapAuthError(e, isSignup = false)))
        }
    }

    /**
     * Links or updates an Email/Password credential for a Google Sign-In user so they can log in
     * via either User ID + Password or Google Sign-In on the exact same Firebase Auth account,
     * and optionally updates their username and private date of birth.
     * Passwords are handled exclusively by Firebase Authentication and are NEVER stored in Firestore or logs.
     */
    suspend fun updateGoogleAccountAndSetPassword(
        db: FirebaseFirestore,
        newPassword: String,
        confirmPassword: String,
        rawUsername: String,
        rawDateOfBirth: String,
        currentDisplayName: String,
        existingUsername: String,
        currentCity: String = "",
        currentInterests: List<String> = emptyList()
    ): Result<String> {
        val currentUser = Firebase.auth.currentUser
            ?: return Result.failure(IllegalStateException("You must be signed in to update your account."))
        val activeEmail = currentUser.email?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Your Google account email is unavailable."))

        if (newPassword.length < ChatSchemaConstants.MIN_PASSWORD_LENGTH) {
            return Result.failure(
                IllegalArgumentException("Password must be at least ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} characters.")
            )
        }
        if (newPassword != confirmPassword) {
            return Result.failure(IllegalArgumentException("Passwords do not match."))
        }

        val cleanedUsernameInput = rawUsername.trim()
        val normalizedNewUsername: String? = if (cleanedUsernameInput.isNotEmpty()) {
            val candidate = AuthIdentityHelper.normalizeUserId(cleanedUsernameInput)
            if (!ChatSchemaConstants.USERNAME_REGEX.matches(candidate)) {
                return Result.failure(
                    IllegalArgumentException("User ID must be 3–20 lowercase letters, numbers, or underscores.")
                )
            }
            candidate
        } else {
            null
        }

        val cleanDob = rawDateOfBirth.trim().take(20)

        // Pre-validate username availability BEFORE modifying Firebase Auth credentials.
        var newUsernameDocExists = false
        if (normalizedNewUsername != null) {
            try {
                val snap = db.collection("usernames").document(normalizedNewUsername).get().await()
                if (snap.exists()) {
                    val ownerUid = snap.getString("uid").orEmpty()
                    if (ownerUid.isNotBlank() && ownerUid != currentUser.uid) {
                        return Result.failure(
                            IllegalArgumentException("User ID @$normalizedNewUsername is already taken. Choose another one.")
                        )
                    }
                    newUsernameDocExists = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Username availability check failed: ${e.message}")
                return Result.failure(Exception("Couldn't verify User ID availability. Please check your connection and try again."))
            }
        }

        return try {
            runCatching { currentUser.reload().await() }
            val refreshedUser = FirebaseProvider.getAuth().getOrElse { Firebase.auth }.currentUser ?: currentUser
            var hasPasswordProvider = refreshedUser.providerData.any {
                it.providerId == EmailAuthProvider.PROVIDER_ID
            }
            if (!hasPasswordProvider) {
                val credential = EmailAuthProvider.getCredential(activeEmail, newPassword)
                try {
                    refreshedUser.linkWithCredential(credential).await()
                } catch (collision: FirebaseAuthUserCollisionException) {
                    // Provider may already be linked on the server while cached providerData was stale.
                    runCatching { refreshedUser.reload().await() }
                    val nowHasPassword = refreshedUser.providerData.any {
                        it.providerId == EmailAuthProvider.PROVIDER_ID
                    }
                    if (nowHasPassword) {
                        hasPasswordProvider = true
                        refreshedUser.updatePassword(newPassword).await()
                    } else {
                        throw collision
                    }
                }
            } else {
                refreshedUser.updatePassword(newPassword).await()
            }
            runCatching { refreshedUser.reload().await() }

            val syncWarnings = mutableListOf<String>()
            withContext(NonCancellable) {
                val cleanExisting = AuthIdentityHelper.normalizeUserId(existingUsername)
                    .takeIf { ChatSchemaConstants.USERNAME_REGEX.matches(it) }
                val effectiveUsername = normalizedNewUsername ?: cleanExisting

                // 1. Write/update usernames/{effectiveUsername} so User ID + Password login maps to activeEmail
                if (effectiveUsername != null) {
                    runCatching {
                        val usernameRef = db.collection("usernames").document(effectiveUsername)
                        val existsOwnedByMe = if (effectiveUsername == normalizedNewUsername) {
                            newUsernameDocExists
                        } else {
                            val existingSnap = usernameRef.get().await()
                            existingSnap.exists() && existingSnap.getString("uid") == currentUser.uid
                        }
                        if (existsOwnedByMe) {
                            usernameRef.update(
                                mapOf(
                                    "authEmail" to activeEmail,
                                    "pendingEmail" to null
                                )
                            ).await()
                        } else {
                            usernameRef.set(
                                mapOf(
                                    "uid" to currentUser.uid,
                                    "authEmail" to activeEmail,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }.onFailure { err ->
                        Log.w(AUTH_TAG, "Failed syncing usernames/$effectiveUsername: ${err.message}")
                        syncWarnings += "User ID directory sync failed"
                    }
                }

                // 2. Update users/{uid} with new username + searchKeywords if entered
                if (normalizedNewUsername != null) {
                    runCatching {
                        val safeDisplayName = currentDisplayName.trim().ifBlank { normalizedNewUsername }
                        val keywords = ChatSchemaConstants.buildSearchKeywords(
                            username = normalizedNewUsername,
                            displayName = safeDisplayName,
                            city = currentCity,
                            interests = currentInterests
                        )
                        db.collection("users").document(currentUser.uid)
                            .set(
                                mapOf(
                                    "username" to normalizedNewUsername,
                                    "searchKeywords" to keywords,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                ),
                                SetOptions.merge()
                            )
                            .await()
                        ActivityLogger.updateActiveUsername(normalizedNewUsername)
                    }.onFailure { err ->
                        Log.w(AUTH_TAG, "Failed updating users/${currentUser.uid} username: ${err.message}")
                        syncWarnings += "Profile username update failed"
                    }
                }

                // 3. Update users/{uid}/private/details (whitelisted fields only; never store passwords)
                val privateUpdates = mutableMapOf<String, Any>(
                    "gmail" to activeEmail,
                    "emailVerified" to currentUser.isEmailVerified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (normalizedNewUsername != null) {
                    privateUpdates["username"] = normalizedNewUsername
                }
                if (cleanDob.isNotEmpty()) {
                    privateUpdates["dateOfBirth"] = cleanDob
                }
                runCatching {
                    db.collection("users").document(currentUser.uid)
                        .collection("private").document("details")
                        .set(privateUpdates, SetOptions.merge())
                        .await()
                }.onFailure { err ->
                    Log.w(AUTH_TAG, "Failed updating private/details: ${err.message}")
                    syncWarnings += "Private details update failed"
                }

                ActivityLogger.log(
                    eventType = ActivityLogEvent.PROFILE_UPDATED,
                    screen = "Profile",
                    payload = mapOf(
                        "passwordLinked" to !hasPasswordProvider,
                        "passwordUpdated" to true,
                        "usernameUpdated" to (normalizedNewUsername != null),
                        "dobUpdated" to cleanDob.isNotEmpty()
                    ),
                    uidOverride = currentUser.uid,
                    usernameOverride = effectiveUsername.orEmpty(),
                    dbOverride = db
                )
            }

            val baseMsg = if (!hasPasswordProvider) {
                "Login password set! You can now sign in with Google or your User ID & password."
            } else {
                "Account & login password updated."
            }
            if (syncWarnings.isNotEmpty()) {
                Result.success("$baseMsg (Note: ${syncWarnings.joinToString(", ")}.)")
            } else {
                Result.success(baseMsg)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(
                IllegalStateException("For security, please sign out and sign back in with Google before updating your password.")
            )
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Google account password setup failed: ${e.message}")
            Result.failure(Exception(mapAuthError(e, isSignup = false)))
        }
    }

    /**
     * Sends a Firebase Auth password reset email for a Gmail address or a User ID that has a
     * verified/linked real email. For Google-only accounts, completing the reset link also
     * enables Email/Password login on the active Firebase project.
     */
    suspend fun sendPasswordReset(
        db: FirebaseFirestore,
        rawIdentifier: String
    ): Result<String> {
        val cleaned = rawIdentifier.trim().lowercase(Locale.US)
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your Gmail address or User ID first."))
        }

        val targetEmail: String = if (AuthIdentityHelper.isEmailInput(cleaned)) {
            if (cleaned.endsWith("@${ChatSchemaConstants.INTERNAL_AUTH_DOMAIN}")) {
                return Result.failure(
                    IllegalArgumentException("Password reset emails can only be sent to a real Gmail address.")
                )
            }
            cleaned
        } else {
            val normalizedUserId = AuthIdentityHelper.normalizeUserId(cleaned)
            if (!ChatSchemaConstants.USERNAME_REGEX.matches(normalizedUserId)) {
                return Result.failure(
                    IllegalArgumentException("Enter your Gmail address or a valid User ID to reset your password.")
                )
            }
            val snap = runCatching {
                withTimeoutOrNull(4_000L) {
                    db.collection("usernames").document(normalizedUserId).get().await()
                }
            }.getOrNull()
            val linkedEmail = listOfNotNull(
                snap?.getString("authEmail")?.trim()?.lowercase(Locale.US),
                snap?.getString("pendingEmail")?.trim()?.lowercase(Locale.US)
            ).firstOrNull { email ->
                AuthIdentityHelper.isEmailInput(email) &&
                    !email.endsWith("@${ChatSchemaConstants.INTERNAL_AUTH_DOMAIN}")
            }
            linkedEmail ?: return Result.failure(
                IllegalStateException(
                    "No linked Gmail found for @$normalizedUserId. Enter your Gmail directly or sign in with Google."
                )
            )
        }

        return try {
            val auth = FirebaseProvider.getAuth().getOrElse { Firebase.auth }
            auth.sendPasswordResetEmail(targetEmail).await()
            val projectId = runCatching {
                com.google.firebase.FirebaseApp.getInstance().options.projectId
            }.getOrNull().orEmpty()
            val suffix = if (projectId.isNotBlank()) " (Project: $projectId)" else ""
            Result.success(
                "Password reset link sent to $targetEmail$suffix. Check Inbox/Spam, set a new password, then log in."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Password reset email failed for $targetEmail: ${e.message}")
            Result.failure(Exception(mapAuthError(e, isSignup = false, isEmailInput = true)))
        }
    }

    private fun mapAuthError(
        error: Exception,
        isSignup: Boolean,
        isEmailInput: Boolean = false,
        projectId: String = ""
    ): String {
        val exact = DiagnosticErrorFormatter.format(error)
        if (error is FirebaseAuthUserCollisionException) {
            val hint = if (isSignup) {
                "That User ID is already registered. Choose another one."
            } else {
                "That Gmail address is already linked to another account."
            }
            return "$hint\n($exact)"
        }
        if (error is FirebaseAuthException) {
            val hint = when (error.errorCode) {
                "ERROR_OPERATION_NOT_ALLOWED" ->
                    "Email/Password sign-in is disabled in Firebase Console (Authentication → Sign-in method)."
                "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                    if (isEmailInput) {
                        val projectNote = if (projectId.isNotBlank()) " on $projectId" else ""
                        "Incorrect password, or no Email/Password login is set for this Gmail$projectNote yet. " +
                            "If you signed up with Google, tap 'Continue with Google' (then Profile → Set Login Password) or tap 'Reset Password'."
                    } else {
                        "Incorrect User ID/Gmail or password."
                    }
                "ERROR_USER_NOT_FOUND" ->
                    "No account found with those credentials."
                "ERROR_WEAK_PASSWORD" ->
                    "Password is too weak (min 6 characters)."
                "ERROR_INVALID_EMAIL" ->
                    "Invalid email address format."
                "ERROR_TOO_MANY_REQUESTS" ->
                    "Too many attempts — wait a moment and retry."
                "ERROR_NETWORK_REQUEST_FAILED" ->
                    "Network error — check internet connection."
                else -> null
            }
            return if (hint != null) "$hint\n($exact)" else exact
        }
        return exact
    }
}

fun signOutUser(
    scope: CoroutineScope,
    beforeSignOut: suspend () -> Unit = {},
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            val authInstance = FirebaseProvider.getAuth().getOrElse { Firebase.auth }
            val activeUid = runCatching { authInstance.currentUser?.uid }.getOrNull()
            if (!activeUid.isNullOrBlank()) {
                ActivityLogger.logAndAwait(
                    eventType = ActivityLogEvent.LOGOUT,
                    screen = "Profile",
                    uidOverride = activeUid
                )
            }
            runCatching { beforeSignOut() }
                .onFailure { err -> Log.w(AUTH_TAG, "Pre-sign-out cleanup warning: ${err.message}") }
            try {
                authInstance.signOut()
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Sign-out error: ${e.message}")
            } finally {
                ActivityLogger.updateActiveUsername("")
                onSignOutComplete()
            }
        }
    }
}
