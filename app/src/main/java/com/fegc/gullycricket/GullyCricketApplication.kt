package com.fegc.gullycricket

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import com.fegc.gullycricket.data.sync.MatchSyncScheduler
import javax.inject.Inject

@HiltAndroidApp
class GullyCricketApplication : Application() {
    @Inject
    lateinit var matchSyncScheduler: MatchSyncScheduler

    override fun onCreate() {
        super.onCreate()
        matchSyncScheduler.startObservingAuth()
    }
}
