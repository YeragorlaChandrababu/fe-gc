package com.fegc.gullycricket.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.OneTimeWorkRequestBuilder
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.domain.usecase.SyncMatchesUseCase
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException

interface MatchSyncScheduler {
    fun startObservingAuth()
    fun currentAccountId(): String?
    fun enqueueForCurrentAccount()
    fun enqueueOrganizationsForCurrentAccount() = Unit
}

@Singleton
class WorkManagerMatchSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firebaseAuth: FirebaseAuth
) : MatchSyncScheduler {
    private val workManager by lazy { WorkManager.getInstance(context) }

    @Volatile
    private var observedAccountId: String? = null

    @Volatile
    private var observingAuth = false

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        val currentAccountId = auth.currentUser?.uid
        val previousAccountId = observedAccountId
        if (previousAccountId != currentAccountId) {
            previousAccountId?.let(::cancelForAccount)
            observedAccountId = currentAccountId
        }
        if (currentAccountId == null) {
            workManager.cancelAllWorkByTag(SYNC_WORK_TAG)
            workManager.cancelAllWorkByTag(ORGANIZATION_SYNC_WORK_TAG)
        } else {
            scheduleForAccount(currentAccountId)
        }
    }

    @Synchronized
    override fun startObservingAuth() {
        if (observingAuth) return
        observingAuth = true
        firebaseAuth.addAuthStateListener(authStateListener)
    }

    override fun currentAccountId(): String? = firebaseAuth.currentUser?.uid

    override fun enqueueForCurrentAccount() {
        currentAccountId()?.let(::enqueueOneTime)
    }

    override fun enqueueOrganizationsForCurrentAccount() {
        currentAccountId()?.let(::enqueueOrganizationOneTime)
    }

    private fun scheduleForAccount(accountId: String) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodicRequest = PeriodicWorkRequestBuilder<MatchSyncWorker>(
            SYNC_INTERVAL_MINUTES,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setInputData(accountInput(accountId))
            .addTag(SYNC_WORK_TAG)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            periodicWorkName(accountId),
            ExistingPeriodicWorkPolicy.KEEP,
            periodicRequest
        )
        enqueueOneTime(accountId, constraints)
        val organizationPeriodic = PeriodicWorkRequestBuilder<OrganizationSyncWorker>(
            SYNC_INTERVAL_MINUTES, TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setInputData(accountInput(accountId))
            .addTag(ORGANIZATION_SYNC_WORK_TAG)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniquePeriodicWork(organizationPeriodicWorkName(accountId), ExistingPeriodicWorkPolicy.KEEP, organizationPeriodic)
        enqueueOrganizationOneTime(accountId, constraints)
    }

    private fun enqueueOneTime(
        accountId: String,
        constraints: Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    ) {
        val request = OneTimeWorkRequestBuilder<MatchSyncWorker>()
            .setConstraints(constraints)
            .setInputData(accountInput(accountId))
            .addTag(SYNC_WORK_TAG)
            .setInitialDelay(INITIAL_DELAY_SECONDS, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniqueWork(
            oneTimeWorkName(accountId),
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    private fun enqueueOrganizationOneTime(accountId: String, constraints: Constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()) {
        val request = OneTimeWorkRequestBuilder<OrganizationSyncWorker>()
            .setConstraints(constraints).setInputData(accountInput(accountId))
            .addTag(ORGANIZATION_SYNC_WORK_TAG)
            .setInitialDelay(INITIAL_DELAY_SECONDS, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS).build()
        workManager.enqueueUniqueWork(organizationOneTimeWorkName(accountId), ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    private fun cancelForAccount(accountId: String) {
        workManager.cancelUniqueWork(oneTimeWorkName(accountId))
        workManager.cancelUniqueWork(periodicWorkName(accountId))
        workManager.cancelUniqueWork(organizationOneTimeWorkName(accountId))
        workManager.cancelUniqueWork(organizationPeriodicWorkName(accountId))
    }

    private fun accountInput(accountId: String) = Data.Builder()
        .putString(MatchSyncWorker.KEY_ACCOUNT_ID, accountId)
        .build()

    private fun oneTimeWorkName(accountId: String) = "match-cloud-sync-once-$accountId"
    private fun periodicWorkName(accountId: String) = "match-cloud-sync-periodic-$accountId"
    private fun organizationOneTimeWorkName(accountId: String) = "organization-cloud-sync-once-$accountId"
    private fun organizationPeriodicWorkName(accountId: String) = "organization-cloud-sync-periodic-$accountId"

    private companion object {
        const val SYNC_WORK_TAG = "match-cloud-sync"
        const val ORGANIZATION_SYNC_WORK_TAG = "organization-cloud-sync"
        const val SYNC_INTERVAL_MINUTES = 15L
        const val INITIAL_DELAY_SECONDS = 15L
        const val BACKOFF_SECONDS = 30L
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface MatchSyncWorkerDependencies {
    fun syncMatchesUseCase(): SyncMatchesUseCase
    fun firebaseAuth(): FirebaseAuth
    fun cricketDatabase(): CricketDatabase
}

internal enum class MatchSyncOutcome {
    SUCCESS,
    FAILURE,
    RETRY
}

internal suspend fun executeMatchSync(
    expectedAccountId: String?,
    currentAccountId: String?,
    pendingRevisions: suspend () -> Map<String, Long> = { emptyMap() },
    maxPasses: Int = 3,
    sync: suspend () -> Unit
): MatchSyncOutcome {
    if (expectedAccountId == null) return MatchSyncOutcome.FAILURE
    if (currentAccountId != expectedAccountId) return MatchSyncOutcome.SUCCESS

    require(maxPasses > 0) { "At least one sync pass is required" }
    return try {
        var previousPending = pendingRevisions()
        var pass = 0
        while (pass < maxPasses) {
            sync()
            pass++
            val currentPending = pendingRevisions()
            if (currentPending.isEmpty() || currentPending == previousPending) {
                return MatchSyncOutcome.SUCCESS
            }
            previousPending = currentPending
        }
        // New revisions kept arriving through every bounded pass. Ask WorkManager
        // to run again instead of reporting this drain as complete.
        MatchSyncOutcome.RETRY
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        MatchSyncOutcome.RETRY
    }
}

class MatchSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val expectedAccountId = inputData.getString(KEY_ACCOUNT_ID)
        if (expectedAccountId == null) return Result.failure()

        val dependencies = EntryPointAccessors.fromApplication(
            applicationContext,
            MatchSyncWorkerDependencies::class.java
        )
        return when (
            executeMatchSync(
                expectedAccountId = expectedAccountId,
                currentAccountId = dependencies.firebaseAuth().currentUser?.uid,
                pendingRevisions = {
                    dependencies.cricketDatabase().syncOutboxDao()
                        .getPendingSyncChanges(expectedAccountId)
                        .associate { it.matchId to it.revision }
                }
            ) {
                adoptGuestData(dependencies.cricketDatabase(), expectedAccountId) {
                    dependencies.firebaseAuth().currentUser?.uid == expectedAccountId
                }
                if (dependencies.firebaseAuth().currentUser?.uid == expectedAccountId) dependencies.syncMatchesUseCase()
            }
        ) {
            MatchSyncOutcome.SUCCESS -> Result.success()
            MatchSyncOutcome.FAILURE -> Result.failure()
            MatchSyncOutcome.RETRY -> Result.retry()
        }
    }

    companion object {
        const val KEY_ACCOUNT_ID = "account_id"
    }
}
