package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fegc.gullycricket.domain.model.OrganizationMembership
import com.fegc.gullycricket.domain.model.OrganizationAuditEvent
import com.fegc.gullycricket.domain.model.MembershipStatus

@Composable
fun OrganizationMemberActionsDialog(
    organizationName: String,
    members: List<OrganizationMembership>,
    auditEvents: List<OrganizationAuditEvent>,
    onDismiss: () -> Unit,
    onSuspend: (String) -> Unit,
    onRemove: (String) -> Unit,
    onReinvite: (String) -> Unit,
    onInvite: (String) -> Unit,
    onChangeRole: (String, String) -> Unit,
    availableRoles: List<String>
) {
    var userId by remember { mutableStateOf("") }
    val valid = userId.trim().isNotBlank() && userId.trim().length <= 128
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Members · $organizationName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${members.size} members", style = MaterialTheme.typography.labelLarge)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                    items(members, key = { it.userId }) { member ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(member.displayName.ifBlank { member.userId }, style = MaterialTheme.typography.bodyMedium)
                                if (member.displayName.isNotBlank()) {
                                    Text(member.userId, style = MaterialTheme.typography.labelSmall)
                                }
                                Text(member.role.lowercase().replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.labelSmall)
                            }
                            Text(member.status.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall)
                            if (member.role != "OWNER") {
                                Column {
                                    availableRoles.filter { it != member.role }.forEach { role ->
                                        TextButton(
                                            enabled = member.status == MembershipStatus.ACTIVE,
                                            onClick = { onChangeRole(member.userId, role) }
                                        ) { Text("Set $role") }
                                    }
                                    TextButton(onClick = {
                                        if (member.status == MembershipStatus.SUSPENDED) onReinvite(member.userId)
                                        else onSuspend(member.userId)
                                    }) { Text(if (member.status == MembershipStatus.SUSPENDED) "Reinstate" else "Suspend") }
                                    TextButton(onClick = { onRemove(member.userId) }) { Text("Remove") }
                                }
                            }
                        }
                    }
                }
                Text("Recent activity", style = MaterialTheme.typography.titleSmall)
                if (auditEvents.isEmpty()) Text("No member activity recorded yet.", style = MaterialTheme.typography.bodySmall)
                else auditEvents.take(8).forEach { event ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(event.action.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.bodyMedium)
                        Text("${event.targetUserId} · by ${event.actorId}", style = MaterialTheme.typography.labelSmall)
                        val changes = listOf(
                            event.previousRole.takeIf { it.isNotBlank() }?.let { "$it → ${event.newRole.ifBlank { "removed" }}" },
                            event.previousStatus.takeIf { it.isNotBlank() }?.let { "$it → ${event.newStatus.ifBlank { "removed" }}" }
                        ).filterNotNull().joinToString(" · ")
                        if (changes.isNotBlank()) Text(changes, style = MaterialTheme.typography.labelSmall)
                    }
                }
                OutlinedTextField(
                    value = userId,
                    onValueChange = { userId = it },
                    label = { Text("Invite by Firebase user ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onInvite(userId.trim()) }) {
                Text("Invite as player")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}
