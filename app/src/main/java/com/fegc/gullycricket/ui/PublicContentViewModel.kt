package com.fegc.gullycricket.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fegc.gullycricket.domain.model.PublicMatch
import com.fegc.gullycricket.domain.model.PublicTournament
import com.fegc.gullycricket.domain.model.TournamentTable
import com.fegc.gullycricket.domain.repository.AccountRepository
import com.fegc.gullycricket.domain.usecase.LoadPublicContentUseCase
import com.fegc.gullycricket.domain.usecase.MakeMatchPrivateUseCase
import com.fegc.gullycricket.domain.usecase.MakeTournamentPrivateUseCase
import com.fegc.gullycricket.domain.usecase.PublishMatchUseCase
import com.fegc.gullycricket.domain.usecase.PublishTournamentUseCase
import com.fegc.gullycricket.domain.usecase.RevokeMatchAccessUseCase
import com.fegc.gullycricket.domain.usecase.ShareMatchWithUserUseCase
import com.fegc.gullycricket.domain.usecase.UpdateLiveMatchUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PublicContentUiState(
    val accountId: String? = null,
    val matches: List<PublicMatch> = emptyList(),
    val tournaments: List<PublicTournament> = emptyList(),
    val sharedMatches: List<PublicMatch> = emptyList(),
    val matchRecipients: Map<String, List<String>> = emptyMap(),
    val isBusy: Boolean = false,
    val error: String? = null,
    val publicFeedError: String? = null,
    val sharedFeedError: String? = null,
    val tableFeedError: String? = null
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class PublicContentViewModel @Inject constructor(
    accountRepository: AccountRepository,
    private val loadPublicContent: LoadPublicContentUseCase,
    private val publishMatch: PublishMatchUseCase,
    private val unpublishMatch: MakeMatchPrivateUseCase,
    private val shareMatch: ShareMatchWithUserUseCase,
    private val revokeMatchAccess: RevokeMatchAccessUseCase,
    private val updateLiveMatch: UpdateLiveMatchUseCase,
    private val publishTournament: PublishTournamentUseCase,
    private val unpublishTournament: MakeTournamentPrivateUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(PublicContentUiState())
    val state: StateFlow<PublicContentUiState> = _state
    private var hasObservedAccount = false
    private val liveUpdateMutex = Mutex()
    private val sharedScoresVisible = MutableStateFlow(false)
    private val feedRetry = MutableStateFlow(0)

    fun setSharedScoresVisible(visible: Boolean) {
        sharedScoresVisible.value = visible
        if (!visible) _state.update { it.copy(sharedMatches = emptyList()) }
    }

    init {
        feedRetry.flatMapLatest {
            loadPublicContent.observePublicMatches()
                .onEach { matches -> _state.update { it.copy(matches = matches, publicFeedError = null) } }
                .catch { error ->
                    Log.w(TAG, "Public score feed unavailable", error)
                    _state.update { it.copy(publicFeedError = "Public scores are temporarily unavailable. Retry when connected.") }
                }
        }.launchIn(viewModelScope)

        accountRepository.observeAccount()
            .onEach { account ->
                val changed = !hasObservedAccount || _state.value.accountId != account?.id
                hasObservedAccount = true
                _state.update {
                    it.copy(accountId = account?.id,
                        sharedMatches = if (changed) emptyList() else it.sharedMatches,
                        matchRecipients = if (changed) emptyMap() else it.matchRecipients,
                        sharedFeedError = if (changed) null else it.sharedFeedError)
                }
                if (changed) refresh()
            }
            .catch { error -> reportError("Could not observe account", error) }
            .launchIn(viewModelScope)

        accountRepository.observeAccount()
            .map { account -> account?.id }
            .distinctUntilChanged()
            .combine(sharedScoresVisible) { userId, visible -> userId.takeIf { visible } }
            .distinctUntilChanged()
            .combine(feedRetry) { userId, retry -> userId to retry }
            .flatMapLatest { (userId, _) ->
                if (userId == null) flowOf(emptyList()) else
                    loadPublicContent.observeSharedMatches(userId)
                        .onEach { _state.update { it.copy(sharedFeedError = null) } }
                        .catch { error ->
                            Log.w(TAG, "Shared score feed unavailable", error)
                            _state.update { it.copy(sharedFeedError = "Shared scores are temporarily unavailable. Please retry.") }
                            emit(emptyList())
                        }
            }
            .onEach { matches -> _state.update { it.copy(sharedMatches = matches) } }
            .catch { error -> reportError("Could not observe shared scores", error) }
            .launchIn(viewModelScope)
    }

    fun retryFeeds() {
        feedRetry.update { it + 1 }
        refresh()
    }

    fun refresh() {
        if (_state.value.isBusy) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null) }
            try {
                refreshSnapshot()
            } catch (error: Exception) {
                reportError("Could not load public content", error)
            } finally {
                _state.update { it.copy(isBusy = false) }
            }
        }
    }

    fun toggleMatchVisibility(matchId: String) {
        val isPublishedByMe = _state.value.matches.any {
            it.id == matchId && it.ownerId == _state.value.accountId
        }
        perform("Could not update match visibility") {
            if (isPublishedByMe) unpublishMatch(matchId) else publishMatch(matchId)
        }
    }

    fun toggleTournamentVisibility(table: TournamentTable) {
        val isPublishedByMe = _state.value.tournaments.any {
            it.id == table.tournament.id && it.ownerId == _state.value.accountId
        }
        perform("Could not update tournament visibility") {
            if (isPublishedByMe) unpublishTournament(table.tournament.id)
            else publishTournament(table)
        }
    }

    fun shareMatchWithUser(matchId: String, userId: String) {
        perform("Could not share match") { shareMatch(matchId, userId) }
    }

    fun revokeMatchAccess(matchId: String, userId: String) {
        perform("Could not revoke match access") { revokeMatchAccess(matchId, userId) }
    }

    fun updateLiveScore(matchId: String) {
        viewModelScope.launch {
            try {
                liveUpdateMutex.withLock { updateLiveMatch(matchId) }
            } catch (error: Exception) {
                Log.e(TAG, "Score saved but live viewers could not be updated", error)
                _state.update {
                    it.copy(
                        error = "Score was saved, but connected viewers couldn't be updated. " +
                            "Check your connection."
                    )
                }
            }
        }
    }

    fun updatePublishedTournament(table: TournamentTable) {
        perform("Could not update public tournament table") {
            publishTournament(table)
        }
    }

    fun makeMatchPrivate(matchId: String) {
        perform("Could not make match private") { unpublishMatch(matchId) }
    }

    fun makeTournamentPrivate(tournamentId: String) {
        perform("Could not make tournament private") {
            unpublishTournament(tournamentId)
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    private fun perform(context: String, action: suspend () -> Unit) {
        if (_state.value.isBusy) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null) }
            try {
                action()
                refreshSnapshot()
            } catch (error: Exception) {
                reportError(context, error)
            } finally {
                _state.update { it.copy(isBusy = false) }
            }
        }
    }

    private suspend fun refreshSnapshot() {
        val accountId = _state.value.accountId
        try {
            val tournaments = loadPublicContent.loadTournaments()
            _state.update { it.copy(tournaments = tournaments, tableFeedError = null) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w(TAG, "Tournament tables unavailable", failure)
            _state.update { it.copy(tableFeedError = "Tournament tables are temporarily unavailable.") }
        }
        try {
            val recipients = loadPublicContent.loadRecipients()
            _state.update { if (it.accountId == accountId) it.copy(matchRecipients = recipients) else it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w(TAG, "Match access list unavailable", failure)
        }
    }

    private fun reportError(context: String, error: Throwable) {
        Log.e(TAG, context, error)
        _state.update {
            it.copy(error = error.message?.takeIf(String::isNotBlank) ?: context)
        }
    }

    private companion object {
        const val TAG = "PublicContentViewModel"
    }
}
