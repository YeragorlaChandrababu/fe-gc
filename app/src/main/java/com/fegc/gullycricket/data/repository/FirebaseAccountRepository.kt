package com.fegc.gullycricket.data.repository

import com.fegc.gullycricket.domain.model.Account
import com.fegc.gullycricket.domain.repository.AccountRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirebaseAccountRepository @Inject constructor(
    private val firebaseAuth: FirebaseAuth
) : AccountRepository {
    override fun observeAccount(): Flow<Account?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val account = auth.currentUser?.let { user ->
                Account(id = user.uid, email = user.email, displayName = user.displayName)
            }
            trySend(account)
        }
        firebaseAuth.addAuthStateListener(listener)
        awaitClose { firebaseAuth.removeAuthStateListener(listener) }
    }

    override suspend fun signIn(email: String, password: String) {
        firebaseAuth.signInWithEmailAndPassword(email, password).await()
    }

    override suspend fun register(email: String, password: String) {
        firebaseAuth.createUserWithEmailAndPassword(email, password).await()
    }

    override suspend fun register(email: String, password: String, displayName: String) {
        val name = com.fegc.gullycricket.domain.model.validateDisplayName(displayName)
        val user = requireNotNull(firebaseAuth.createUserWithEmailAndPassword(email, password).await().user)
        user.updateProfile(com.google.firebase.auth.UserProfileChangeRequest.Builder()
            .setDisplayName(name).build()).await()
    }

    override suspend fun sendPasswordResetEmail(email: String) {
        firebaseAuth.sendPasswordResetEmail(email).await()
    }

    override suspend fun signInWithGoogle(idToken: String): Account {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val result = firebaseAuth.signInWithCredential(credential).await()
        val user = requireNotNull(result.user) { "Firebase did not return a signed-in account" }
        check(firebaseAuth.currentUser?.uid == user.uid) { "The authenticated session could not be established" }
        return Account(id = user.uid, email = user.email, displayName = user.displayName)
    }

    override fun signOut() {
        firebaseAuth.signOut()
    }
}
