package com.disastermesh.app.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.disastermesh.app.viewmodel.MeshViewModel

@Composable
fun DiagnosticsScreen(viewModel: MeshViewModel) {
    val context = LocalContext.current
    val diag by viewModel.diagnostics.collectAsState()
    val peers by viewModel.connectedPeers.collectAsState()
    val transportState by viewModel.transportState.collectAsState()
    val useBle by viewModel.useBleFallback.collectAsState()
    val logs by viewModel.logs.collectAsState()

    val lastSyncText = if (diag.lastSyncTimestampMs == 0L) {
        "Never"
    } else {
        DateUtils.getRelativeTimeSpanString(
            diag.lastSyncTimestampMs,
            System.currentTimeMillis(),
            DateUtils.SECOND_IN_MILLIS,
        ).toString()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = "Mesh Health & Diagnostics",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Transport: ${if (useBle) "BLE GATT Fallback" else "Nearby P2P_CLUSTER"}", fontWeight = FontWeight.SemiBold)
                            Text("Radio State: ${transportState.name}", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = useBle,
                            onCheckedChange = { viewModel.toggleBleFallback(it) },
                        )
                    }
                    Text("Connected Peers: ${peers.size}")
                    Text("Stored Messages: ${diag.storedMessages}")
                    Text("Sync Rounds: ${diag.totalSyncRounds} • Last Sync: $lastSyncText")
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Security & Gossip Drop Counters", fontWeight = FontWeight.SemiBold)
                    Text("Dropped Invalid Signature: ${diag.droppedInvalidSignature}")
                    Text("Dropped Duplicate ID: ${diag.droppedDuplicate}")
                    Text("Dropped TTL Exhausted: ${diag.droppedTtlZero}")
                    Text("Dropped Rate-Limited: ${diag.droppedRateLimited} (Muted keys: ${diag.mutedKeysCount})")
                    Text("Dropped Replay / Stale: ${diag.droppedReplay}")
                    Text("Total Accepted via Gossip: ${diag.totalMessagesReceived}")
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Active Peers (${peers.size})", fontWeight = FontWeight.SemiBold)
                    if (peers.isEmpty()) {
                        Text("No peers connected yet — ensure Bluetooth & Wi-Fi are ON.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        peers.forEach { peer ->
                            Text("• ${peer.displayName} (${peer.peerId}) • Quality ${peer.linkQuality}%", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        viewModel.buildExportLogsIntent()?.let { intent ->
                            context.startActivity(android.content.Intent.createChooser(intent, "Export Mesh Logs"))
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Export JSONL Logs")
                }
                OutlinedButton(onClick = { viewModel.clearLogs() }) {
                    Text("Clear Logs")
                }
            }
        }

        items(logs.reversed()) { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}
