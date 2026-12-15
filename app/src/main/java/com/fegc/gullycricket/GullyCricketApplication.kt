package com.fegc.gullycricket

import android.app.Application
import com.google.firebase.FirebaseApp
import dagger.hilt.android.HiltAndroidApp
import com.fegc.gullycricket.data.sync.MatchSyncScheduler
import javax.inject.Inject
import javax.inject.Provider

@HiltAndroidApp
class GullyCricketApplication : Application() {
    @Inject
    lateinit var matchSyncSchedulerProvider: Provider<MatchSyncScheduler>

    override fun onCreate() {
        super.onCreate()

        // FirebaseInitProvider initializes Firebase before Application.onCreate in the
        // real app. Robolectric repository tests may not have Firebase configured.
        // Keep the dependency lazy so those tests can use Room without creating FirebaseAuth.
        if (FirebaseApp.getApps(this).isNotEmpty()) {
            matchSyncSchedulerProvider.get().startObservingAuth()
        }
    }
}
