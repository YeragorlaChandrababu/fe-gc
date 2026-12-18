package com.fegc.gullycricket.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.model.NewMatch
import com.fegc.gullycricket.domain.repository.MatchRepository
import com.fegc.gullycricket.domain.usecase.CreateMatchUseCase
import com.fegc.gullycricket.domain.usecase.RecordMatchActionUseCase
import com.fegc.gullycricket.domain.usecase.StartSecondInningsUseCase
import com.fegc.gullycricket.domain.usecase.UndoLastBallUseCase
import com.fegc.gullycricket.domain.scoring.InningsAction
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class ScoringViewModel @Inject constructor(
    private val repository: MatchRepository,
    private val createMatch: CreateMatchUseCase,
    private val recordAction: RecordMatchActionUseCase,
    private val startSecondInningsUseCase: StartSecondInningsUseCase,
    private val undoLastBall: UndoLastBallUseCase
) : ViewModel() {
    private val _matches = MutableStateFlow<List<MatchSession>>(emptyList())
    val matches: StateFlow<List<MatchSession>> = _matches
    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy

    private val selectedMatchId = MutableStateFlow<String?>(null)
    val selectedMatch: StateFlow<MatchSession?> = selectedMatchId
        .flatMapLatest { id -> id?.let(repository::observeMatch) ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val selectedMatchBackupPending: StateFlow<Boolean?> = selectedMatchId
        .flatMapLatest { id -> id?.let(repository::observeMatchBackupPending) ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        repository.observeMatches()
            .onEach { _matches.value = it }
            .catch { error -> reportError("Could not load matches", error) }
            .launchIn(viewModelScope)
    }

    fun selectMatch(matchId: String) {
        selectedMatchId.value = matchId
    }

    fun createNewMatch(match: NewMatch, onCreated: (String) -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            clearError()
            try {
                val matchId = createMatch(match)
                selectedMatchId.value = matchId
                onCreated(matchId)
            } catch (error: Exception) {
                reportError("Could not create the match", error)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun record(
        matchId: String,
        action: InningsAction,
        onRecorded: (() -> Unit)? = null
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            clearError()
            var recorded = false
            try {
                recordAction(matchId, action)
                recorded = true
            } catch (error: Exception) {
                reportError("Could not record that action", error)
            } finally {
                _isBusy.value = false
            }
            if (recorded) onRecorded?.invoke()
        }
    }

    fun undo(matchId: String, onUndone: (() -> Unit)? = null) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            clearError()
            var undone = false
            try {
                undoLastBall(matchId)
                undone = true
            } catch (error: Exception) {
                reportError("Could not undo the last ball", error)
            } finally {
                _isBusy.value = false
            }
            if (undone) onUndone?.invoke()
        }
    }

    fun startSecondInnings(
        matchId: String,
        striker: String,
        nonStriker: String,
        openingBowler: String,
        onStarted: (() -> Unit)? = null
    ) {
        if (!_isBusy.compareAndSet(false, true)) return
        viewModelScope.launch {
            clearError()
            var started = false
            try {
                // Invoke the injected use case, never the UI command of the same name.
                startSecondInningsUseCase.invoke(matchId, striker, nonStriker, openingBowler)
                started = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reportError("Could not start the second innings", error)
            } finally {
                _isBusy.value = false
            }
            if (started) onStarted?.invoke()
        }
    }

    fun claimMatch(matchId: String) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            clearError()
            try {
                repository.claimUnassignedMatch(matchId)
            } catch (error: Exception) {
                reportError("Could not associate this match with your account", error)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    private fun reportError(context: String, error: Throwable) {
        Log.e(TAG, context, error)
        _error.value = error.message?.takeIf { it.isNotBlank() } ?: context
    }

    private companion object {
        const val TAG = "ScoringViewModel"
    }
}
