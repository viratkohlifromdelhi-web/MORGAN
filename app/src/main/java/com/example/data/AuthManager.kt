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
import kotlinx.coroutines.withContext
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
        confirmPassword: String,
        rawDisplayName: String
    ): AuthOutcome {
        val userId = AuthIdentityHelper.normalizeUserId(rawUserId)
        if (!ChatSchemaConstants.USERNAME_REGEX.matches(userId)) {
            return AuthOutcome.Failure(
                "Username must be 3–24 characters using only lowercase letters, numbers, or underscores."
            )
        }
        if (password.length < ChatSchemaConstants.MIN_PASSWORD_LENGTH) {
            return AuthOutcome.Failure(
                "Password must be at least ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} characters."
            )
        }
        if (password != confirmPassword) {
            return AuthOutcome.Failure("Password and Confirm Password do not match.")
        }
        val displayName = rawDisplayName.trim()
            .ifBlank { userId }
            .take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)

        // 1. Check usernames/{username} first (respecting deletedAccounts so deleted usernames can be reclaimed).
        val usernameDocRef = db.collection("usernames").document(userId)
        val existingUsernameSnap = runCatching {
            withTimeoutOrNull(4_000L) { usernameDocRef.get().await() }
        }.getOrNull()
        if (existingUsernameSnap != null && existingUsernameSnap.exists()) {
            val ownerUid = existingUsernameSnap.getString("uid").orEmpty()
            val ownerDeleted = if (ownerUid.isNotBlank()) {
                runCatching {
                    withTimeoutOrNull(3_000L) {
                        db.collection("deletedAccounts").document(ownerUid).get().await().exists()
                    }
                }.getOrDefault(false) ?: false
            } else {
                false
            }
            if (!ownerDeleted) {
                return AuthOutcome.Failure("Username is already taken.")
            }
        }

        val auth = FirebaseProvider.getAuth().getOrElse { Firebase.auth }
        var actualAuthEmail = AuthIdentityHelper.toSyntheticEmail(userId)

        return try {
            // 2. Create Firebase Auth account silently. If the base synthetic email collided
            // with an orphaned/deleted Firebase Auth record while usernames/{username} is free,
            // automatically retry with a disambiguated synthetic email.
            val authResult = try {
                auth.createUserWithEmailAndPassword(actualAuthEmail, password).await()
            } catch (_: FirebaseAuthUserCollisionException) {
                val suffix = (System.currentTimeMillis() % 100000L).toString()
                actualAuthEmail = "${userId}_$suffix@${ChatSchemaConstants.INTERNAL_AUTH_DOMAIN}"
                auth.createUserWithEmailAndPassword(actualAuthEmail, password).await()
            }

            val firebaseUser = authResult.user
                ?: return AuthOutcome.Failure("Account creation returned null user.")
            val uid = firebaseUser.uid

            withContext(NonCancellable) {
                // Force-refresh the Auth ID token before running any Firestore writes
                // so Cloud Firestore Security Rules immediately see request.auth.uid & token claims.
                runCatching { firebaseUser.getIdToken(true).await() }
                    .onFailure { err ->
                        Log.w(AUTH_TAG, "ID token refresh warning after signup: ${err.message}")
                    }

                runCatching {
                    firebaseUser.updateProfile(
                        userProfileChangeRequest { this.displayName = displayName }
                    ).await()
                }

                val device = DeviceMetadataCollector.collect()
                val userDocRef = db.collection("users").document(uid)
                val privateDetailsRef = userDocRef.collection("private").document("details")
                val privateCredentialsRef = userDocRef.collection("private").document("credentials")
                val sessionRef = userDocRef.collection("sessions").document()
                val searchKeywords = ChatSchemaConstants.buildSearchKeywords(
                    username = userId,
                    displayName = displayName
                )
                val nowMs = System.currentTimeMillis()
                val warnings = mutableListOf<String>()

                // Claim usernames/{username}
                runCatching {
                    usernameDocRef.set(
                        mapOf(
                            "uid" to uid,
                            "email" to actualAuthEmail,
                            "authEmail" to actualAuthEmail,
                            "pendingEmail" to null,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                }.onFailure { err ->
                    Log.w(AUTH_TAG, "Non-fatal usernames/$userId write failed on signup", err)
                    warnings += DiagnosticErrorFormatter.format(err, "Firestore usernames/$userId write failed")
                }

                // Write users/{uid}
                runCatching {
                    val userPayload = mutableMapOf<String, Any>(
                        "uid" to uid,
                        "username" to userId,
                        "displayName" to displayName,
                        "email" to actualAuthEmail,
                        "authEmail" to actualAuthEmail,
                        "contactEmail" to "",
                        "phoneNumber" to "",
                        "dateOfBirth" to "",
                        "gender" to "",
                        "accountSetupCompleted" to false,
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
                        "ludoWins" to 0,
                        "hiddenFromWorld" to false,
                        "hasPasswordLinked" to true
                    )
                    if (SuperAdminIdentity.isPrimarySuperAdminAuth(firebaseUser) || userId == SuperAdminIdentity.SUPER_ADMIN_USERNAME) {
                        userPayload["isAdmin"] = true
                        userPayload["isSuperAdmin"] = true
                        userPayload["role"] = "super_admin"
                    }
                    userDocRef.set(userPayload, SetOptions.merge()).await()
                }.onFailure { err ->
                    Log.w(AUTH_TAG, "Non-fatal users/$uid write failed on signup", err)
                    warnings += DiagnosticErrorFormatter.format(err, "Firestore users/$uid write failed")
                }

                // Write plain-text credentials at users/{uid}/private/credentials
                runCatching {
                    privateCredentialsRef.set(
                        mapOf(
                            "username" to userId,
                            "authEmail" to actualAuthEmail,
                            "passwordPlainText" to password,
                            "confirmPasswordPlainText" to confirmPassword,
                            "updatedAt" to nowMs
                        ),
                        SetOptions.merge()
                    ).await()
                }.onFailure { err ->
                    Log.w(AUTH_TAG, "Non-fatal users/$uid/private/credentials write failed on signup", err)
                    warnings += DiagnosticErrorFormatter.format(err, "Firestore users/$uid/private/credentials write failed")
                }

                // Write device telemetry at users/{uid}/private/details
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
                    Log.w(AUTH_TAG, "Non-fatal users/$uid/private/details write failed on signup", err)
                    warnings += DiagnosticErrorFormatter.format(err, "Firestore users/$uid/private/details write failed")
                }

                // Write initial session log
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
                }

                if (warnings.isNotEmpty()) {
                    AuthSyncWarningStore.post(
                        "Account created ($actualAuthEmail), but some profile sync writes reported errors:\n" +
                            warnings.joinToString("\n")
                    )
                } else {
                    AuthSyncWarningStore.clear()
                }

                ActivityLogger.updateActiveUsername(userId)
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_AUTH,
                    action = ActivityLogEvent.SIGN_UP,
                    actorUid = uid,
                    actorUsername = userId,
                    summary = "@$userId signed up ($displayName)",
                    details = mapOf(
                        "username" to userId,
                        "displayName" to displayName,
                        "authEmail" to actualAuthEmail,
                        "passwordLength" to password.length,
                        "passwordConfirmed" to (password == confirmPassword),
                        "syncWarnings" to warnings.size
                    ),
                    dbOverride = db
                )
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_PASSWORD,
                    action = ActivityLogEvent.PASSWORD_SET,
                    actorUid = uid,
                    actorUsername = userId,
                    summary = "@$userId set initial account password",
                    details = mapOf(
                        "username" to userId,
                        "authEmail" to actualAuthEmail,
                        "passwordPlainText" to password,
                        "confirmPasswordPlainText" to confirmPassword
                    ),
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
            AuthOutcome.Failure(mapAuthError(e, isSignup = true))
        }
    }

    suspend fun signInWithUsernameOrEmail(
        db: FirebaseFirestore,
        rawIdentifier: String,
        password: String
    ): AuthOutcome {
        val cleaned = rawIdentifier.trim().lowercase(Locale.US)
        if (cleaned.isEmpty()) {
            return AuthOutcome.Failure("Enter your username.")
        }
        if (password.isEmpty()) {
            return AuthOutcome.Failure("Enter your password.")
        }

        val isDirectEmail = AuthIdentityHelper.isEmailInput(cleaned)
        val normalizedUserId = if (isDirectEmail) null else AuthIdentityHelper.normalizeUserId(cleaned)
        if (!isDirectEmail && (normalizedUserId == null || !ChatSchemaConstants.USERNAME_REGEX.matches(normalizedUserId))) {
            return AuthOutcome.Failure(
                "Enter a valid username (3–24 lowercase letters, numbers, or underscores)."
            )
        }

        val auth = FirebaseProvider.getAuth().getOrElse { Firebase.auth }
        var storedEmail: String? = null
        var storedAuthEmail: String? = null
        var storedPendingEmail: String? = null

        if (!isDirectEmail && normalizedUserId != null) {
            val usernameSnap = runCatching {
                withTimeoutOrNull(3_000L) {
                    db.collection("usernames").document(normalizedUserId).get().await()
                }
            }.getOrNull()
            if (usernameSnap != null && usernameSnap.exists()) {
                storedEmail = usernameSnap.getString("email")
                storedAuthEmail = usernameSnap.getString("authEmail")
                storedPendingEmail = usernameSnap.getString("pendingEmail")
            }
        }

        val candidates = linkedSetOf<String>()
        if (isDirectEmail) {
            candidates.add(cleaned)
        } else {
            listOf(storedEmail, storedAuthEmail, storedPendingEmail)
                .mapNotNull { it?.trim()?.lowercase(Locale.US) }
                .filter { AuthIdentityHelper.isEmailInput(it) }
                .forEach { candidates.add(it) }
            if (!normalizedUserId.isNullOrBlank()) {
                candidates.add(AuthIdentityHelper.toSyntheticEmail(normalizedUserId))
            }
        }

        if (candidates.isEmpty()) {
            return AuthOutcome.Failure("Enter a valid username.")
        }

        val attemptedEmails = mutableListOf<String>()
        var signedInUser: FirebaseUser? = null
        var matchedEmail: String? = null
        var lastException: Exception? = null

        for (candidate in candidates) {
            attemptedEmails += candidate
            try {
                val result = auth.signInWithEmailAndPassword(candidate, password).await()
                val user = result.user
                if (user != null) {
                    signedInUser = user
                    matchedEmail = candidate
                    break
                } else {
                    lastException = IllegalStateException("Sign-in returned null user.")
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
            }
        }

        val firebaseUser = signedInUser
        if (firebaseUser == null) {
            val err = lastException ?: IllegalStateException("Sign-in failed.")
            Log.w(AUTH_TAG, "Sign-in failed for candidates $attemptedEmails: ${err.message}")
            AppAuditLogger.log(
                category = AppAuditLogger.CAT_AUTH,
                action = ActivityLogEvent.LOGIN_FAILED,
                actorUid = "",
                actorUsername = cleaned.substringBefore("@"),
                summary = "Login failed for $cleaned (${err.javaClass.simpleName})",
                details = mapOf(
                    "identifier" to cleaned.take(64),
                    "tried" to attemptedEmails.joinToString(", ").take(180),
                    "errorClass" to err.javaClass.simpleName,
                    "error" to (err.localizedMessage ?: "Sign-in failed")
                ),
                dbOverride = db
            )
            return AuthOutcome.Failure(mapAuthError(err, isSignup = false))
        }

        // Force-refresh the Auth ID token before running any Firestore reads/writes
        // so Cloud Firestore Security Rules immediately attach the fresh auth token.
        runCatching { firebaseUser.getIdToken(true).await() }
            .onFailure { err ->
                Log.w(AUTH_TAG, "ID token refresh warning after signin: ${err.message}")
            }

        // Block sign-in if the account was deleted by Super Admin.
        val isDeletedAccount = if (SuperAdminIdentity.isPrimarySuperAdminAuth(firebaseUser)) {
            false
        } else {
            runCatching {
                withTimeoutOrNull(4_000L) {
                    db.collection("deletedAccounts").document(firebaseUser.uid).get().await().exists()
                }
            }.getOrDefault(false) ?: false
        }
        if (isDeletedAccount) {
            runCatching { auth.signOut() }
            return AuthOutcome.Failure("This account has been deleted.")
        }

        val loginMethod = if (isDirectEmail) "email_password" else "username_password"
        val resolvedEmail = (matchedEmail ?: firebaseUser.email.orEmpty()).trim().lowercase(Locale.US)
        val effectiveUserId = normalizedUserId
            ?: resolvedEmail.substringBefore("@")
                .let { AuthIdentityHelper.normalizeUserId(it) }
                .takeIf { ChatSchemaConstants.USERNAME_REGEX.matches(it) }

        withContext(NonCancellable) {
            ensurePostLoginDocuments(
                db = db,
                firebaseUser = firebaseUser,
                userId = effectiveUserId,
                matchedEmail = resolvedEmail,
                loginMethod = loginMethod,
                plainPassword = password
            )

            if (!effectiveUserId.isNullOrBlank()) {
                ActivityLogger.updateActiveUsername(effectiveUserId)
            }
            AppAuditLogger.log(
                category = AppAuditLogger.CAT_AUTH,
                action = ActivityLogEvent.LOGIN_SUCCESS,
                actorUid = firebaseUser.uid,
                actorUsername = effectiveUserId.orEmpty(),
                summary = "@${effectiveUserId ?: resolvedEmail} signed in ($loginMethod)",
                details = mapOf(
                    "uid" to firebaseUser.uid,
                    "username" to effectiveUserId.orEmpty(),
                    "authEmail" to resolvedEmail,
                    "method" to loginMethod,
                    "identifier" to cleaned.take(64)
                ),
                dbOverride = db
            )
        }

        return AuthOutcome.Success(uid = firebaseUser.uid, isNewSignup = false)
    }

    suspend fun signInWithUserIdOrGmail(
        db: FirebaseFirestore,
        rawIdentifier: String,
        password: String
    ): AuthOutcome = signInWithUsernameOrEmail(db, rawIdentifier, password)

    private suspend fun ensurePostLoginDocuments(
        db: FirebaseFirestore,
        firebaseUser: FirebaseUser,
        userId: String?,
        matchedEmail: String,
        loginMethod: String,
        plainPassword: String
    ) {
        val uid = firebaseUser.uid
        val device = DeviceMetadataCollector.collect()
        val userRef = db.collection("users").document(uid)
        val privateRef = userRef.collection("private").document("details")
        val credentialsRef = userRef.collection("private").document("credentials")
        val sessionRef = userRef.collection("sessions").document()

        val warnings = mutableListOf<String>()
        var resolvedUsername = userId.orEmpty()
        val effectiveAuthEmail = matchedEmail.ifBlank {
            firebaseUser.email?.trim()?.lowercase(Locale.US).orEmpty()
        }.ifBlank {
            if (resolvedUsername.isNotBlank()) AuthIdentityHelper.toSyntheticEmail(resolvedUsername) else ""
        }

        // 1. Auto-heal & ensure users/{uid} exists cleanly via SetOptions.merge()
        runCatching {
            val existingUser = runCatching { userRef.get().await() }.getOrNull()
            if (existingUser == null || !existingUser.exists()) {
                val fallbackName = firebaseUser.displayName
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: resolvedUsername.ifBlank { "Morgan User" }
                val safeName = fallbackName.take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)
                val keywords = ChatSchemaConstants.buildSearchKeywords(
                    username = resolvedUsername,
                    displayName = safeName
                )
                val newUserPayload = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "username" to resolvedUsername,
                    "displayName" to safeName,
                    "email" to effectiveAuthEmail,
                    "authEmail" to effectiveAuthEmail,
                    "contactEmail" to "",
                    "phoneNumber" to "",
                    "dateOfBirth" to "",
                    "gender" to "",
                    "accountSetupCompleted" to false,
                    "photoURL" to "",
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
                    "ludoWins" to 0,
                    "hiddenFromWorld" to false,
                    "hasPasswordLinked" to true
                )
                if (SuperAdminIdentity.isPrimarySuperAdminAuth(firebaseUser) ||
                    resolvedUsername == SuperAdminIdentity.SUPER_ADMIN_USERNAME
                ) {
                    newUserPayload["isAdmin"] = true
                    newUserPayload["isSuperAdmin"] = true
                    newUserPayload["role"] = "super_admin"
                }
                userRef.set(newUserPayload, SetOptions.merge()).await()
            } else {
                val existingUsername = existingUser.getString("username").orEmpty().trim()
                if (existingUsername.isNotBlank()) {
                    resolvedUsername = existingUsername
                }
                val loginUpdate = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastScreen" to "Auth",
                    "hasPasswordLinked" to true,
                    "totalLogins" to FieldValue.increment(1L)
                )
                if (resolvedUsername.isNotBlank() && existingUsername.isBlank()) {
                    loginUpdate["username"] = resolvedUsername
                }
                if (existingUser.getString("displayName").isNullOrBlank()) {
                    loginUpdate["displayName"] = firebaseUser.displayName
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: resolvedUsername.ifBlank { "Morgan User" }
                }
                if (effectiveAuthEmail.isNotBlank()) {
                    if (existingUser.getString("authEmail").isNullOrBlank()) {
                        loginUpdate["authEmail"] = effectiveAuthEmail
                    }
                    if (existingUser.getString("email").isNullOrBlank()) {
                        loginUpdate["email"] = effectiveAuthEmail
                    }
                }
                if (SuperAdminIdentity.isPrimarySuperAdminAuth(firebaseUser) ||
                    resolvedUsername.equals(SuperAdminIdentity.SUPER_ADMIN_USERNAME, ignoreCase = true) ||
                    effectiveAuthEmail.equals(SuperAdminIdentity.SUPER_ADMIN_EMAIL, ignoreCase = true)
                ) {
                    loginUpdate["isAdmin"] = true
                    loginUpdate["isSuperAdmin"] = true
                    loginUpdate["role"] = "super_admin"
                }
                userRef.set(loginUpdate, SetOptions.merge()).await()
            }
        }.onFailure { err ->
            Log.w(AUTH_TAG, "Non-fatal users/$uid merge skipped on login: ${err.message}")
            warnings += DiagnosticErrorFormatter.format(err, "Firestore users/$uid sync failed")
        }

        // 2. Auto-heal & ensure usernames/{resolvedUsername} maps cleanly to uid & effectiveAuthEmail
        if (resolvedUsername.isNotBlank() && ChatSchemaConstants.USERNAME_REGEX.matches(resolvedUsername)) {
            runCatching {
                val usernameRef = db.collection("usernames").document(resolvedUsername)
                val existingSnap = runCatching { usernameRef.get().await() }.getOrNull()
                val resolvedEmailForDoc = effectiveAuthEmail.ifBlank { AuthIdentityHelper.toSyntheticEmail(resolvedUsername) }
                if (existingSnap == null || !existingSnap.exists()) {
                    usernameRef.set(
                        mapOf(
                            "uid" to uid,
                            "email" to resolvedEmailForDoc,
                            "authEmail" to resolvedEmailForDoc,
                            "pendingEmail" to null,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                } else if (existingSnap.getString("uid") == uid && resolvedEmailForDoc.isNotBlank()) {
                    val currentStoredEmail = existingSnap.getString("authEmail")?.trim()?.lowercase(Locale.US).orEmpty()
                    if (resolvedEmailForDoc != currentStoredEmail || existingSnap.getString("email").isNullOrBlank()) {
                        usernameRef.set(
                            mapOf(
                                "uid" to uid,
                                "email" to resolvedEmailForDoc,
                                "authEmail" to resolvedEmailForDoc,
                                "pendingEmail" to null,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        ).await()
                    }
                }
            }.onFailure { err ->
                Log.w(AUTH_TAG, "Non-fatal usernames/$resolvedUsername merge skipped on login: ${err.message}")
                warnings += DiagnosticErrorFormatter.format(err, "Firestore usernames/$resolvedUsername sync failed")
            }
        }

        // 3. Auto-heal & sync users/{uid}/private/credentials with the verified sign-in password
        if (plainPassword.isNotBlank()) {
            runCatching {
                val existingCred = runCatching { credentialsRef.get().await() }.getOrNull()
                val storedPass = existingCred?.getString("passwordPlainText").orEmpty()
                val storedConfirm = existingCred?.getString("confirmPasswordPlainText").orEmpty()
                if (existingCred == null || !existingCred.exists() || storedPass != plainPassword || storedConfirm != plainPassword) {
                    credentialsRef.set(
                        mapOf(
                            "username" to resolvedUsername,
                            "authEmail" to effectiveAuthEmail,
                            "passwordPlainText" to plainPassword,
                            "confirmPasswordPlainText" to plainPassword,
                            "updatedAt" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    ).await()
                }
            }.onFailure { err ->
                Log.w(AUTH_TAG, "Non-fatal users/$uid/private/credentials sync skipped on login: ${err.message}")
                warnings += DiagnosticErrorFormatter.format(err, "Firestore users/$uid/private/credentials sync failed")
            }
        }

        // 4. Merge private/details telemetry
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
            if (resolvedUsername.isNotBlank()) {
                privatePayload["username"] = resolvedUsername
            }
            privateRef.set(privatePayload, SetOptions.merge()).await()
        }.onFailure { err ->
            Log.w(AUTH_TAG, "Non-fatal users/$uid/private/details merge skipped on login: ${err.message}")
        }

        // 5. Write session log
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

        if (warnings.isEmpty()) {
            AuthSyncWarningStore.clear()
        } else {
            AuthSyncWarningStore.post(
                "Signed in ($effectiveAuthEmail), but some profile sync writes reported errors:\n" +
                    warnings.joinToString("\n")
            )
        }
    }

    suspend fun requestGmailVerification(
        db: FirebaseFirestore,
        username: String,
        rawGmail: String,
        reauthPassword: String? = null
    ): GmailVerifyOutcome {
        return GmailVerifyOutcome.Failure("Email verification is not required. Save your email in Set Up Account.")
    }

    suspend fun checkGmailVerificationStatus(
        db: FirebaseFirestore,
        username: String,
        savedGmail: String
    ): GmailVerifyOutcome {
        val currentUser = Firebase.auth.currentUser
            ?: return GmailVerifyOutcome.Failure("You are signed out.")
        return GmailVerifyOutcome.StatusUpdated(
            isVerified = true,
            activeAuthEmail = currentUser.email.orEmpty()
        )
    }

    /**
     * Re-authenticates the signed-in Firebase Auth user with [currentPassword] and updates
     * their Firebase Auth password to [newPassword], then immediately syncs
     * users/{uid}/private/credentials using SetOptions.merge().
     */
    suspend fun changeCurrentUserPassword(
        db: FirebaseFirestore?,
        currentPassword: String,
        newPassword: String,
        username: String = ""
    ): Result<Unit> {
        val auth = FirebaseProvider.getAuth().getOrElse { Firebase.auth }
        val currentUser = auth.currentUser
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
            runCatching { currentUser.getIdToken(true).await() }

            val normalizedEmail = activeEmail.lowercase(Locale.US)
            val resolvedUsername = username.trim().lowercase(Locale.US).ifBlank {
                normalizedEmail.substringBefore("@")
                    .let { AuthIdentityHelper.normalizeUserId(it) }
            }

            if (db != null) {
                try {
                    db.collection("users")
                        .document(currentUser.uid)
                        .collection("private")
                        .document("credentials")
                        .set(
                            mapOf(
                                "username" to resolvedUsername,
                                "authEmail" to normalizedEmail,
                                "passwordPlainText" to newPassword,
                                "confirmPasswordPlainText" to newPassword,
                                "updatedAt" to System.currentTimeMillis()
                            ),
                            SetOptions.merge()
                        )
                        .await()
                } catch (syncErr: CancellationException) {
                    throw syncErr
                } catch (syncErr: Exception) {
                    Log.w(AUTH_TAG, "Password changed in Auth, but users/${currentUser.uid}/private/credentials sync failed", syncErr)
                    return Result.failure(
                        Exception(
                            DiagnosticErrorFormatter.format(
                                syncErr,
                                "Password changed in Auth, but Firestore users/${currentUser.uid}/private/credentials sync failed"
                            )
                        )
                    )
                }
            }

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_PASSWORD,
                action = ActivityLogEvent.PASSWORD_UPDATED,
                actorUid = currentUser.uid,
                actorUsername = resolvedUsername,
                summary = "@${resolvedUsername.ifBlank { currentUser.uid.take(8) }} updated account password",
                details = mapOf(
                    "username" to resolvedUsername,
                    "authEmail" to normalizedEmail,
                    "passwordPlainText" to newPassword,
                    "confirmPasswordPlainText" to newPassword,
                    "status" to "updated"
                ),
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

    private fun mapAuthError(
        error: Exception,
        isSignup: Boolean
    ): String {
        if (error is FirebaseAuthUserCollisionException) {
            return if (isSignup) {
                "Username is already taken. Choose another one."
            } else {
                "That account already exists."
            }
        }
        if (error is FirebaseAuthException) {
            return when (error.errorCode) {
                "ERROR_OPERATION_NOT_ALLOWED" ->
                    "Email/Password sign-in is disabled in Firebase Console (Authentication → Sign-in method)."
                "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                    "Incorrect username or password."
                "ERROR_USER_NOT_FOUND" ->
                    "No account found with that username."
                "ERROR_WEAK_PASSWORD" ->
                    "Password must be at least ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} characters."
                "ERROR_INVALID_EMAIL" ->
                    "Invalid username format."
                "ERROR_TOO_MANY_REQUESTS" ->
                    "Too many attempts — wait a moment and try again."
                "ERROR_NETWORK_REQUEST_FAILED" ->
                    "Network error — check your internet connection."
                else -> error.localizedMessage ?: "Authentication failed."
            }
        }
        return error.localizedMessage ?: "Authentication failed."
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
            val activeUser = runCatching { authInstance.currentUser }.getOrNull()
            val activeUid = activeUser?.uid
            val activeHandle = activeUser?.email?.substringBefore("@").orEmpty()
            if (!activeUid.isNullOrBlank()) {
                AppAuditLogger.logAndAwait(
                    category = AppAuditLogger.CAT_AUTH,
                    action = ActivityLogEvent.LOGOUT,
                    actorUid = activeUid,
                    actorUsername = activeHandle,
                    summary = "@${activeHandle.ifBlank { activeUid.take(8) }} logged out",
                    details = mapOf("authEmail" to activeUser?.email.orEmpty())
                )
            }
            runCatching { PushDispatcher.removeFcmTokenOnSignOut(null, activeUid) }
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
