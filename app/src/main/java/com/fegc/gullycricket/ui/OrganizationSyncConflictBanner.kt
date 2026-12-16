package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fegc.gullycricket.domain.model.OrganizationSyncConflict

@Composable
fun OrganizationSyncConflictBanner(
    conflicts: List<OrganizationSyncConflict>,
    onKeepLocal: (OrganizationSyncConflict) -> Unit,
    onUseCloud: (OrganizationSyncConflict) -> Unit
) {
    if (conflicts.isEmpty()) return
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                text = "Synchronization paused for ${conflicts.size} organization(s)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = "A newer cloud version was found. Your local edits are preserved. Choosing Keep local explicitly replaces the newer cloud snapshot on the next sync.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            conflicts.forEach { conflict ->
                Text(
                    text = "${conflict.organizationType.name.lowercase().replaceFirstChar { it.uppercase() }} · ${conflict.organizationId} · cloud v${conflict.remoteVersion}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onKeepLocal(conflict) }) {
                        Text("Keep local")
                    }
                    androidx.compose.material3.OutlinedButton(onClick = { onUseCloud(conflict) }) {
                        Text("Use cloud version")
                    }
                }
            }
        }
    }
}
