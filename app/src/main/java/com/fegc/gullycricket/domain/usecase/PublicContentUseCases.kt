package com.fegc.gullycricket.domain.usecase

import com.fegc.gullycricket.domain.model.TournamentTable
import com.fegc.gullycricket.domain.model.PublicMatch
import com.fegc.gullycricket.domain.model.PublicTournament
import com.fegc.gullycricket.domain.repository.PublicContentRepository
import javax.inject.Inject

data class PublicContentSnapshot(
    val publicMatches: List<PublicMatch>,
    val publicTournaments: List<PublicTournament>,
    val sharedMatches: List<PublicMatch>,
    val matchRecipients: Map<String, List<String>>
)

class LoadPublicContentUseCase @Inject constructor(
    private val repository: PublicContentRepository
) {
    suspend operator fun invoke() = PublicContentSnapshot(
        publicMatches = repository.observePublicMatches(),
        publicTournaments = repository.observePublicTournaments(),
        sharedMatches = repository.observeSharedMatches(),
        matchRecipients = repository.observeSharedMatchRecipients()
    )
}

class PublishMatchUseCase @Inject constructor(
    private val repository: PublicContentRepository
) {
    suspend operator fun invoke(matchId: String) = repository.publishMatch(matchId)
}

class MakeMatchPrivateUseCase @Inject constructor(
    private val repository: PublicContentRepository
) {
    suspend operator fun invoke(matchId: String) = repository.makeMatchPrivate(matchId)
}

class ShareMatchWithUserUseCase @Inject constructor(
    private val repository: PublicContentRepository
) {
    suspend operator fun invoke(matchId: String, userId: String) =
        repository.shareMatchWithUser(matchId, userId)
}

class RevokeMatchAccessUseCase @Inject constructor(
    private val repository: PublicContentRepository
) {
    suspend operator fun invoke(matchId: String, userId: String) =
        repository.revokeMatchAccess(matchId, userId)
}

class UpdateSharedMatchUseCase @Inject constructor(
    private val repository: PublicContentRepository
) {
    suspend operator fun invoke(matchId: String) = repository.updateSharedMatch(matchId)
}

class PublishTournamentUseCase @Inject constructor(
    private val repository: PublicContentRepository
) {
    suspend operator fun invoke(table: TournamentTable) = repository.publishTournament(table)
}

class MakeTournamentPrivateUseCase @Inject constructor(
    private val repository: PublicContentRepository
) {
    suspend operator fun invoke(tournamentId: String) =
        repository.makeTournamentPrivate(tournamentId)
}
