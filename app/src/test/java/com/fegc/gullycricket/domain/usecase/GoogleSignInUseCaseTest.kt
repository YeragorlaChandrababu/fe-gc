package com.fegc.gullycricket.domain.usecase

import com.fegc.gullycricket.domain.model.Account
import com.fegc.gullycricket.domain.repository.AccountRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleSignInUseCaseTest {
    @Test
    fun returnsAuthenticatedAccountFromRepository() = runTest {
        val repo = FakeAccountRepository()
        val account = SignInWithGoogleUseCase(repo)("test-token")
        assertEquals(repo.account, account)
        assertEquals(1, repo.calls)
    }

    @Test
    fun blankTokenNeverReachesRepository() = runTest {
        val repo = FakeAccountRepository()
        assertTrue(runCatching { SignInWithGoogleUseCase(repo)(" ") }.isFailure)
        assertEquals(0, repo.calls)
    }

    private class FakeAccountRepository : AccountRepository {
        val account = Account("test-user", "user@example.com", "Test Player")
        var calls = 0
        override fun observeAccount() = flowOf<Account?>(null)
        override suspend fun signIn(email: String, password: String) = Unit
        override suspend fun register(email: String, password: String) = Unit
        override suspend fun sendPasswordResetEmail(email: String) = Unit
        override suspend fun signInWithGoogle(idToken: String): Account {
            calls++
            return account
        }
        override fun signOut() = Unit
    }
}
