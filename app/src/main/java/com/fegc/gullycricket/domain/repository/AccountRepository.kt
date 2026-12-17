package com.fegc.gullycricket.domain.repository

import com.fegc.gullycricket.domain.model.Account
import kotlinx.coroutines.flow.Flow

interface AccountRepository {
    fun observeAccount(): Flow<Account?>

    suspend fun signIn(email: String, password: String)

    suspend fun register(email: String, password: String)

    suspend fun register(email: String, password: String, displayName: String) = register(email, password)

    suspend fun sendPasswordResetEmail(email: String)

    suspend fun signInWithGoogle(idToken: String): Account

    fun signOut()
}
