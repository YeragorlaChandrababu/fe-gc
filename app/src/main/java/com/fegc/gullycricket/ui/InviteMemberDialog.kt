package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
fun InviteMemberDialog(
    title: String,
    roles: List<String>,
    onDismiss: () -> Unit,
    onInvite: (String, String) -> Unit
) {
    var userId by remember { mutableStateOf("") }
    var selectedRole by remember(roles) { mutableStateOf(roles.firstOrNull().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter the recipient's Firebase user ID. They can find it on their Account screen.")
                OutlinedTextField(
                    value = userId,
                    onValueChange = { userId = it },
                    label = { Text("Firebase user ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Assign role")
                roles.chunked(2).forEach { roleRow ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        roleRow.forEach { role ->
                            FilterChip(
                                selected = selectedRole == role,
                                onClick = { selectedRole = role },
                                label = { Text(role.lowercase().replace('_', ' ')) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onInvite(userId.trim(), selectedRole) },
                enabled = userId.trim().isNotBlank() && selectedRole.isNotBlank()
            ) { Text("Send invitation") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
