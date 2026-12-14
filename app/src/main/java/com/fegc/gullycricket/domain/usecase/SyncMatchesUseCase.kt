package com.fegc.gullycricket.domain.usecase

import com.fegc.gullycricket.domain.model.MatchSyncSummary
import com.fegc.gullycricket.domain.repository.MatchCloudSyncRepository
import javax.inject.Inject

class SyncMatchesUseCase @Inject constructor(
    private val repository: MatchCloudSyncRepository
) {
    suspend operator fun invoke(): MatchSyncSummary = repository.syncMatches()
}
