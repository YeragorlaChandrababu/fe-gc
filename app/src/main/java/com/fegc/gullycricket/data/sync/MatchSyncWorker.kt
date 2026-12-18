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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import com.fegc.gullycricket.domain.model.MatchSyncSummary
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges

interface MatchSyncScheduler {
    fun startObservingAuth()
    fun currentAccountId(): String?
    fun enqueueForCurrentAccount()
    fun enqueueOrganizationsForCurrentAccount() = Unit
    val latestMatchSyncSummary: Flow<MatchSyncSummary?> get() = flowOf(null)
}

@Singleton
class WorkManagerMatchSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : MatchSyncScheduler {
    private val workManager by lazy { WorkManager.getInstance(context) }

    private val _latestMatchSyncSummary = MutableStateFlow<MatchSyncSummary?>(null)
    override val latestMatchSyncSummary: Flow<MatchSyncSummary?> = _latestMatchSyncSummary

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private data class LiveSession(
        val accountId: String,
        val matches: Channel<Unit> = Channel(Channel.CONFLATED),
        val organizations: Channel<Unit> = Channel(Channel.CONFLATED),
        val jobs: MutableList<Job> = mutableListOf(),
        val registrations: MutableList<ListenerRegistration> = mutableListOf()
    ) {
        fun close() {
            registrations.forEach { it.remove() }
            jobs.forEach { it.cancel() }
            matches.close()
            organizations.close()
        }
    }

    @Volatile
    private var liveSession: LiveSession? = null

    @Volatile
    private var observedAccountId: String? = null

    @Volatile
    private var observingAuth = false

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        val currentAccountId = auth.currentUser?.uid
        val previousAccountId = observedAccountId
        if (previousAccountId != currentAccountId) {
            liveSession?.close()
            liveSession = null
            _latestMatchSyncSummary.value = null
            previousAccountId?.let(::cancelForAccount)
            observedAccountId = currentAccountId
        }
        if (currentAccountId == null) {
            workManager.cancelAllWorkByTag(SYNC_WORK_TAG)
            workManager.cancelAllWorkByTag(ORGANIZATION_SYNC_WORK_TAG)
        } else if (liveSession?.accountId != currentAccountId) {
            startLiveSync(currentAccountId)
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
        currentAccountId()?.let { accountId ->
            liveSession?.takeIf { it.accountId == accountId }?.matches?.trySend(Unit)
            enqueueOneTime(accountId)
        }
    }

    override fun enqueueOrganizationsForCurrentAccount() {
        currentAccountId()?.let { accountId ->
            liveSession?.takeIf { it.accountId == accountId }?.organizations?.trySend(Unit)
            enqueueOrganizationOneTime(accountId)
        }
    }

    // The in-process lane is conflated: ten deliveries during one network request
    // generate one follow-up pass, not ten delayed WorkManager jobs.
    // WorkManager remains a durable fallback if the app is backgrounded or killed.
    private fun startLiveSync(accountId: String) {
        val session = LiveSession(accountId)
        liveSession = session
        fun isCurrent() = currentAccountId() == accountId && liveSession === session
        val matchDependencies = EntryPointAccessors.fromApplication(
            context.applicationContext, MatchSyncWorkerDependencies::class.java
        )
        val organizationDependencies = EntryPointAccessors.fromApplication(
            context.applicationContext, OrganizationSyncWorkerDependencies::class.java
        )
        session.jobs += scope.launch {
            for (ignored in session.matches) {
                delay(COALESCE_MILLIS)
                if (!isCurrent()) break
                try {
                    withTimeout(LIVE_TIMEOUT_MILLIS) {
                        adoptGuestData(matchDependencies.cricketDatabase(), accountId, ::isCurrent)
                        if (isCurrent()) {
                            val summary = matchDependencies.syncMatchesUseCase()()
                            if (isCurrent()) _latestMatchSyncSummary.value = summary
                        }
                    }
                } catch (timeout: TimeoutCancellationException) {
                    android.util.Log.w("MatchSync", "Live match sync timed out; durable backup will retry")
                    if (isCurrent()) enqueueOneTime(accountId)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    android.util.Log.w("MatchSync", "Live match sync deferred", failure)
                    if (isCurrent()) enqueueOneTime(accountId)
                }
            }
        }
        session.jobs += scope.launch {
            for (ignored in session.organizations) {
                delay(COALESCE_MILLIS)
                if (!isCurrent()) break
                try {
                    withTimeout(LIVE_TIMEOUT_MILLIS) {
                        adoptGuestData(organizationDependencies.cricketDatabase(), accountId, ::isCurrent)
                        if (isCurrent()) organizationDependencies.organizationRepository().syncLinkedOrganizations(accountId)
                    }
                    // A restored league/team may unlock foreign-key associations
                    // that the match restore intentionally left unlinked.
                    if (isCurrent()) session.matches.trySend(Unit)
                } catch (timeout: TimeoutCancellationException) {
                    android.util.Log.w("MatchSync", "Live league sync timed out; durable backup will retry")
                    if (isCurrent()) enqueueOrganizationOneTime(accountId)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    android.util.Log.w("MatchSync", "Live league sync deferred", failure)
                    if (isCurrent()) enqueueOrganizationOneTime(accountId)
                }
            }
        }
        val privateMatches = firestore.collection("users").document(accountId).collection("matches")
        val ownTournaments = firestore.collection("tournaments").whereEqualTo("ownerId", accountId)
        session.registrations += privateMatches.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (!isCurrent()) return@addSnapshotListener
            if (error != null) android.util.Log.w("MatchSync", "Private match listener failed", error)
            else if (snapshot != null && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites()) {
                session.matches.trySend(Unit)
            }
        }
        session.registrations += ownTournaments.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (!isCurrent()) return@addSnapshotListener
            if (error != null) android.util.Log.w("MatchSync", "Tournament listener failed", error)
            else if (snapshot != null && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites()) {
                session.organizations.trySend(Unit)
            }
        }
        session.organizations.trySend(Unit)
        session.matches.trySend(Unit)
    }

    private fun scheduleForAccount(accountId: String) {
        // Retire old chains (one delayed job per delivery) on upgrade.
        workManager.cancelUniqueWork("match-cloud-sync-once-$accountId")
        workManager.cancelUniqueWork("organization-cloud-sync-once-$accountId")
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
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniqueWork(
            oneTimeWorkName(accountId),
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    private fun enqueueOrganizationOneTime(accountId: String, constraints: Constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()) {
        val request = OneTimeWorkRequestBuilder<OrganizationSyncWorker>()
            .setConstraints(constraints).setInputData(accountInput(accountId))
            .addTag(ORGANIZATION_SYNC_WORK_TAG)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS).build()
        workManager.enqueueUniqueWork(organizationOneTimeWorkName(accountId), ExistingWorkPolicy.KEEP, request)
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

    private fun oneTimeWorkName(accountId: String) = "match-cloud-sync-once-v2-$accountId"
    private fun periodicWorkName(accountId: String) = "match-cloud-sync-periodic-$accountId"
    private fun organizationOneTimeWorkName(accountId: String) = "organization-cloud-sync-once-v2-$accountId"
    private fun organizationPeriodicWorkName(accountId: String) = "organization-cloud-sync-periodic-$accountId"

    private companion object {
        const val SYNC_WORK_TAG = "match-cloud-sync"
        const val ORGANIZATION_SYNC_WORK_TAG = "organization-cloud-sync"
        const val SYNC_INTERVAL_MINUTES = 15L
        const val COALESCE_MILLIS = 300L
        const val LIVE_TIMEOUT_MILLIS = 45_000L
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
