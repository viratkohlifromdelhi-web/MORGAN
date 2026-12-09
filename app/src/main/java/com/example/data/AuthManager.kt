package com.example.data

import android.util.Log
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
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

private const val AUTH_TAG = "MorganAuth"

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
        val userId = ChatSchemaConstants.normalizeUsername(rawUserId)
        if (!ChatSchemaConstants.USERNAME_REGEX.matches(userId)) {
            return AuthOutcome.Failure("User ID must be 3–20 characters using only lowercase letters, numbers, or underscores.")
        }
        if (password.length < ChatSchemaConstants.MIN_PASSWORD_LENGTH) {
            return AuthOutcome.Failure("Password must be at least ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} characters.")
        }
        val displayName = rawDisplayName.trim()
            .ifBlank { userId }
            .take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)

        val authEmail = ChatSchemaConstants.syntheticAuthEmail(userId)

        return try {
            // 1. Create Firebase Auth account FIRST so request.auth != null is guaranteed before any Firestore write.
            // Duplicate User IDs are detected natively via FirebaseAuthUserCollisionException rather than blocking
            // signup on an unauthenticated Firestore read.
            val authResult = Firebase.auth
                .createUserWithEmailAndPassword(authEmail, password)
                .await()
            val firebaseUser = authResult.user
                ?: return AuthOutcome.Failure("FirebaseAuthException: Account creation returned null user.")
            val uid = firebaseUser.uid

            runCatching {
                firebaseUser.updateProfile(
                    userProfileChangeRequest { this.displayName = displayName }
                ).await()
            }

            // 2. Now that request.auth != null, verify username availability and atomically write profile records.
            val usernameDocRef = db.collection("usernames").document(userId)
            val existingUsername = try {
                usernameDocRef.get().await()
            } catch (lookupErr: Exception) {
                runCatching { firebaseUser.delete().await() }
                return AuthOutcome.Failure(
                    DiagnosticErrorFormatter.format(lookupErr, "Firestore usernames/$userId check failed after Auth creation")
                )
            }
            if (existingUsername.exists()) {
                runCatching { firebaseUser.delete().await() }
                return AuthOutcome.Failure("User ID @$userId is already taken. Try another one.")
            }

            val device = DeviceMetadataCollector.collect()
            val userDocRef = db.collection("users").document(uid)
            val privateDetailsRef = userDocRef.collection("private").document("details")
            val sessionRef = userDocRef.collection("sessions").document()

            val batch = db.batch()
            batch.set(
                usernameDocRef,
                mapOf(
                    "uid" to uid,
                    "authEmail" to authEmail,
                    "pendingEmail" to null,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            val searchKeywords = ChatSchemaConstants.buildSearchKeywords(
                username = userId,
                displayName = displayName
            )
            batch.set(
                userDocRef,
                mapOf(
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
            )
            batch.set(
                privateDetailsRef,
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
                )
            )
            batch.set(
                sessionRef,
                mapOf(
                    "loggedInAt" to FieldValue.serverTimestamp(),
                    "deviceModel" to device.deviceModel,
                    "androidVersion" to device.androidVersion,
                    "timeZone" to device.timeZone,
                    "locale" to device.locale,
                    "loginMethod" to "signup"
                )
            )

            try {
                batch.commit().await()
            } catch (writeErr: Exception) {
                Log.e(AUTH_TAG, "Failed to initialize Firestore records after signup", writeErr)
                runCatching { firebaseUser.delete().await() }
                return AuthOutcome.Failure(
                    DiagnosticErrorFormatter.format(writeErr, "Firestore profile write failed during signup")
                )
            }

            ActivityLogger.updateActiveUsername(userId)
            ActivityLogger.log(
                eventType = ActivityLogEvent.SIGN_UP,
                screen = "Auth",
                payload = mapOf(
                    "method" to "userid",
                    "username" to userId,
                    "displayName" to displayName
                ),
                uidOverride = uid,
                usernameOverride = userId,
                dbOverride = db
            )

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
            AuthOutcome.Failure(mapAuthError(e, isSignup = true))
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

        return try {
            val loginMethod: String
            var promotedUsername: String? = null
            var promotedEmail: String? = null
            var resolvedUsernameForRecord: String? = null

            val firebaseUser: FirebaseUser = if (cleaned.contains("@")) {
                loginMethod = "gmail"
                val result = Firebase.auth.signInWithEmailAndPassword(cleaned, password).await()
                result.user ?: return AuthOutcome.Failure("Sign-in failed. Please try again.")
            } else {
                loginMethod = "userid"
                val userId = ChatSchemaConstants.normalizeUsername(cleaned)
                if (!ChatSchemaConstants.USERNAME_REGEX.matches(userId)) {
                    return AuthOutcome.Failure("Enter a valid User ID (3–20 lowercase letters, numbers, underscores) or Gmail.")
                }
                resolvedUsernameForRecord = userId

                val usernameSnap = db.collection("usernames").document(userId).get().await()
                if (!usernameSnap.exists()) {
                    return AuthOutcome.Failure("No Morgan account found for @$userId.")
                }
                val authEmail = usernameSnap.getString("authEmail")
                    ?.trim()
                    ?.lowercase(Locale.US)
                    ?.takeIf { it.isNotBlank() }
                    ?: ChatSchemaConstants.syntheticAuthEmail(userId)
                val pendingEmail = usernameSnap.getString("pendingEmail")
                    ?.trim()
                    ?.lowercase(Locale.US)
                    ?.takeIf { it.isNotBlank() }

                try {
                    val result = Firebase.auth.signInWithEmailAndPassword(authEmail, password).await()
                    result.user ?: return AuthOutcome.Failure("Sign-in failed. Please try again.")
                } catch (primaryErr: Exception) {
                    val shouldRetryPending = !pendingEmail.isNullOrBlank() &&
                        pendingEmail != authEmail &&
                        (primaryErr is FirebaseAuthInvalidCredentialsException ||
                            primaryErr is FirebaseAuthInvalidUserException)
                    if (!shouldRetryPending) throw primaryErr

                    // User clicked their optional Gmail verification link while logged out — retry with pendingEmail
                    val retryResult = Firebase.auth
                        .signInWithEmailAndPassword(pendingEmail!!, password)
                        .await()
                    promotedUsername = userId
                    promotedEmail = pendingEmail
                    retryResult.user ?: return AuthOutcome.Failure("Sign-in failed. Please try again.")
                }
            }

            // Record login telemetry, increment loginCount, and promote pendingEmail if verified
            recordLoginMetadata(
                db = db,
                firebaseUser = firebaseUser,
                loginMethod = loginMethod,
                resolvedUsername = resolvedUsernameForRecord,
                promotedUsername = promotedUsername,
                promotedEmail = promotedEmail
            )

            if (!resolvedUsernameForRecord.isNullOrBlank()) {
                ActivityLogger.updateActiveUsername(resolvedUsernameForRecord)
            }
            ActivityLogger.log(
                eventType = ActivityLogEvent.LOGIN_SUCCESS,
                screen = "Auth",
                payload = mapOf(
                    "method" to loginMethod,
                    "identifier" to cleaned.take(64)
                ),
                uidOverride = firebaseUser.uid,
                usernameOverride = resolvedUsernameForRecord,
                dbOverride = db
            )

            AuthOutcome.Success(uid = firebaseUser.uid, isNewSignup = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Sign-in failed: ${e.message}")
            ActivityLogger.log(
                eventType = ActivityLogEvent.LOGIN_FAILED,
                screen = "Auth",
                payload = mapOf(
                    "identifier" to cleaned.take(64),
                    "errorClass" to e.javaClass.simpleName,
                    "error" to (e.localizedMessage ?: "Sign-in failed")
                ),
                dbOverride = db
            )
            AuthOutcome.Failure(mapAuthError(e, isSignup = false))
        }
    }

    suspend fun signInWithGoogleIdToken(
        db: FirebaseFirestore,
        idToken: String,
        fallbackDisplayName: String?,
        fallbackPhotoUrl: String?
    ): AuthOutcome {
        return try {
            val authResult = Firebase.auth
                .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                .await()
            val firebaseUser = authResult.user
                ?: return AuthOutcome.Failure("Google sign-in failed. Please try again.")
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

            val userDocRef = db.collection("users").document(uid)
            val existingUser = runCatching { userDocRef.get().await() }.getOrNull()

            if (existingUser != null && existingUser.exists()) {
                val existingUsername = existingUser.getString("username").orEmpty()
                recordLoginMetadata(
                    db = db,
                    firebaseUser = firebaseUser,
                    loginMethod = "gmail",
                    resolvedUsername = existingUsername.takeIf { it.isNotBlank() },
                    promotedUsername = null,
                    promotedEmail = null
                )
                return AuthOutcome.Success(uid = uid, isNewSignup = false)
            }

            // First-time Google Sign-In: allocate a unique valid @username and initialize records
            val claimedUsername = allocateUniqueUsername(db, email, displayName)
            val device = DeviceMetadataCollector.collect()
            val privateDetailsRef = userDocRef.collection("private").document("details")
            val sessionRef = userDocRef.collection("sessions").document()

            val batch = db.batch()
            if (claimedUsername != null) {
                val lookupEmail = email.ifBlank { ChatSchemaConstants.syntheticAuthEmail(claimedUsername) }
                batch.set(
                    db.collection("usernames").document(claimedUsername),
                    mapOf(
                        "uid" to uid,
                        "authEmail" to lookupEmail,
                        "pendingEmail" to null,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val googleSearchKeywords = ChatSchemaConstants.buildSearchKeywords(
                username = claimedUsername.orEmpty(),
                displayName = displayName
            )
            batch.set(
                userDocRef,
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
                )
            )
            batch.set(
                privateDetailsRef,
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
                )
            )
            batch.set(
                sessionRef,
                mapOf(
                    "loggedInAt" to FieldValue.serverTimestamp(),
                    "deviceModel" to device.deviceModel,
                    "androidVersion" to device.androidVersion,
                    "timeZone" to device.timeZone,
                    "locale" to device.locale,
                    "loginMethod" to "gmail"
                )
            )
            batch.commit().await()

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

            AuthOutcome.Success(uid = uid, isNewSignup = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Google sign-in failed: ${e.message}")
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
            AuthOutcome.Failure(mapAuthError(e, isSignup = false))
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

    private suspend fun recordLoginMetadata(
        db: FirebaseFirestore,
        firebaseUser: FirebaseUser,
        loginMethod: String,
        resolvedUsername: String?,
        promotedUsername: String?,
        promotedEmail: String?
    ) {
        val uid = firebaseUser.uid
        val device = DeviceMetadataCollector.collect()
        try {
            val userRef = db.collection("users").document(uid)
            val privateRef = userRef.collection("private").document("details")
            val sessionRef = userRef.collection("sessions").document()

            val batch = db.batch()
            if (promotedUsername != null && promotedEmail != null) {
                batch.update(
                    db.collection("usernames").document(promotedUsername),
                    mapOf(
                        "authEmail" to promotedEmail,
                        "pendingEmail" to null
                    )
                )
            }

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
            if (!resolvedUsername.isNullOrBlank()) {
                privatePayload["username"] = resolvedUsername
            }
            if (promotedEmail != null) {
                privatePayload["gmail"] = promotedEmail
                privatePayload["emailVerified"] = true
            }
            batch.set(privateRef, privatePayload, SetOptions.merge())

            batch.set(
                sessionRef,
                mapOf(
                    "loggedInAt" to FieldValue.serverTimestamp(),
                    "deviceModel" to device.deviceModel,
                    "androidVersion" to device.androidVersion,
                    "timeZone" to device.timeZone,
                    "locale" to device.locale,
                    "loginMethod" to loginMethod
                )
            )
            batch.commit().await()

            runCatching {
                userRef.set(
                    mapOf(
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "lastScreen" to "Auth",
                        "totalLogins" to FieldValue.increment(1L)
                    ),
                    SetOptions.merge()
                ).await()
            }
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Non-fatal login telemetry write skipped: ${e.message}")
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

    private fun mapAuthError(error: Exception, isSignup: Boolean): String {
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
                    "Incorrect User ID/Gmail or password."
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
    beforeSignOut: () -> Unit = {},
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            val activeUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
            if (!activeUid.isNullOrBlank()) {
                ActivityLogger.log(
                    eventType = ActivityLogEvent.LOGOUT,
                    screen = "Profile",
                    uidOverride = activeUid
                )
            }
            beforeSignOut()
            try {
                Firebase.auth.signOut()
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Sign-out error: ${e.message}")
            } finally {
                ActivityLogger.updateActiveUsername("")
                onSignOutComplete()
            }
        }
    }
}
