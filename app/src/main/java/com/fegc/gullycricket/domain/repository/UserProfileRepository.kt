package com.fegc.gullycricket.domain.repository

import com.fegc.gullycricket.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface UserProfileRepository {
    fun observeProfile(userId: String): Flow<UserProfile?>
    suspend fun ensureProfile(userId: String)
    suspend fun updateDisplayName(userId: String, displayName: String)
}
