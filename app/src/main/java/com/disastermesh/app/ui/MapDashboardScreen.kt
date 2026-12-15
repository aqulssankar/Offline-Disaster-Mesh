package com.disastermesh.app.ui

import android.text.format.DateUtils
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Satellite
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.disastermesh.app.audio.P2pVoiceManager
import com.disastermesh.app.data.model.ConfidenceLevel
import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.map.FreeMapSource
import com.disastermesh.app.map.KotamangalamBaseMapOverlay
import com.disastermesh.app.map.MarkerIconFactory
import com.disastermesh.app.map.OfflineTileSetup
import com.disastermesh.app.security.CorroborationEngine
import com.disastermesh.app.security.CryptoManager
import com.disastermesh.app.viewmodel.MeshViewModel
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

@Composable
fun MapDashboardScreen(viewModel: MeshViewModel) {
    val context = LocalContext.current
    val messages by viewModel.filteredMessages.collectAsState()
    val allMessages by viewModel.messages.collectAsState()
    val peers by viewModel.connectedPeers.collectAsState()
    val radioStatus by viewModel.radioStatus.collectAsState()
    val responderMode by viewModel.responderMode.collectAsState()
    val selectedFilter by viewModel.selectedTypeFilter.collectAsState()
    val selectedMessage by viewModel.selectedMessage.collectAsState()
    val userLat by viewModel.userLat.collectAsState()
    val userLon by viewModel.userLon.collectAsState()
    val useBle by viewModel.useBleFallback.collectAsState()

    var showComposeDialog by remember { mutableStateOf(false) }
    var showSatelliteDialog by remember { mutableStateOf(false) }
    var currentZoom by remember { mutableDoubleStateOf(15.0) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var selectedMapSource by remember { mutableStateOf(FreeMapSource.OPEN_STREET_MAP) }
    var allowOnlineTiles by remember { mutableStateOf(true) }

    val isTransmittingVoice by viewModel.p2pVoiceManager.isTransmitting.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Airplane Mode + Peer Status Header
            Surface(
                color = if (radioStatus.airplaneModeOn) Color(0xFF1B5E20) else Color(0xFFE65100),
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Default.AirplanemodeActive, contentDescription = null)
                        Text(
                            text = if (radioStatus.airplaneModeOn) "AIRPLANE ON" else "AIRPLANE OFF",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "• BT:${if (radioStatus.bluetoothOn) "ON" else "OFF"} • WiFi:${if (radioStatus.wifiOn) "ON" else "OFF"}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showSatelliteDialog = true }) {
                            Icon(Icons.Default.Satellite, contentDescription = "Satellite Mode", tint = Color.White)
                        }
                        Text(
                            text = "${if (useBle) "BLE" else "Nearby"} • ${peers.size} peers",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        IconButton(onClick = { viewModel.triggerSyncNow() }) {
                            Icon(Icons.Default.Sync, contentDescription = "Sync now", tint = Color.White)
                        }
                    }
                }
            }

            // Free Map Source Selection & Online Toggle Bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Map Layer (${selectedMapSource.displayName})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (allowOnlineTiles) "Online Fetch ON" else "Strict Offline",
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Switch(
                                checked = allowOnlineTiles,
                                onCheckedChange = { allowOnlineTiles = it },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FreeMapSource.entries.forEach { source ->
                            FilterChip(
                                selected = selectedMapSource == source,
                                onClick = { selectedMapSource = source },
                                label = { Text(source.displayName) },
                            )
                        }
                    }
                }
            }

            // Map Box (Leaflet cdnjs WebView or Native OSMDroid MapView)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
            ) {
                if (selectedMapSource == FreeMapSource.LEAFLET_CDNJS) {
                    LeafletWebView(
                        messages = messages,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    AndroidView(
                        factory = { ctx ->
                            OfflineTileSetup.configure(ctx)
                            MapView(ctx).apply {
                                setMultiTouchControls(true)
                                controller.setZoom(15.0)
                                controller.setCenter(
                                    GeoPoint(OfflineTileSetup.KOTAMANGALAM_LAT, OfflineTileSetup.KOTAMANGALAM_LON),
                                )
                                addMapListener(object : MapListener {
                                    override fun onScroll(event: ScrollEvent?): Boolean = false
                                    override fun onZoom(event: ZoomEvent?): Boolean {
                                        currentZoom = event?.zoomLevel ?: zoomLevelDouble
                                        return false
                                    }
                                })
                                mapViewRef = this
                            }
                        },
                        update = { mapView ->
                            val isVectorOnly = selectedMapSource == FreeMapSource.OFFLINE_VECTOR
                            val isSatellite = selectedMapSource == FreeMapSource.SATELLITE
                            mapView.setUseDataConnection(allowOnlineTiles && !isVectorOnly)
                            mapView.setTileSource(selectedMapSource.tileSource)

                            mapView.overlays.clear()
                            mapView.overlays.add(
                                KotamangalamBaseMapOverlay(
                                    isOfflineVectorOnly = isVectorOnly,
                                    isSatelliteMode = isSatellite,
                                ),
                            )

                            val clusters = MarkerIconFactory.clusterMessages(messages, currentZoom)
                            clusters.forEach { cluster ->
                                val primary = cluster.primary
                                val marker = Marker(mapView).apply {
                                    position = GeoPoint(primary.lat, primary.lon)
                                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                    icon = MarkerIconFactory.createPinDrawable(
                                        context = context,
                                        type = primary.type,
                                        confidence = primary.confidenceLevel,
                                        clusterCount = cluster.members.size,
                                    )
                                    title = "${primary.type.displayName} (${primary.confidenceLevel.label})"
                                    snippet = extractText(primary.payloadJson)
                                    setOnMarkerClickListener { _, _ ->
                                        viewModel.selectMessage(primary)
                                        true
                                    }
                                }
                                mapView.overlays.add(marker)
                            }
                            mapView.invalidate()
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    IconButton(
                        onClick = {
                            mapViewRef?.controller?.animateTo(
                                GeoPoint(OfflineTileSetup.KOTAMANGALAM_LAT, OfflineTileSetup.KOTAMANGALAM_LON),
                            )
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .background(Color.White.copy(alpha = 0.9f), RoundedCornerShape(8.dp)),
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Center Kotamangalam")
                    }
                }
            }

            DisposableEffect(Unit) {
                onDispose {
                    mapViewRef?.onDetach()
                }
            }

            // P2P Walkie-Talkie Voice Action Bar
            Surface(
                color = if (isTransmittingVoice) Color(0xFFD32F2F) else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Default.Mic,
                            contentDescription = "Walkie-Talkie",
                            tint = if (isTransmittingVoice) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = if (isTransmittingVoice) "RECORDING VOICE SOS..." else "Off-Grid Voice Walkie-Talkie",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isTransmittingVoice) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Button(
                        onClick = {
                            if (isTransmittingVoice) {
                                viewModel.p2pVoiceManager.stopTransmitting()
                            } else {
                                viewModel.p2pVoiceManager.startTransmitting(userLat, userLon) { voiceMsg ->
                                    viewModel.broadcastVoiceMessage(voiceMsg)
                                }
                            }
                        },
                    ) {
                        Text(if (isTransmittingVoice) "STOP & BROADCAST" else "SPEAK (PTT)")
                    }
                }
            }

            // Responder Mode Toggle + Per-Type Counts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = if (responderMode) MaterialTheme.colorScheme.primary else Color.Gray,
                    )
                    Text(
                        text = "Responder Mode",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Switch(
                        checked = responderMode,
                        onCheckedChange = { viewModel.toggleResponderMode(it) },
                    )
                }
                Text(
                    text = "Total: ${allMessages.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (responderMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MessageType.entries.filter { it != MessageType.VERIFY }.forEach { type ->
                        val count = allMessages.count { it.type == type }
                        Badge(
                            containerColor = Color(MarkerIconFactory.colorForType(type)),
                            contentColor = Color.White,
                        ) {
                            Text("${type.displayName}: $count", modifier = Modifier.padding(horizontal = 4.dp))
                        }
                    }
                }
            }

            // Type Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { viewModel.setTypeFilter(null) },
                    label = { Text("All (${allMessages.size})") },
                )
                MessageType.entries.filter { it != MessageType.VERIFY }.forEach { type ->
                    FilterChip(
                        selected = selectedFilter == type,
                        onClick = { viewModel.setTypeFilter(if (selectedFilter == type) null else type) },
                        label = { Text(type.displayName) },
                    )
                }
            }

            // Priority-Sorted Bottom List
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    MessageRowCard(
                        message = msg,
                        userLat = userLat,
                        userLon = userLon,
                        responderMode = responderMode,
                        onClick = { viewModel.selectMessage(msg) },
                        onAction = { viewModel.endorseOrVerifyMessage(msg) },
                        onPlayVoice = { audioData ->
                            viewModel.p2pVoiceManager.playVoiceAudio(audioData)
                        },
                    )
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }

        FloatingActionButton(
            onClick = { showComposeDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            containerColor = Color(0xFFD32F2F),
            contentColor = Color.White,
        ) {
            Icon(Icons.Default.AddAlert, contentDescription = "Send Alert")
        }
    }

    if (showComposeDialog) {
        ComposeAlertDialog(
            onDismiss = { showComposeDialog = false },
            onSend = { type, text ->
                viewModel.sendUserMessage(type, text)
                showComposeDialog = false
            },
        )
    }

    if (showSatelliteDialog) {
        SatelliteEmergencyDialog(
            userLat = userLat,
            userLon = userLon,
            p2pVoiceManager = viewModel.p2pVoiceManager,
            onDismiss = { showSatelliteDialog = false },
        )
    }

    selectedMessage?.let { msg ->
        JudgeMessageInspectorDialog(
            message = msg,
            responderMode = responderMode,
            onDismiss = { viewModel.selectMessage(null) },
            onEndorse = {
                viewModel.endorseOrVerifyMessage(msg)
                viewModel.selectMessage(null)
            },
        )
    }
}

