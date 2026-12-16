package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fegc.gullycricket.domain.model.OrganizationInvitation

@Composable
fun OrganizationInvitationsDialog(invitations: List<OrganizationInvitation>, onAccept: (OrganizationInvitation) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("My invitations") }, text = {
        Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (invitations.isEmpty()) Text("You're all caught up. New team and tournament invitations will appear here.")
            else invitations.forEach { invitation -> Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(invitation.organizationName, style = MaterialTheme.typography.titleMedium)
                    Text(invitation.organizationType.name.lowercase() + " • " + invitation.role.lowercase().replace('_', ' '), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { onAccept(invitation) }) { Text("Accept invitation") }
                }
            } }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } })
}
