package com.fegc.gullycricket

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.fegc.gullycricket.ui.GullyCricketApp
import com.fegc.gullycricket.ui.theme.GullyCricketTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GullyCricketTheme {
                GullyCricketApp()
            }
        }
    }
}