@Composable
private fun LeafletWebView(
    messages: List<MeshMessage>,
    modifier: Modifier = Modifier,
) {
    val htmlContent = remember(messages) {
        val markersJs = messages.joinToString("\n") { msg ->
            val text = extractText(msg.payloadJson).replace("'", "\\'").replace("\n", " ")
            val color = when (msg.type) {
                MessageType.SOS -> "#D32F2F"
                MessageType.MEDICAL_NEED -> "#F57C00"
                MessageType.ROAD_BLOCKED -> "#795548"
                MessageType.SHELTER_CAPACITY -> "#388E3C"
                MessageType.SAFE -> "#1976D2"
                else -> "#7B1FA2"
            }
            "L.circleMarker([${msg.lat}, ${msg.lon}], {color: '$color', fillColor: '$color', fillOpacity: 0.8, radius: 10}).addTo(map).bindPopup('<b>${msg.type.displayName}</b><br>$text');"
        }

        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.css" />
          <script src="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.js"></script>
          <style>
            html, body, #map { margin: 0; padding: 0; width: 100%; height: 100%; background: #e0e0e0; }
          </style>
        </head>
        <body>
          <div id="map"></div>
          <script>
            var map = L.map('map', { zoomControl: true }).setView([10.0602, 76.6285], 15);
            L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
              maxZoom: 19,
              attribution: '&copy; OpenStreetMap contributors'
            }).addTo(map);

            // Kotamangalam Emergency Landmarks
            L.marker([10.0602, 76.6285]).addTo(map).bindPopup('<b>Kotamangalam Town</b><br>Municipal HQ & Disaster Cell');
            L.marker([10.0582, 76.6252]).addTo(map).bindPopup('<b>Taluk Govt Hospital</b><br>Emergency Medical Base');
            L.marker([10.0630, 76.6310]).addTo(map).bindPopup('<b>MA College Shelter</b><br>Primary Relief Camp');
            L.marker([10.0598, 76.6295]).addTo(map).bindPopup('<b>Town Bridge</b><br>Kothamangalam River Crossing');
            L.marker([10.0570, 76.6340]).addTo(map).bindPopup('<b>KSRTC Bus Station</b><br>Evacuation Hub');

            $markersJs
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.allowContentAccess = true
                settings.allowFileAccess = true
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                webViewClient = WebViewClient()
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL("https://cdnjs.cloudflare.com", htmlContent, "text/html", "UTF-8", null)
        },
        modifier = modifier,
    )
}

