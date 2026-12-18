package com.fegc.gullycricket.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.domain.repository.OrganizationRepository
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException

@EntryPoint
@InstallIn(SingletonComponent::class)
interface OrganizationSyncWorkerDependencies {
    fun organizationRepository(): OrganizationRepository
    fun firebaseAuth(): FirebaseAuth
    fun cricketDatabase(): CricketDatabase
    fun matchSyncScheduler(): MatchSyncScheduler
    fun ensureUserProfile(): com.fegc.gullycricket.domain.usecase.EnsureUserProfileUseCase
}

class OrganizationSyncWorker(appContext: Context, workerParams: WorkerParameters) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val expectedAccountId = inputData.getString(MatchSyncWorker.KEY_ACCOUNT_ID) ?: return Result.failure()
        val dependencies = EntryPointAccessors.fromApplication(applicationContext, OrganizationSyncWorkerDependencies::class.java)
        if (dependencies.firebaseAuth().currentUser?.uid != expectedAccountId) return Result.success()
        return try {
            adoptGuestData(dependencies.cricketDatabase(), expectedAccountId) {
                dependencies.firebaseAuth().currentUser?.uid == expectedAccountId
            }
            repeat(3) {
                val dao = dependencies.cricketDatabase().organizationSyncDao()
                // Always run at least one restore pass, including a new device with an empty outbox.
                if (dependencies.firebaseAuth().currentUser?.uid != expectedAccountId) return Result.success()
                dependencies.organizationRepository().syncLinkedOrganizations(expectedAccountId)
                if (dao.getPending(expectedAccountId).isEmpty()) {
                    if (dependencies.firebaseAuth().currentUser?.uid == expectedAccountId) {
                        // Teams and leagues may now make stored match associations restorable.
                        dependencies.matchSyncScheduler().enqueueForCurrentAccount()
                        dependencies.ensureUserProfile()(expectedAccountId)
                    }
                    return Result.success()
                }
            }
            Result.retry()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            android.util.Log.w("OrganizationSync", "Organization backup will retry", failure)
            Result.retry()
        }
    }
}
