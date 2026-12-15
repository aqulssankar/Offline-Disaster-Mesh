package com.disastermesh.app.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import androidx.core.content.ContextCompat
import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.security.CryptoManager
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Off-Grid P2P Walkie-Talkie & Satellite Emergency Manager.
 * Transmits Push-To-Talk (PTT) voice intercom audio streams over Bluetooth LE and Wi-Fi Direct
 * without cell towers or internet. Also formats satellite emergency SOS packets for satellite devices.
 */
class P2pVoiceManager(
    private val context: Context,
    private val cryptoManager: CryptoManager,
    private val scope: CoroutineScope,
) {
    private val sampleRate = 16000
    private val channelConfigIn = AudioFormat.CHANNEL_IN_MONO
    private val channelConfigOut = AudioFormat.CHANNEL_OUT_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    private var audioRecord: AudioRecord? = null
    private var isRecording = false
    private var recordingJob: Job? = null

    private val _isTransmitting = MutableStateFlow(false)
    val isTransmitting: StateFlow<Boolean> = _isTransmitting.asStateFlow()

    private val _lastVoiceMessage = MutableStateFlow<String?>(null)
    val lastVoiceMessage: StateFlow<String?> = _lastVoiceMessage.asStateFlow()

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Start recording Push-To-Talk voice audio.
     */
    @SuppressLint("MissingPermission")
    fun startTransmitting(
        lat: Double,
        lon: Double,
        onVoiceChunkReady: (MeshMessage) -> Unit,
    ) {
        if (!hasMicPermission()) return
        val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfigIn, audioFormat)
        if (minBufferSize <= 0) return

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfigIn,
                audioFormat,
                minBufferSize * 2,
            )

            audioRecord?.startRecording()
            isRecording = true
            _isTransmitting.value = true

            recordingJob = scope.launch(Dispatchers.IO) {
                val buffer = ByteArray(minBufferSize)
                val audioBytes = mutableListOf<Byte>()
                val startTime = System.currentTimeMillis()

                // Record up to 5 seconds of voice audio snippet
                while (isRecording && (System.currentTimeMillis() - startTime) < 5000L) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (read > 0) {
                        for (i in 0 until read) {
                            audioBytes.add(buffer[i])
                        }
                    }
                }

                stopTransmittingInternal()

                if (audioBytes.isNotEmpty()) {
                    val base64Audio = Base64.encodeToString(audioBytes.toByteArray(), Base64.NO_WRAP)
                    val payloadObj = buildJsonObject {
                        put("text", "🎤 Voice Walkie-Talkie Message (${audioBytes.size / 1000} KB)")
                        put("audioData", base64Audio)
                        put("sampleRate", sampleRate)
                    }

                    val identity = cryptoManager.getOrCreateIdentity()
                    val now = System.currentTimeMillis()
                    val msgId = UUID.randomUUID().toString()
                    val payloadStr = payloadObj.toString()
                    val sig = cryptoManager.sign(
                        payload = "$msgId:$payloadStr:$now".toByteArray(Charsets.UTF_8),
                        keyPair = identity,
                    )

                    val message = MeshMessage(
                        id = msgId,
                        type = MessageType.SOS,
                        payloadJson = payloadStr,
                        lat = lat,
                        lon = lon,
                        createdAt = now,
                        ttl = MessageType.SOS.defaultTtl,
                        senderPubKey = identity.publicKeyBase64,
                        signature = sig,
                        priorityScore = 950.0,
                        hopPath = identity.shortId,
                    )

                    onVoiceChunkReady(message)
                }
            }
        } catch (_: Exception) {
            _isTransmitting.value = false
        }
    }

    /**
     * Stop transmitting voice audio.
     */
    fun stopTransmitting() {
        isRecording = false
    }

    private fun stopTransmittingInternal() {
        isRecording = false
        _isTransmitting.value = false
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
    }

    /**
     * Play back received P2P voice audio chunk over speaker.
     */
    fun playVoiceAudio(base64Audio: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val pcmData = Base64.decode(base64Audio, Base64.NO_WRAP)
                val minBufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfigOut, audioFormat)

                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(audioFormat)
                            .setSampleRate(sampleRate)
                            .setChannelMask(channelConfigOut)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBufferSize * 2)
                    .build()

                audioTrack.play()
                audioTrack.write(pcmData, 0, pcmData.size)
                audioTrack.stop()
                audioTrack.release()

                _lastVoiceMessage.value = "Played voice broadcast (${pcmData.size / 1000} KB)"
            } catch (_: Exception) {}
        }
    }

    /**
     * Formats emergency satellite text for Android 15 NTN satellite hardware or Garmin inReach dongles.
     */
    fun formatSatelliteEmergencySms(lat: Double, lon: Double, text: String): String {
        return "SOS DISTRESS: $text | COORDS: ${"%.5f".format(lat)},${"%.5f".format(lon)} | VIA DISASTERMESH SATELLITE"
    }
}
