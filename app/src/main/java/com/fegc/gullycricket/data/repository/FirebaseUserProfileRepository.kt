package com.fegc.gullycricket.data.repository

import com.fegc.gullycricket.domain.model.UserProfile
import com.fegc.gullycricket.domain.model.validateDisplayName
import com.fegc.gullycricket.domain.repository.UserProfileRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirebaseUserProfileRepository @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : UserProfileRepository {
    override fun observeProfile(userId: String): Flow<UserProfile?> = callbackFlow {
        require(userId.isNotBlank()) { "A user ID is required" }
        val reference = profileDocument(userId)
        val registration = reference.addSnapshotListener { snapshot, error ->
            when {
                error != null -> close(error)
                snapshot == null -> close(
                    IllegalStateException("Firestore returned an empty profile snapshot")
                )
                !snapshot.exists() -> trySend(null)
                else -> {
                    try {
                        val profile = UserProfile(
                            userId = requireNotNull(snapshot.getString("uid")),
                            displayName = requireNotNull(snapshot.getString("displayName")),
                            email = snapshot.getString("email"),
                            photoUrl = snapshot.getString("photoUrl")
                        )
                        trySend(profile)
                    } catch (failure: Exception) {
                        close(failure)
                    }
                }
            }
        }
        awaitClose { registration.remove() }
    }

    override suspend fun ensureProfile(userId: String) {
        requireCurrentUser(userId)
        val reference = profileDocument(userId)
        val user = requireNotNull(firebaseAuth.currentUser)
        val displayName = validateDisplayName(
            user.displayName?.takeIf(String::isNotBlank)
                ?: user.email?.substringBefore('@')?.takeIf(String::isNotBlank)
                ?: "Cricket fan"
        )
        val profile = buildMap<String, Any> {
            put("uid", userId)
            put("displayName", displayName)
            user.email?.let { put("email", it) }
            user.photoUrl?.toString()?.let { put("photoUrl", it) }
            put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
        }
        // Transactionally create only when absent: a second device signing in
        // must never overwrite a profile that was just customized elsewhere.
        firestore.runTransaction { transaction ->
            if (!transaction.get(reference).exists()) {
                transaction.set(reference, profile, SetOptions.merge())
            }
        }.await()
        val savedProfile = reference.get().await()
        writePublicProfile(
            userId,
            savedProfile.getString("displayName") ?: displayName,
            savedProfile.getString("photoUrl")
        )
    }

    override suspend fun updateDisplayName(userId: String, displayName: String) {
        requireCurrentUser(userId)
        val normalizedName = validateDisplayName(displayName)
        val user = requireNotNull(firebaseAuth.currentUser)
        val updates = buildMap<String, Any> {
            put("uid", userId)
            put("displayName", normalizedName)
            user.email?.let { put("email", it) }
            user.photoUrl?.toString()?.let { put("photoUrl", it) }
            put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
        }
        val publicName = normalizedName
        val publicPhotoUrl = user.photoUrl?.toString()
        val batch = firestore.batch()
        batch.set(profileDocument(userId), updates, SetOptions.merge())
        batch.set(publicProfileDocument(userId), publicProfileData(userId, publicName, publicPhotoUrl), SetOptions.merge())
        batch.commit().await()
    }

    private suspend fun writePublicProfile(userId: String, displayName: String, photoUrl: String?) {
        publicProfileDocument(userId)
            .set(publicProfileData(userId, displayName, photoUrl), SetOptions.merge())
            .await()
    }

    private fun publicProfileData(userId: String, displayName: String, photoUrl: String?): Map<String, Any> =
        buildMap {
            put("uid", userId)
            put("displayName", displayName)
            photoUrl?.let { put("photoUrl", it) }
            put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
        }

    private fun requireCurrentUser(userId: String) {
        require(userId.isNotBlank() && firebaseAuth.currentUser?.uid == userId) {
            "You can only manage your own profile"
        }
    }

    private fun profileDocument(userId: String) =
        firestore.collection(PROFILES).document(userId)

    private fun publicProfileDocument(userId: String) =
        firestore.collection(PUBLIC_PROFILES).document(userId)

    private companion object {
        const val PROFILES = "userProfiles"
        const val PUBLIC_PROFILES = "publicProfiles"
    }
}
