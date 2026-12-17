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
        val suggestedName = user.displayName?.takeIf(String::isNotBlank)
            ?.trim()?.take(60)
        // Do not fabricate a name from an email address. The account screen asks
        // for a name when neither Auth nor the saved cricket profile has one.
        val existing = reference.get().await()
        if (!existing.exists() && suggestedName == null) return
        val publicReference = publicProfileDocument(userId)
        firestore.runTransaction { transaction ->
            val saved = transaction.get(reference)
            val public = transaction.get(publicReference)
            val name = saved.getString("displayName")?.takeIf(String::isNotBlank)
                ?: suggestedName?.let(::validateDisplayName)
                ?: return@runTransaction Unit
            val photo = saved.getString("photoUrl") ?: user.photoUrl?.toString()
            if (!saved.exists()) {
                val data = buildMap<String, Any> {
                    put("uid", userId)
                    put("displayName", name)
                    user.email?.let { put("email", it) }
                    photo?.let { put("photoUrl", it) }
                    put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                }
                transaction.set(reference, data)
            }
            if (!public.exists() || public.getString("displayName") != name ||
                public.getString("photoUrl").orEmpty() != photo.orEmpty()) {
                transaction.set(publicReference, publicProfileData(userId, name, photo), SetOptions.merge())
            }
        }.await()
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
            put("photoUrl", photoUrl.orEmpty())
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
