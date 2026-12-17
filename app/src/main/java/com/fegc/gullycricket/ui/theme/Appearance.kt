package com.fegc.gullycricket.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

internal enum class AppAppearance(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

internal data class AppearanceState(val mode: AppAppearance, val select: (AppAppearance) -> Unit)
private val LocalAppearance = staticCompositionLocalOf { AppearanceState(AppAppearance.SYSTEM) {} }

@Composable
internal fun CricketAppearanceProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val preferences = remember(context) { context.applicationContext.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    var mode by remember(preferences) {
        mutableStateOf(runCatching { AppAppearance.valueOf(preferences.getString("mode", "SYSTEM") ?: "SYSTEM") }.getOrDefault(AppAppearance.SYSTEM))
    }
    val systemDark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalAppearance provides AppearanceState(mode) { next ->
        mode = next
        preferences.edit().putString("mode", next.name).apply()
    }) {
        GullyCricketTheme(darkTheme = when (mode) {
            AppAppearance.SYSTEM -> systemDark
            AppAppearance.LIGHT -> false
            AppAppearance.DARK -> true
        }, content = content)
    }
}

@Composable
internal fun AppearanceSettings() {
    val appearance = LocalAppearance.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Appearance", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppAppearance.entries.forEach { mode ->
                FilterChip(selected = mode == appearance.mode, onClick = { appearance.select(mode) }, label = { Text(mode.label) })
            }
        }
    }
}
