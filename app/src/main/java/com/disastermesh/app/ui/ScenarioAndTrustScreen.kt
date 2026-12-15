package com.disastermesh.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.disastermesh.app.viewmodel.MeshViewModel

@Composable
fun ScenarioAndTrustScreen(viewModel: MeshViewModel) {
    val steps = remember { viewModel.scenarioSteps }
    val selectedRole by viewModel.selectedRole.collectAsState()
    var qrPayloadText by remember { mutableStateOf("") }
    var generatedQr by remember { mutableStateOf(viewModel.generateLocalResponderQrPayload()) }
    var responders by remember { mutableStateOf(viewModel.trustedResponders()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Demo Scenario Runner (Kotamangalam Flood)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Local Node: ${viewModel.localShortId()} • Role: ${selectedRole.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { viewModel.runFullDemoOnMesh() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Run Full Demo (Mesh Trigger)")
                }
                OutlinedButton(
                    onClick = { viewModel.clearAllMessages() },
                ) {
                    Text("Reset Store")
                }
            }
        }

        items(steps, key = { it.stepId }) { step ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${step.tLabel} • ${step.role.name}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = step.text,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    OutlinedButton(onClick = { viewModel.runScenarioStep(step) }) {
                        Text("Run")
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Fake-Alert Injector (Adversarial Tests)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { viewModel.injectBadSignature() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Bad Signature")
                    }
                    Button(
                        onClick = { viewModel.injectReplay() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Stale Replay")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { viewModel.injectUncorroborated() },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Uncorroborated Key")
                    }
                    Button(
                        onClick = { viewModel.injectFlood50() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4A148C)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("50-Msg Flood")
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Offline Responder QR Trust Onboarding",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Root-Signed Responder Certificate QR",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Image(
                        bitmap = generatedQr.second.asImageBitmap(),
                        contentDescription = "Responder Certificate QR",
                        modifier = Modifier.size(180.dp),
                    )
                    OutlinedTextField(
                        value = qrPayloadText,
                        onValueChange = { qrPayloadText = it },
                        label = { Text("Paste scanned meshcert:// QR payload") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val res = viewModel.importResponderQrPayload(qrPayloadText)
                                if (res.isSuccess) {
                                    qrPayloadText = ""
                                    responders = viewModel.trustedResponders()
                                }
                            },
                        ) {
                            Text("Verify & Trust Responder")
                        }
                        OutlinedButton(
                            onClick = { qrPayloadText = generatedQr.first },
                        ) {
                            Text("Test Self QR")
                        }
                    }
                    Text(
                        text = "Trusted Responders (${responders.size}): ${responders.joinToString { it.responderName }}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}
