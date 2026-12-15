package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

@Composable
fun AcceptInvitationDialog(
    title: String,
    organizationLabel: String,
    onDismiss: () -> Unit,
    onAccept: (String) -> Unit
) {
    var organizationId by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = organizationId,
                onValueChange = { organizationId = it },
                label = { Text(organizationLabel) },
                supportingText = { Text("Ask the inviter to share this ID with you.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onAccept(organizationId.trim()) },
                enabled = organizationId.trim().isNotBlank()
            ) { Text("Accept invitation") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
