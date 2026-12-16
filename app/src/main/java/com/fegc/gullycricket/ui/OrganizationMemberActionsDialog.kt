package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.dp

@Composable
fun OrganizationMemberActionsDialog(
    organizationName: String,
    onDismiss: () -> Unit,
    onSuspend: (String) -> Unit,
    onRemove: (String) -> Unit,
    onReinvite: (String) -> Unit
) {
    var userId by remember { mutableStateOf("") }
    val valid = userId.trim().isNotBlank() && userId.trim().length <= 128
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage $organizationName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter the member's Firebase user ID. Owners cannot be removed.")
                OutlinedTextField(
                    value = userId,
                    onValueChange = { userId = it },
                    label = { Text("Member user ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(enabled = valid, onClick = { onSuspend(userId.trim()) }) {
                    Text("Suspend member")
                }
                TextButton(enabled = valid, onClick = { onReinvite(userId.trim()) }) {
                    Text("Reinstate as player")
                }
                TextButton(enabled = valid, onClick = { onRemove(userId.trim()) }) {
                    Text("Remove member")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
