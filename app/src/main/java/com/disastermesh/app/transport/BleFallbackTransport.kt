package com.disastermesh.app.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * BLE-only fallback transport (BLE Advertising + GATT server/client) used when
 * Wi-Fi Direct / Google Nearby Connections misbehaves on a device or vendor ROM.
 *
 * Note: BLE GATT MTU is limited (~512 bytes); callers should keep fallback frames small
 * or rely on GossipSyncEngine's byte-bounded sync rounds.
 */
@SuppressLint("MissingPermission")
class BleFallbackTransport(
    private val context: Context,
    override val localNodeName: String,
    private val onDiagnosticLog: (String) -> Unit = {},
) : MeshTransport {

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _transportState = MutableStateFlow(TransportState.STOPPED)
    override val transportState: StateFlow<TransportState> = _transportState.asStateFlow()

    private val _connectedPeers = MutableStateFlow<List<PeerInfo>>(emptyList())
    override val connectedPeers: StateFlow<List<PeerInfo>> = _connectedPeers.asStateFlow()

    private val _events = MutableSharedFlow<PeerEvent>(extraBufferCapacity = 64)
    override val events: Flow<PeerEvent> = _events.asSharedFlow()

    private val gattClients = ConcurrentHashMap<String, BluetoothGatt>()
    private val writeChars = ConcurrentHashMap<String, BluetoothGattCharacteristic>()
    private val peersMap = ConcurrentHashMap<String, PeerInfo>()
    private var gattServer: BluetoothGattServer? = null

    @Volatile
    private var isRunning = false

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            onDiagnosticLog("BLE fallback: advertising started")
        }

        override fun onStartFailure(errorCode: Int) {
            onDiagnosticLog("BLE fallback: advertise failed ($errorCode)")
            _events.tryEmit(PeerEvent.Error(errorCode, "BLE advertise failed: $errorCode"))
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            if (peersMap.containsKey(address) || gattClients.containsKey(address)) return
            if (peersMap.size >= MAX_BLE_LINKS) return

            val name = result.scanRecord?.deviceName ?: address
            _events.tryEmit(PeerEvent.EndpointDiscovered(address, name))
            connectGattClient(device, name)
        }
    }

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            val addr = device.address ?: return
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                peersMap[addr] = PeerInfo(addr, device.name ?: addr, isConnected = true)
                publishPeers()
                _events.tryEmit(PeerEvent.Connected(addr, device.name ?: addr))
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                peersMap.remove(addr)
                publishPeers()
                _events.tryEmit(PeerEvent.Disconnected(addr, "BLE GATT disconnected"))
            }
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?,
        ) {
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            }
            if (value != null && characteristic.uuid == CHAR_MESH_RX_UUID) {
                val decoded = LengthPrefixedFraming.decode(value) ?: value
                _events.tryEmit(PeerEvent.PayloadReceived(device.address, decoded))
            }
        }
    }

    override fun start() {
        if (isRunning) return
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _transportState.value = TransportState.ERROR
            _events.tryEmit(PeerEvent.Error(-10, "Bluetooth adapter disabled for BLE fallback"))
            return
        }
        isRunning = true
        _transportState.value = TransportState.STARTING
        startGattServer()
        startBleAdvertising(btAdapter)
        startBleScan(btAdapter)
        _transportState.value = TransportState.ACTIVE
    }

    override fun stop() {
        isRunning = false
        try {
            adapter?.bluetoothLeAdvertiser?.stopAdvertising(advertiseCallback)
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
            gattClients.values.forEach { it.close() }
            gattClients.clear()
            writeChars.clear()
            gattServer?.close()
            gattServer = null
        } catch (_: SecurityException) {
        }
        peersMap.clear()
        publishPeers()
        _transportState.value = TransportState.STOPPED
    }

    private fun startGattServer() {
        gattServer = bluetoothManager?.openGattServer(context, gattServerCallback)?.apply {
            val service = BluetoothGattService(SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
            val rxChar = BluetoothGattCharacteristic(
                CHAR_MESH_RX_UUID,
                BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_WRITE,
            )
            service.addCharacteristic(rxChar)
            addService(service)
        }
    }

    private fun startBleAdvertising(btAdapter: BluetoothAdapter) {
        val advertiser = btAdapter.bluetoothLeAdvertiser ?: return
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setConnectable(true)
            .build()
        val data = AdvertiseData.Builder()
            .addServiceUuid(ParcelUuid(SERVICE_UUID))
            .setIncludeDeviceName(false)
            .build()
        advertiser.startAdvertising(settings, data, advertiseCallback)
    }

    private fun startBleScan(btAdapter: BluetoothAdapter) {
        val scanner = btAdapter.bluetoothLeScanner ?: return
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE_UUID)).build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
            .build()
        scanner.startScan(listOf(filter), settings, scanCallback)
    }

    private fun connectGattClient(device: BluetoothDevice, name: String) {
        val addr = device.address ?: return
        val gatt = device.connectGatt(
            context,
            false,
            object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        gatt.requestMtu(512)
                        gatt.discoverServices()
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        gattClients.remove(addr)
                        writeChars.remove(addr)
                        peersMap.remove(addr)
                        publishPeers()
                        _events.tryEmit(PeerEvent.Disconnected(addr, "BLE client disconnected"))
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    val char = gatt.getService(SERVICE_UUID)?.getCharacteristic(CHAR_MESH_RX_UUID)
                    if (char != null) {
                        writeChars[addr] = char
                        peersMap[addr] = PeerInfo(addr, name, isConnected = true)
                        publishPeers()
                        _events.tryEmit(PeerEvent.Connected(addr, name))
                    }
                }
            },
        )
        if (gatt != null) {
            gattClients[addr] = gatt
        }
    }

    override suspend fun sendPayload(peerId: String, payload: ByteArray): Boolean {
        val gatt = gattClients[peerId] ?: return false
        val char = writeChars[peerId] ?: return false
        val framed = LengthPrefixedFraming.encode(payload)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(
                char,
                framed,
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
            ) == BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            char.value = framed
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(char)
        }
    }

    override fun disconnectPeer(peerId: String) {
        gattClients.remove(peerId)?.close()
        writeChars.remove(peerId)
        peersMap.remove(peerId)
        publishPeers()
    }

    private fun publishPeers() {
        _connectedPeers.value = peersMap.values.sortedBy { it.displayName }
    }

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("0000D501-0000-1000-8000-00805F9B34FB")
        val CHAR_MESH_RX_UUID: UUID = UUID.fromString("0000D502-0000-1000-8000-00805F9B34FB")
        private const val MAX_BLE_LINKS = 3
    }
}