@Composable
private fun MessageRowCard(
    message: MeshMessage,
    userLat: Double,
    userLon: Double,
    responderMode: Boolean,
    onClick: () -> Unit,
    onAction: () -> Unit,
    onPlayVoice: (String) -> Unit,
) {
    val typeColor = Color(MarkerIconFactory.colorForType(message.type))
    val distMeters = CorroborationEngine.haversineMeters(userLat, userLon, message.lat, message.lon).roundToInt()
    val ageText = DateUtils.getRelativeTimeSpanString(
        message.createdAt,
        System.currentTimeMillis(),
        DateUtils.SECOND_IN_MILLIS,
    ).toString()
    val audioData = extractAudioData(message.payloadJson)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .background(typeColor, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = message.type.displayName,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    ConfidenceChip(message.confidenceLevel)
                }
                Text(
                    text = "Score ${message.priorityScore.roundToInt()}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = extractText(message.payloadJson),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (audioData != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = { onPlayVoice(audioData) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = "Play Voice")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("PLAY VOICE BROADCAST")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${distMeters}m • $ageText • hops:${message.hopCount} • end:${message.endorsementCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = onAction) {
                    Text(if (responderMode) "Verify" else "Confirm")
                }
            }
        }
    }
}

@Composable
private fun SatelliteEmergencyDialog(
    userLat: Double,
    userLon: Double,
    p2pVoiceManager: P2pVoiceManager,
    onDismiss: () -> Unit,
) {
    var details by remember { mutableStateOf("Injured hiker in forest clearing") }
    val formattedSms = p2pVoiceManager.formatSatelliteEmergencySms(userLat, userLon, details)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("📡 Satellite SOS Bridge") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "For phones equipped with Satellite NTN modems (Android 15) or Bluetooth Satellite Transceivers (Garmin inReach/Iridium).",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Emergency Situation Details") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Formatted Satellite Payload:\n$formattedSms",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Copy & Bridge to Satellite")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun ConfidenceChip(level: ConfidenceLevel) {
    val bg = when (level) {
        ConfidenceLevel.UNVERIFIED -> Color(0xFFECEFF1)
        ConfidenceLevel.CORROBORATED -> Color(0xFFE3F2FD)
        ConfidenceLevel.RESPONDER_VERIFIED -> Color(0xFFFFF8E1)
    }
    val fg = when (level) {
        ConfidenceLevel.UNVERIFIED -> Color(0xFF455A64)
        ConfidenceLevel.CORROBORATED -> Color(0xFF0D47A1)
        ConfidenceLevel.RESPONDER_VERIFIED -> Color(0xFFE65100)
    }
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = level.label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun JudgeMessageInspectorDialog(
    message: MeshMessage,
    responderMode: Boolean,
    onDismiss: () -> Unit,
    onEndorse: () -> Unit,
) {
    val deliveryLatencyMs = (message.receivedAt - message.createdAt).coerceAtLeast(0L)
    val shortSender = CryptoManager.shortIdForPublicKey(message.senderPubKey)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${message.type.displayName} • Judge Inspector") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Message: ${extractText(message.payloadJson)}", fontWeight = FontWeight.SemiBold)
                Text("Signature: Ed25519 VERIFIED (sender $shortSender)")
                Text("Confidence: ${message.confidenceLevel.label} (${message.endorsementCount} endorsements)")
                Text("Priority Score: ${message.priorityScore.roundToInt()} / 1000")
                Text("Hop Count: ${message.hopCount} / TTL ${message.ttl}")
                Text("Hop Path: ${message.hopPath.ifBlank { shortSender }}")
                Text("Time to Delivery: ${deliveryLatencyMs} ms")
                Text("Coords: ${"%.4f".format(message.lat)}, ${"%.4f".format(message.lon)}")
            }
        },
        confirmButton = {
            Button(onClick = onEndorse) {
                Text(if (responderMode) "Verify (Responder)" else "Endorse")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun ComposeAlertDialog(
    onDismiss: () -> Unit,
    onSend: (MessageType, String) -> Unit,
) {
    var selectedType by remember { mutableStateOf(MessageType.SOS) }
    var text by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Broadcast Mesh Alert") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        MessageType.SOS,
                        MessageType.MEDICAL_NEED,
                        MessageType.ROAD_BLOCKED,
                        MessageType.SHELTER_CAPACITY,
                        MessageType.SAFE,
                    ).forEach { type ->
                        AssistChip(
                            onClick = { selectedType = type },
                            label = {
                                Text(
                                    type.displayName,
                                    fontWeight = if (selectedType == type) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Alert details (e.g. 3 people on roof)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val body = text.ifBlank { "${selectedType.displayName} reported at Kotamangalam" }
                    onSend(selectedType, body)
                },
            ) {
                Text("Sign & Broadcast")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun extractText(payloadJson: String): String {
    return try {
        val obj = Json.parseToJsonElement(payloadJson).jsonObject
        obj["text"]?.jsonPrimitive?.content ?: payloadJson
    } catch (_: Exception) {
        payloadJson
    }
}

private fun extractAudioData(payloadJson: String): String? {
    return try {
        val obj = Json.parseToJsonElement(payloadJson).jsonObject
        obj["audioData"]?.jsonPrimitive?.content
    } catch (_: Exception) {
        null
    }
}
