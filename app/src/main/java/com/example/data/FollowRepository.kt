package com.example.data

import android.util.Log
import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

@Keep
@IgnoreExtraProperties
@Immutable
data class FollowEdgeRecord(
    val uid: String = "",
    val followedAtMs: Long = 0L
)

/**
 * Firestore-backed Instagram-style Follow Graph repository.
 *
 * Schema (named Firestore DB):
 * - `users/{targetUid}/followers/{myUid}`  (`uid`, `followedAt`)
 * - `users/{myUid}/following/{targetUid}`  (`uid`, `followedAt`)
 * - Denormalized `followersCount` & `followingCount` atomically updated on `users/{uid}`
 *   inside the same Firestore [WriteBatch] using [FieldValue.increment].
 */
class FollowRepository(
    private val db: FirebaseFirestore
) {
    private val usersCollection = db.collection("users")

    fun observeFollowingUids(uid: String): Flow<Set<String>> = callbackFlow {
        val clean = uid.trim()
        if (clean.isBlank()) {
            trySend(emptySet())
            close()
            return@callbackFlow
        }
        val reg = usersCollection.document(clean)
            .collection(SUBCOLLECTION_FOLLOWING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeFollowingUids($clean) error: ${error.message}")
                    return@addSnapshotListener
                }
                val ids = snapshot?.documents
                    ?.mapNotNull { it.id.trim().takeIf { id -> id.isNotBlank() } }
                    ?.toSet()
                    .orEmpty()
                trySend(ids)
            }
        awaitClose { reg.remove() }
    }

    fun observeFollowerUids(uid: String): Flow<Set<String>> = callbackFlow {
        val clean = uid.trim()
        if (clean.isBlank()) {
            trySend(emptySet())
            close()
            return@callbackFlow
        }
        val reg = usersCollection.document(clean)
            .collection(SUBCOLLECTION_FOLLOWERS)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeFollowerUids($clean) error: ${error.message}")
                    return@addSnapshotListener
                }
                val ids = snapshot?.documents
                    ?.mapNotNull { it.id.trim().takeIf { id -> id.isNotBlank() } }
                    ?.toSet()
                    .orEmpty()
                trySend(ids)
            }
        awaitClose { reg.remove() }
    }

    suspend fun followUser(
        myUid: String,
        myHandleOrName: String,
        targetUid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val me = myUid.trim()
        val target = targetUid.trim()
        if (me.isBlank() || target.isBlank() || me == target) {
            return@withContext Result.failure(IllegalArgumentException("Cannot follow self or blank user."))
        }
        try {
            val targetFollowerRef = usersCollection.document(target)
                .collection(SUBCOLLECTION_FOLLOWERS)
                .document(me)
            val existingEdge = targetFollowerRef.get().await()
            if (existingEdge.exists()) {
                return@withContext Result.success(Unit)
            }

            val myFollowingRef = usersCollection.document(me)
                .collection(SUBCOLLECTION_FOLLOWING)
                .document(target)
            val targetUserRef = usersCollection.document(target)
            val myUserRef = usersCollection.document(me)

            val batch = db.batch()
            batch.set(
                targetFollowerRef,
                mapOf(
                    "uid" to me,
                    "followedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                myFollowingRef,
                mapOf(
                    "uid" to target,
                    "followedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(targetUserRef, "followersCount", FieldValue.increment(1L))
            batch.update(myUserRef, "followingCount", FieldValue.increment(1L))
            batch.commit().await()

            PushDispatcher.notifyNewFollower(
                followerId = me,
                followerHandleOrName = myHandleOrName,
                targetUid = target
            )
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "followUser($me -> $target) failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun unfollowUser(
        myUid: String,
        targetUid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val me = myUid.trim()
        val target = targetUid.trim()
        if (me.isBlank() || target.isBlank() || me == target) {
            return@withContext Result.failure(IllegalArgumentException("Cannot unfollow self or blank user."))
        }
        try {
            val targetFollowerRef = usersCollection.document(target)
                .collection(SUBCOLLECTION_FOLLOWERS)
                .document(me)
            val existingEdge = targetFollowerRef.get().await()
            if (!existingEdge.exists()) {
                // Clean up orphaned local following edge if any without decrementing counts
                runCatching {
                    usersCollection.document(me)
                        .collection(SUBCOLLECTION_FOLLOWING)
                        .document(target)
                        .delete()
                        .await()
                }
                return@withContext Result.success(Unit)
            }

            val targetUserRef = usersCollection.document(target)
            val myUserRef = usersCollection.document(me)
            val targetSnap = runCatching { targetUserRef.get().await() }.getOrNull()
            val mySnap = runCatching { myUserRef.get().await() }.getOrNull()
            val targetCurFollowers = (targetSnap?.get("followersCount") as? Number)?.toLong() ?: 0L
            val myCurFollowing = (mySnap?.get("followingCount") as? Number)?.toLong() ?: 0L

            val myFollowingRef = usersCollection.document(me)
                .collection(SUBCOLLECTION_FOLLOWING)
                .document(target)

            val batch = db.batch()
            batch.delete(targetFollowerRef)
            batch.delete(myFollowingRef)
            if (targetCurFollowers > 0L) {
                batch.update(targetUserRef, "followersCount", FieldValue.increment(-1L))
            } else {
                batch.update(targetUserRef, "followersCount", 0L)
            }
            if (myCurFollowing > 0L) {
                batch.update(myUserRef, "followingCount", FieldValue.increment(-1L))
            } else {
                batch.update(myUserRef, "followingCount", 0L)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "unfollowUser($me -> $target) failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun fetchFollowers(targetUid: String, limit: Long = 200L): List<FollowEdgeRecord> =
        fetchEdges(targetUid, SUBCOLLECTION_FOLLOWERS, limit)

    suspend fun fetchFollowing(targetUid: String, limit: Long = 200L): List<FollowEdgeRecord> =
        fetchEdges(targetUid, SUBCOLLECTION_FOLLOWING, limit)

    private suspend fun fetchEdges(
        ownerUid: String,
        subcollection: String,
        limit: Long
    ): List<FollowEdgeRecord> = withContext(Dispatchers.IO) {
        val clean = ownerUid.trim()
        if (clean.isBlank()) return@withContext emptyList()
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        runCatching {
            val snap = usersCollection.document(clean)
                .collection(subcollection)
                .orderBy("followedAt", Query.Direction.DESCENDING)
                .limit(limit)
                .get()
                .await()
            snap.documents.mapNotNull { doc ->
                val edgeUid = doc.getString("uid")?.trim()?.ifBlank { doc.id } ?: doc.id
                if (edgeUid.isBlank()) return@mapNotNull null
                val tsMs = doc.getTimestamp("followedAt", behavior)?.toDate()?.time ?: 0L
                FollowEdgeRecord(uid = edgeUid, followedAtMs = tsMs)
            }
        }.getOrElse { err ->
            Log.w(TAG, "fetchEdges($clean/$subcollection) failed: ${err.message}")
            emptyList()
        }
    }

    suspend fun resolveProfilesForUids(
        uids: List<String>,
        chatRepository: ChatRepository
    ): List<UserProfile> = withContext(Dispatchers.IO) {
        val cleanUids = uids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanUids.isEmpty()) return@withContext emptyList()
        val cached = AppPreloader.usersById.value
        val resolved = LinkedHashMap<String, UserProfile>()
        val missing = mutableListOf<String>()
        cleanUids.forEach { uid ->
            val hit = cached[uid]
            if (hit != null) {
                resolved[uid] = hit
            } else {
                missing.add(uid)
            }
        }
        // Fetch any missing profiles in parallel batches (gracefully capped)
        missing.take(60).forEach { uid ->
            val fetched = runCatching { chatRepository.fetchUserProfileByUid(uid) }.getOrNull()
            if (fetched != null) {
                resolved[uid] = fetched
            }
        }
        cleanUids.mapNotNull { resolved[it] }
    }

    companion object {
        private const val TAG = "FollowRepository"
        const val SUBCOLLECTION_FOLLOWERS = "followers"
        const val SUBCOLLECTION_FOLLOWING = "following"
    }
}
