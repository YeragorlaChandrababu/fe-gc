package com.fegc.gullycricket.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fegc.gullycricket.domain.model.Account
import com.fegc.gullycricket.domain.usecase.ObserveAccountUseCase
import com.fegc.gullycricket.domain.usecase.RegisterWithEmailUseCase
import com.fegc.gullycricket.domain.usecase.SendPasswordResetEmailUseCase
import com.fegc.gullycricket.domain.usecase.SignInWithGoogleUseCase
import com.fegc.gullycricket.domain.usecase.SignInWithEmailUseCase
import com.fegc.gullycricket.domain.usecase.SignOutUseCase
import com.fegc.gullycricket.domain.usecase.SyncMatchesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountUiState(
    val account: Account? = null,
    val isBusy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val syncSummary: String? = null
)

@HiltViewModel
class AccountViewModel @Inject constructor(
    observeAccount: ObserveAccountUseCase,
    private val signInWithEmail: SignInWithEmailUseCase,
    private val signInWithGoogleUseCase: SignInWithGoogleUseCase,
    private val registerWithEmail: RegisterWithEmailUseCase,
    private val sendPasswordResetEmail: SendPasswordResetEmailUseCase,
    private val signOutAccount: SignOutUseCase,
    private val syncMatchData: SyncMatchesUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(AccountUiState())
    val state: StateFlow<AccountUiState> = _state

    init {
        observeAccount()
            .onEach { account -> _state.update { it.copy(account = account) } }
            .catch { error -> reportError("Could not observe account", error) }
            .launchIn(viewModelScope)
    }

    fun signIn(email: String, password: String) {
        if (_state.value.isBusy) return
        perform("Could not sign in") { signInWithEmail(email, password) }
    }

    fun register(email: String, password: String) {
        if (_state.value.isBusy) return
        perform("Could not create account") { registerWithEmail(email, password) }
    }

    fun sendPasswordReset(email: String) {
        if (_state.value.isBusy) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, notice = null) }
            try {
                sendPasswordResetEmail(email)
                _state.update {
                    it.copy(notice = "Password reset email sent. Check your inbox.")
                }
            } catch (error: Exception) {
                reportError("Could not send password reset email", error)
            } finally {
                _state.update { it.copy(isBusy = false) }
            }
        }
    }

    fun signInWithGoogle(idToken: String) {
        if (_state.value.isBusy) return
        perform("Could not sign in with Google") { signInWithGoogleUseCase(idToken) }
    }

    fun showError(message: String) {
        _state.update { it.copy(error = message) }
    }

    fun signOut() {
        signOutAccount()
        _state.update { it.copy(error = null, notice = null, syncSummary = null) }
    }

    fun syncMatches() {
        if (_state.value.account == null) {
            showError("Sign in before syncing matches")
            return
        }
        if (_state.value.isBusy) return
        viewModelScope.launch {
            _state.update {
                it.copy(isBusy = true, error = null, notice = null, syncSummary = null)
            }
            try {
                val summary = syncMatchData()
                _state.update {
                    it.copy(
                        syncSummary = "Uploaded ${summary.uploaded}, restored ${summary.restored}, " +
                            "${summary.unchanged} unchanged, ${summary.conflicts} conflicts. " +
                            "Teams and tournaments remain on this device."
                    )
                }
            } catch (error: Exception) {
                reportError("Could not sync match data", error)
            } finally {
                _state.update { it.copy(isBusy = false) }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    private fun perform(context: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, notice = null) }
            try {
                action()
            } catch (error: Exception) {
                reportError(context, error)
            } finally {
                _state.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun reportError(context: String, error: Throwable) {
        Log.e(TAG, context, error)
        _state.update {
            it.copy(
                error = error.message?.takeIf(String::isNotBlank) ?: context,
                notice = null
            )
        }
    }

    private companion object {
        const val TAG = "AccountViewModel"
    }
}
