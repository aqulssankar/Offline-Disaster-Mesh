package com.disastermesh.app.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Sealed state representing the runtime permission lifecycle across Android 8–15.
 */
sealed class PermissionState {
    data object Checking : PermissionState()

    data class NeedsRequest(
        val missingPermissions: List<PermissionDescriptor>,
        val showRationale: Boolean,
    ) : PermissionState()

    data class PermanentlyDenied(
        val deniedPermissions: List<PermissionDescriptor>,
    ) : PermissionState()

    data object Granted : PermissionState()
}

data class PermissionDescriptor(
    val permission: String,
    val title: String,
    val reason: String,
    val requiredForMesh: Boolean = true,
)

object MeshPermissions {

    /**
     * Ordered permission list tailored to the device's Android API level:
     * - Android 8–11 (API 26–30): ACCESS_FINE_LOCATION (Nearby BLE/Wi-Fi scan + SOS GPS).
     *   Legacy BLUETOOTH / BLUETOOTH_ADMIN are install-time on API <= 30.
     * - Android 12 (API 31–32): BLUETOOTH_SCAN, BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT,
     *   plus ACCESS_FINE_LOCATION.
     * - Android 13+ (API 33+): adds NEARBY_WIFI_DEVICES and POST_NOTIFICATIONS,
     *   while retaining ACCESS_FINE_LOCATION for SOS/hazard GPS coordinates.
     */
    fun requiredDescriptors(sdkInt: Int = Build.VERSION.SDK_INT): List<PermissionDescriptor> {
        val list = mutableListOf<PermissionDescriptor>()

        if (sdkInt >= Build.VERSION_CODES.S) {
            list += PermissionDescriptor(
                permission = Manifest.permission.BLUETOOTH_SCAN,
                title = "Bluetooth Scan",
                reason = "Discovers nearby phones running the disaster mesh over Bluetooth LE without internet.",
            )
            list += PermissionDescriptor(
                permission = Manifest.permission.BLUETOOTH_ADVERTISE,
                title = "Bluetooth Advertise",
                reason = "Broadcasts this phone's mesh endpoint so nearby residents and responders can find you.",
            )
            list += PermissionDescriptor(
                permission = Manifest.permission.BLUETOOTH_CONNECT,
                title = "Bluetooth Connect",
                reason = "Opens peer-to-peer Nearby Connections links to exchange SOS and shelter updates.",
            )
        }

        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            list += PermissionDescriptor(
                permission = Manifest.permission.NEARBY_WIFI_DEVICES,
                title = "Nearby Wi-Fi Devices",
                reason = "Enables high-bandwidth Wi-Fi Direct / Wi-Fi Aware transfers for faster gossip sync in airplane mode.",
            )
            list += PermissionDescriptor(
                permission = Manifest.permission.POST_NOTIFICATIONS,
                title = "Foreground Service Alerts",
                reason = "Keeps the mesh foreground service visible so Android does not kill gossip sync in the background.",
                requiredForMesh = false,
            )
        }

        list += PermissionDescriptor(
            permission = Manifest.permission.ACCESS_FINE_LOCATION,
            title = "Precise Location (GPS)",
            reason = if (sdkInt < Build.VERSION_CODES.S) {
                "Required by Android 8–11 for Bluetooth/Wi-Fi peer discovery and to tag SOS pins with accurate coordinates."
            } else {
                "Tags SOS, roadblock, and shelter pins with accurate coordinates and evaluates proximity-based corroboration."
            },
        )

        return list
    }

    /**
     * Requests radio/discovery permissions first, then location/notifications if needed,
     * keeping the runtime prompt sequence predictable on Android 12 and 13+.
     */
    fun nextBatchToRequest(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): List<String> {
        val descriptors = requiredDescriptors(sdkInt)
        val missing = descriptors.filter {
            ContextCompat.checkSelfPermission(context, it.permission) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) return emptyList()

        val nearbyRadioGroup = missing.filter {
            it.permission != Manifest.permission.ACCESS_FINE_LOCATION &&
                it.permission != Manifest.permission.POST_NOTIFICATIONS
        }
        if (nearbyRadioGroup.isNotEmpty()) {
            return nearbyRadioGroup.map { it.permission }
        }
        return missing.map { it.permission }
    }

    fun evaluateState(
        activity: Activity?,
        context: Context,
        hasRequestedOnce: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): PermissionState {
        val descriptors = requiredDescriptors(sdkInt)
        val missing = descriptors.filter {
            ContextCompat.checkSelfPermission(context, it.permission) != PackageManager.PERMISSION_GRANTED
        }
        val missingCritical = missing.filter { it.requiredForMesh }
        if (missingCritical.isEmpty()) {
            return PermissionState.Granted
        }

        val showRationale = activity != null && missingCritical.any {
            ActivityCompat.shouldShowRequestPermissionRationale(activity, it.permission)
        }

        // Only classify as permanently denied after at least one user prompt cycle
        // when Android refuses to show rationale again.
        if (hasRequestedOnce && !showRationale && activity != null) {
            return PermissionState.PermanentlyDenied(missingCritical)
        }

        return PermissionState.NeedsRequest(
            missingPermissions = missing,
            showRationale = showRationale,
        )
    }
}
