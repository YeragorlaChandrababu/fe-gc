package com.fegc.gullycricket.domain.repository

import com.fegc.gullycricket.domain.model.MatchSyncSummary

interface MatchCloudSyncRepository {
    suspend fun syncMatches(): MatchSyncSummary
}
