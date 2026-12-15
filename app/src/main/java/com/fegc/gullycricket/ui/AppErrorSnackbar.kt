package com.fegc.gullycricket.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember

@Composable
fun rememberAppSnackbarHostState(): SnackbarHostState = remember { SnackbarHostState() }

@Composable
fun ShowAppSnackbar(
    message: String?,
    hostState: SnackbarHostState,
    onDismiss: () -> Unit
) {
    LaunchedEffect(message) {
        val errorMessage = message ?: return@LaunchedEffect
        hostState.showSnackbar(errorMessage, withDismissAction = true)
        onDismiss()
    }
}

@Composable
fun ShowAppErrorSnackbar(
    message: String?,
    hostState: SnackbarHostState,
    onDismiss: () -> Unit
) {
    ShowAppSnackbar(message, hostState, onDismiss)
}
