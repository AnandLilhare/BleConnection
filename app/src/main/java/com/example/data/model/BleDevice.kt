package com.example.data.model

/**
 * Connection status of a discovered BLE device.
 */
enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    FAILED
}

/**
 * Model representing a discovered BLE device.
 * @property name The name of the BLE device.
 * @property address The MAC address of the BLE device.
 * @property rssi The received signal strength indicator (dBm).
 * @property connectionState The current connection state.
 * @property isVButton Whether this is detected as a V.BTTN smart button based on service UUIDs or name.
 */
data class BleDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val isVButton: Boolean = false
) {
    /**
     * Gets a approximate signal strength level from 1 to 4 based on RSSI.
     */
    val signalLevel: Int
        get() = when {
            rssi >= -60 -> 4
            rssi >= -75 -> 3
            rssi >= -90 -> 2
            else -> 1
        }
}

/**
 * Model representing a log message received from a connected BLE device.
 */
data class BleMessage(
    val timestamp: String,
    val content: String,
    val isSystemMessage: Boolean = false
)
