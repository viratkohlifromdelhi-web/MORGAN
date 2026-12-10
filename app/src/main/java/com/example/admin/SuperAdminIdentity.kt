package com.example.admin

import com.example.data.FirebaseProvider
import com.example.data.UserProfile
import com.google.firebase.auth.FirebaseUser
import java.util.Locale

/**
 * Canonical Super Admin identity helper for the main admin account (`aditya`).
 *
 * Authentication ALWAYS validates against Firebase Auth — no password is ever hardcoded
 * or bypassed in client code. Once authenticated as `aditya@chatapp.local` (or granted
 * `isAdmin`/`isSuperAdmin` in Firestore), the Super Admin UI and inspector tabs unlock.
 */
object SuperAdminIdentity {
    const val SUPER_ADMIN_USERNAME = "aditya"
    const val SUPER_ADMIN_EMAIL = "aditya@chatapp.local"
    const val SUPER_ADMIN_UID = "jbycNE0K3rT07ZJvW8fksmkRyUz2"

    fun isPrimarySuperAdminAuth(firebaseUser: FirebaseUser?): Boolean {
        if (firebaseUser == null) return false
        val email = firebaseUser.email?.trim()?.lowercase(Locale.US).orEmpty()
        return email == SUPER_ADMIN_EMAIL || firebaseUser.uid == SUPER_ADMIN_UID
    }

    fun isSuperAdmin(
        userProfile: UserProfile?,
        firebaseUser: FirebaseUser? = FirebaseProvider.getAuth().getOrNull()?.currentUser
    ): Boolean {
        if (isPrimarySuperAdminAuth(firebaseUser)) return true
        if (userProfile == null) return false
        val profileUsername = userProfile.username.trim().lowercase(Locale.US)
        val profileEmail = userProfile.email.trim().lowercase(Locale.US)
        val profileAuthEmail = userProfile.authEmail.trim().lowercase(Locale.US)
        return userProfile.isAdmin ||
            userProfile.isSuperAdmin ||
            userProfile.role.equals("super_admin", ignoreCase = true) ||
            userProfile.uid == SUPER_ADMIN_UID ||
            profileEmail == SUPER_ADMIN_EMAIL ||
            profileAuthEmail == SUPER_ADMIN_EMAIL ||
            profileUsername == SUPER_ADMIN_USERNAME
    }
}
