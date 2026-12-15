package com.fegc.gullycricket.domain.usecase

import com.fegc.gullycricket.domain.model.UserProfile
import com.fegc.gullycricket.domain.model.validateDisplayName
import com.fegc.gullycricket.domain.repository.UserProfileRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class ObserveUserProfileUseCase @Inject constructor(
    private val repository: UserProfileRepository
) {
    operator fun invoke(userId: String): Flow<UserProfile?> = repository.observeProfile(userId)
}

class EnsureUserProfileUseCase @Inject constructor(
    private val repository: UserProfileRepository
) {
    suspend operator fun invoke(userId: String) = repository.ensureProfile(userId)
}

class UpdateDisplayNameUseCase @Inject constructor(
    private val repository: UserProfileRepository
) {
    suspend operator fun invoke(userId: String, displayName: String) {
        repository.updateDisplayName(userId, validateDisplayName(displayName))
    }
}
