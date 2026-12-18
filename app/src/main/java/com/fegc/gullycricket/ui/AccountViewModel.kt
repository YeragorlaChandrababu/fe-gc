package com.fegc.gullycricket.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fegc.gullycricket.domain.model.Account
import com.fegc.gullycricket.domain.model.UserProfile
import com.fegc.gullycricket.domain.usecase.ObserveAccountUseCase
import com.fegc.gullycricket.domain.usecase.EnsureUserProfileUseCase
import com.fegc.gullycricket.domain.usecase.ObserveUserProfileUseCase
import com.fegc.gullycricket.domain.usecase.UpdateDisplayNameUseCase
import com.fegc.gullycricket.domain.usecase.RegisterWithEmailUseCase
import com.fegc.gullycricket.domain.usecase.SendPasswordResetEmailUseCase
import com.fegc.gullycricket.domain.usecase.SignInWithGoogleUseCase
import com.fegc.gullycricket.domain.usecase.SignInWithEmailUseCase
import com.fegc.gullycricket.domain.usecase.SignOutUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CancellationException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.FirebaseNetworkException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountUiState(
    val account: Account? = null,
    val profile: UserProfile? = null,
    val isBusy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val syncSummary: String? = null,
    val googleError: String? = null,
    val pendingChanges: Int? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AccountViewModel @Inject constructor(
    observeAccount: ObserveAccountUseCase,
    private val signInWithEmail: SignInWithEmailUseCase,
    private val signInWithGoogleUseCase: SignInWithGoogleUseCase,
    private val registerWithEmail: RegisterWithEmailUseCase,
    private val sendPasswordResetEmail: SendPasswordResetEmailUseCase,
    private val signOutAccount: SignOutUseCase,
    private val database: com.fegc.gullycricket.data.local.CricketDatabase,
    observeUserProfile: ObserveUserProfileUseCase,
    private val ensureUserProfile: EnsureUserProfileUseCase,
    private val updateDisplayName: UpdateDisplayNameUseCase,
    private val syncScheduler: com.fegc.gullycricket.data.sync.MatchSyncScheduler
) : ViewModel() {
    private val _state = MutableStateFlow(AccountUiState())
    val state: StateFlow<AccountUiState> = _state

    init {
        syncScheduler.latestMatchSyncSummary.onEach { summary ->
            _state.update { current ->
                current.copy(syncSummary = summary?.let {
                    if (it.conflicts > 0) "${it.conflicts} private match(es) need review. Conflicting scorebooks were preserved."
                    else "Last match check: ${it.uploaded} uploaded, ${it.restored} restored."
                })
            }
        }.launchIn(viewModelScope)
        _state.map { it.account?.id }.distinctUntilChanged().flatMapLatest { id ->
            if (id == null) flowOf(null)
            else combine(database.syncOutboxDao().observePendingCount(id), database.organizationSyncDao().observePendingCount(id)) { matches, organizations -> matches + organizations }
        }.onEach { count -> _state.update { it.copy(pendingChanges = count) } }.launchIn(viewModelScope)
        observeAccount()
            .flatMapLatest { account ->
                _state.update { it.copy(account = account, profile = null, syncSummary = null) }
                if (account == null) {
                    flowOf(null)
                } else {
                    ensureProfileFor(account.id)
                    observeUserProfile(account.id)
                        .catch { error ->
                            reportError("Could not load your profile", error)
                            emit(null)
                        }
                }
            }
            .onEach { profile -> _state.update { it.copy(profile = profile) } }
            .catch { error -> reportError("Could not observe account profile", error) }
            .launchIn(viewModelScope)
    }

    fun signIn(email: String, password: String) {
        if (_state.value.isBusy) return
        perform("Could not sign in") { signInWithEmail(email, password) }
    }

    fun register(email: String, password: String, displayName: String) {
        if (_state.value.isBusy) return
        perform("Could not create account") {
            registerWithEmail(email, password, displayName)
            _state.value.account?.id?.let { updateDisplayName(it, displayName) }
        }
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

    fun clearGoogleError() {
        _state.update { it.copy(googleError = null) }
    }

    fun googleSignInFailed(message: String) {
        _state.update { it.copy(googleError = message) }
    }

    fun signInWithGoogle(idToken: String) {
        if (_state.value.isBusy) return
        _state.update { it.copy(isBusy = true, error = null, googleError = null, notice = null) }
        viewModelScope.launch {
            try {
                val account = signInWithGoogleUseCase(idToken)
                // Auth success must be reflected immediately, even while Firestore
                // profile initialization is still pending.
                _state.update { current ->
                    current.copy(account = account,
                        profile = current.profile.takeIf { current.account?.id == account.id },
                        notice = "Signed in with Google", googleError = null)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w(TAG, "Google Firebase authentication failed: " + (failure as? FirebaseAuthException)?.errorCode)
                val message = when (failure) {
                    is FirebaseNetworkException -> "Couldn't connect to Firebase. Check your connection and retry."
                    is FirebaseAuthException -> "Google account verification failed (${failure.errorCode}). Check the Google provider and APK signing fingerprints in Firebase."
                    else -> "Google account verification could not finish. Retry or check the sign-in configuration."
                }
                googleSignInFailed(message)
            } finally {
                _state.update { it.copy(isBusy = false) }
            }
        }
    }

    fun saveDisplayName(displayName: String) {
        val userId = _state.value.account?.id ?: return
        if (_state.value.isBusy) return
        perform("Could not update profile") { updateDisplayName(userId, displayName) }
    }

    private fun ensureProfileFor(userId: String) {
        viewModelScope.launch {
            try {
                ensureUserProfile(userId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // A profile permission failure must not present as a failed login.
                Log.w(TAG, "Authenticated account profile initialization failed", error)
                _state.update { current ->
                    if (current.account?.id == userId) current.copy(notice = "Signed in. Your cloud profile could not be initialized yet.") else current
                }
            }
        }
    }

    fun syncNow() {
        val accountId = _state.value.account?.id ?: return
        if (syncScheduler.currentAccountId() != accountId) return
        syncScheduler.enqueueOrganizationsForCurrentAccount()
        syncScheduler.enqueueForCurrentAccount()
        _state.update { it.copy(notice = "Sync requested. Local scoring remains available while backup runs.") }
    }

    fun showError(message: String) {
        _state.update { it.copy(error = message) }
    }

    fun signOut() {
        signOutAccount()
        _state.update { it.copy(error = null, notice = null, syncSummary = null) }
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
