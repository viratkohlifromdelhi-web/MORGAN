package com.example.admin

import com.example.data.FirebaseProvider
import com.example.data.UserProfile
import com.google.firebase.auth.FirebaseUser

/** The UID is assigned by Firebase Auth. Display names, email aliases and profile flags confer no privileges. */
object SuperAdminIdentity {
    const val SUPER_ADMIN_USERNAME = "aditya"
    const val SUPER_ADMIN_UID = "jbycNE0K3rT07ZJvW8fksmkRyUz2"

    fun isPrimarySuperAdminAuth(firebaseUser: FirebaseUser?) = firebaseUser?.uid == SUPER_ADMIN_UID

    fun isSuperAdminUser(user: UserProfile?): Boolean =
        isPrimarySuperAdminAuth(FirebaseProvider.getAuth().getOrNull()?.currentUser) &&
            (user == null || user.uid == SUPER_ADMIN_UID)

    fun isSuperAdmin(
        userProfile: UserProfile?,
        firebaseUser: FirebaseUser? = FirebaseProvider.getAuth().getOrNull()?.currentUser
    ): Boolean = if (firebaseUser == null) userProfile?.uid == SUPER_ADMIN_UID
        else isPrimarySuperAdminAuth(firebaseUser) && (userProfile == null || userProfile.uid == SUPER_ADMIN_UID)
}

fun isSuperAdminUser(user: UserProfile?): Boolean = SuperAdminIdentity.isSuperAdminUser(user)
