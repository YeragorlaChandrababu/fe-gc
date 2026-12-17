package com.fegc.gullycricket.domain.usecase

import com.fegc.gullycricket.domain.model.Account
import com.fegc.gullycricket.domain.repository.AccountRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class ObserveAccountUseCase @Inject constructor(
    private val repository: AccountRepository
) {
    operator fun invoke(): Flow<Account?> = repository.observeAccount()
}

class SignInWithEmailUseCase @Inject constructor(
    private val repository: AccountRepository
) {
    suspend operator fun invoke(email: String, password: String) {
        require(email.isNotBlank()) { "Enter your email address" }
        require(email.trim().contains('@')) { "Enter a valid email address" }
        require(password.isNotBlank()) { "Enter your password" }
        repository.signIn(email.trim(), password)
    }
}

class RegisterWithEmailUseCase @Inject constructor(
    private val repository: AccountRepository
) {
    suspend operator fun invoke(email: String, password: String, displayName: String? = null) {
        require(email.isNotBlank()) { "Enter your email address" }
        require(email.trim().contains('@')) { "Enter a valid email address" }
        require(password.length >= 6) { "Password must be at least 6 characters" }
        if (displayName == null) repository.register(email.trim(), password)
        else repository.register(email.trim(), password, com.fegc.gullycricket.domain.model.validateDisplayName(displayName))
    }
}

class SendPasswordResetEmailUseCase @Inject constructor(
    private val repository: AccountRepository
) {
    suspend operator fun invoke(email: String) {
        require(email.isNotBlank()) { "Enter your email address" }
        require(email.trim().contains('@')) { "Enter a valid email address" }
        repository.sendPasswordResetEmail(email.trim())
    }
}

class SignInWithGoogleUseCase @Inject constructor(
    private val repository: AccountRepository
) {
    suspend operator fun invoke(idToken: String): Account {
        require(idToken.isNotBlank()) { "Google sign-in did not return an ID token" }
        return repository.signInWithGoogle(idToken)
    }
}

class SignOutUseCase @Inject constructor(
    private val repository: AccountRepository
) {
    operator fun invoke() = repository.signOut()
}
