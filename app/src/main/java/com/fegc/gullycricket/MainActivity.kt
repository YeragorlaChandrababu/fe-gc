package com.fegc.gullycricket

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.fegc.gullycricket.ui.GullyCricketApp
import com.fegc.gullycricket.ui.CricketLaunchScreen
import com.fegc.gullycricket.ui.theme.CricketAppearanceProvider
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @javax.inject.Inject
    lateinit var syncSchedulerProvider: javax.inject.Provider<com.fegc.gullycricket.data.sync.MatchSyncScheduler>

    override fun onStart() {
        super.onStart()
        if (com.google.firebase.FirebaseApp.getApps(this).isNotEmpty()) {
            syncSchedulerProvider.get().enqueueOrganizationsForCurrentAccount()
            syncSchedulerProvider.get().enqueueForCurrentAccount()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val systemSplash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // The platform window is background-only. Hand off immediately when
        // Compose is ready so it cannot obscure the branded ring animation.
        systemSplash.setOnExitAnimationListener { provider -> provider.remove() }
        enableEdgeToEdge()
        val freshLaunch = savedInstanceState == null
        setContent {
            CricketAppearanceProvider {
                var launching by remember { mutableStateOf(freshLaunch) }
                LaunchedEffect(Unit) {
                    if (launching) {
                        delay(850)
                        launching = false
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    // Do not initialize navigation or expose its controls under the overlay.
                    if (!launching) GullyCricketApp()
                    AnimatedVisibility(visible = launching, exit = fadeOut(tween(150))) {
                        CricketLaunchScreen()
                    }
                }
            }
        }
    }
}
