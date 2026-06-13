package com.example.data.ble

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.data.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Modern BLE manager that handles scanning, connecting, and subscribing to the V.BTTN services.
 * Implements clean lifecycle logic, automatic background thread routing, safety verifications,
 * and service verification as mandated by the V.BTTN Quick Start Guide.
 */
class VButtonBleManager(private val context: Context) {

    companion object {
        private const val TAG = "VButtonBleManager"

        // VSN GATT Service UUID
        val VSN_SERVICE_UUID: UUID = UUID.fromString("fffffff0-00f7-4000-b000-000000000000")

        // Characteristics as per V.BTTN specifications (Page 5 & 6)
        val STEALTH_MODE_UUID: UUID = UUID.fromString("fffffff1-00f7-4000-b000-000000000000")
        val DETECTION_CONFIG_UUID: UUID = UUID.fromString("fffffff2-00f7-4000-b000-000000000000")
        val BUTTON_ACK_UUID: UUID = UUID.fromString("fffffff3-00f7-4000-b000-000000000000")
        val NOTIFICATION_UUID: UUID = UUID.fromString("fffffff4-00f7-4000-b000-000000000000")
        val VERIFICATION_UUID: UUID = UUID.fromString("fffffff5-00f7-4000-b000-000000000000")

        // Client Characteristic Configuration Descriptor (CCCD)
        val CCC_DESCRIPTOR_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        // V.BTTN Verification Key: 80:BE:F5:AC:FF (5 bytes)
        val VERIFICATION_KEY_BYTES = byteArrayOf(
            0x80.toByte(), 0xBE.toByte(), 0xF5.toByte(), 0xAC.toByte(), 0xFF.toByte()
        )
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.Default)

    // Keep track of the currently connected BluetoothGatt
    private var bluetoothGatt: BluetoothGatt? = null

    // State flows representing the business state of this connection
    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    private val _connectedDeviceAddress = MutableStateFlow<String?>(null)
    val connectedDeviceAddress: StateFlow<String?> = _connectedDeviceAddress

    private val _receivedMessage = MutableSharedFlow<Pair<String, String>>()
    val receivedMessage: SharedFlow<Pair<String, String>> = _receivedMessage

    /**
     * Connects to a selected Bluetooth LE Device.
     * Manages and cleans up any existing active GATT connections beforehand.
     */
    fun connect(device: BluetoothDevice) {
        if (_connectionState.value == ConnectionState.CONNECTING) {
            Log.w(TAG, "Connection already in progress. Ignoring request.")
            return
        }

        // Clean up legacy connections first
        disconnectAndClear()

        _connectionState.value = ConnectionState.CONNECTING
        _connectedDeviceAddress.value = device.address
        logSystemMessage("Connecting to device: ${device.name ?: "Unknown"} (${device.address})")

        // In Android, connectGatt is recommended to be executed on the main thread
        mainHandler.post {
            try {
                // Connect with autoConnect = false for fast initial discovery
                bluetoothGatt = device.connectGatt(context, false, gattCallback)
            } catch (e: SecurityException) {
                _connectionState.value = ConnectionState.FAILED
                logSystemMessage("Security Exception: Permission denied to connect to BLE device.")
                Log.e(TAG, "SecurityException while connecting", e)
            } catch (e: Exception) {
                _connectionState.value = ConnectionState.FAILED
                logSystemMessage("Error starting connection: ${e.localizedMessage}")
                Log.e(TAG, "Error connecting GATT", e)
            }
        }
    }

    /**
     * Clears all active connections and cleans up BLE resources securely.
     */
    fun disconnect() {
        if (bluetoothGatt == null) {
            _connectionState.value = ConnectionState.DISCONNECTED
            _connectedDeviceAddress.value = null
            return
        }

        logSystemMessage("Disconnecting from device...")
        disconnectAndClear()
    }

    private fun disconnectAndClear() {
        try {
            bluetoothGatt?.let { gatt ->
                gatt.disconnect()
                gatt.close()
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException during disconnect", e)
        } catch (e: Exception) {
            Log.e(TAG, "General Exception during disconnect", e)
        } finally {
            bluetoothGatt = null
            _connectionState.value = ConnectionState.DISCONNECTED
            _connectedDeviceAddress.value = null
        }
    }

    private fun logSystemMessage(msg: String) {
        val timeStamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        scope.launch {
            _receivedMessage.emit(Pair(timeStamp, msg))
        }
    }

    /**
     * GATT Callback implementation.
     */
    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            super.onConnectionStateChange(gatt, status, newState)
            Log.d(TAG, "onConnectionStateChange status: $status, newState: $newState")

            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.e(TAG, "GATT connection failure with status: $status")
                _connectionState.value = ConnectionState.FAILED
                logSystemMessage("Connection failed. GATT Status: $status. Retrying allowed.")
                disconnectAndClear()
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    _connectionState.value = ConnectionState.CONNECTING
                    logSystemMessage("GATT Connected. Initiating service discovery...")
                    mainHandler.post {
                        try {
                            gatt.discoverServices()
                        } catch (e: SecurityException) {
                            Log.e(TAG, "Security exception discovering services", e)
                            _connectionState.value = ConnectionState.FAILED
                            logSystemMessage("Permission denied during service discovery.")
                            disconnectAndClear()
                        }
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    _connectionState.value = ConnectionState.DISCONNECTED
                    logSystemMessage("Device disconnected.")
                    disconnectAndClear()
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            super.onServicesDiscovered(gatt, status)
            Log.d(TAG, "onServicesDiscovered status: $status")

            if (status != BluetoothGatt.GATT_SUCCESS) {
                _connectionState.value = ConnectionState.FAILED
                logSystemMessage("Service discovery failed. Connection aborted.")
                disconnectAndClear()
                return
            }

            logSystemMessage("Services discovered. Securing V.BTTN Verification...")

            // Locate the key VSN Simple Service
            val service = gatt.getService(VSN_SERVICE_UUID)
            if (service == null) {
                // If it is regular BLE, mark as connected
                _connectionState.value = ConnectionState.CONNECTED
                logSystemMessage("Custom service not found. Connected in generic mode.")
                return
            }

            // Perform mandatory V.BTTN Verification Key write (as mandated on Page 7, Section 7.e)
            val verificationChar = service.getCharacteristic(VERIFICATION_UUID)
            if (verificationChar != null) {
                logSystemMessage("Verification Characteristic found. Writing security key...")
                verificationChar.value = VERIFICATION_KEY_BYTES
                mainHandler.post {
                    try {
                        gatt.writeCharacteristic(verificationChar)
                    } catch (e: SecurityException) {
                        Log.e(TAG, "SecurityException writing verification", e)
                        _connectionState.value = ConnectionState.FAILED
                        logSystemMessage("Permission denied while writing verification key.")
                        disconnectAndClear()
                    }
                }
            } else {
                logSystemMessage("Verification UUID not found. Completing standard connection.")
                _connectionState.value = ConnectionState.CONNECTED
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            super.onCharacteristicWrite(gatt, characteristic, status)
            Log.d(TAG, "onCharacteristicWrite UUID: ${characteristic.uuid}, status: $status")

            if (characteristic.uuid == VERIFICATION_UUID) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    logSystemMessage("Verification key written in 30s. V.BTTN verified successfully!")
                    
                    // Proceed to set detection configuration (Page 6, Section 7.b)
                    // Enable both short (0x01) and long (0x02) button detection modes -> 0x01 | 0x02 = 0x03
                    val service = gatt.getService(VSN_SERVICE_UUID) ?: return
                    val configChar = service.getCharacteristic(DETECTION_CONFIG_UUID)
                    if (configChar != null) {
                        configChar.value = byteArrayOf(0x03.toByte()) // 0x03: Short + Long button detection
                        mainHandler.post {
                            try {
                                gatt.writeCharacteristic(configChar)
                            } catch (e: SecurityException) {
                                Log.e(TAG, "SecurityException writing config", e)
                            }
                        }
                    } else {
                        enableButtonNotification(gatt)
                    }
                } else {
                    _connectionState.value = ConnectionState.FAILED
                    logSystemMessage("Verification key write failed. V.BTTN rejected the connection.")
                    disconnectAndClear()
                }
            } else if (characteristic.uuid == DETECTION_CONFIG_UUID) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    logSystemMessage("Detection mode set. Configuring notifications...")
                } else {
                    logSystemMessage("Config characteristic write dynamic check mismatch.")
                }
                // Continue to enable notifications either way
                enableButtonNotification(gatt)
            } else if (characteristic.uuid == BUTTON_ACK_UUID) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    logSystemMessage("Button Press Acknowledged! (V.BTTN Buzzed & Flashed green)")
                }
            }
        }

        private fun enableButtonNotification(gatt: BluetoothGatt) {
            val service = gatt.getService(VSN_SERVICE_UUID) ?: return
            val notifyChar = service.getCharacteristic(NOTIFICATION_UUID) ?: return

            mainHandler.post {
                try {
                    // 1. Enable local notification registration
                    gatt.setCharacteristicNotification(notifyChar, true)

                    // 2. Enable remote descriptor notification (CCCD) as per BLE standards
                    val descriptor = notifyChar.getDescriptor(CCC_DESCRIPTOR_UUID)
                    if (descriptor != null) {
                        descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        gatt.writeDescriptor(descriptor)
                    }
                } catch (e: SecurityException) {
                    Log.e(TAG, "Security exception enabling notification", e)
                    logSystemMessage("Missing permissions to set notifications.")
                }
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            super.onDescriptorWrite(gatt, descriptor, status)
            if (descriptor.characteristic.uuid == NOTIFICATION_UUID) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    _connectionState.value = ConnectionState.CONNECTED
                    logSystemMessage("Button notifications enabled! App is ready for button press-events.")
                } else {
                    _connectionState.value = ConnectionState.CONNECTED
                    logSystemMessage("Failed to write Notification Descriptor, connected with warnings.")
                }
            }
        }

        // Keep local buffer of notifications for de-duplication
        private var lastEventValue: Byte = -1
        private var lastEventTime: Long = 0

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            super.onCharacteristicChanged(gatt, characteristic)
            Log.d(TAG, "onCharacteristicChanged UUID: ${characteristic.uuid}")

            if (characteristic.uuid == NOTIFICATION_UUID) {
                val value = characteristic.value
                if (value != null && value.isNotEmpty()) {
                    val eventVal = value[0]
                    val now = System.currentTimeMillis()
                    
                    // Simple debounce: identical events within 200ms are ignored to clean spurious double-notifies
                    if (eventVal == lastEventValue && (now - lastEventTime) < 200) {
                        return
                    }
                    lastEventValue = eventVal
                    lastEventTime = now

                    parseAndNotifyButtonEvent(gatt, eventVal)
                }
            }
        }
    }

    /**
     * Parse notification values received from V.BTTN (Page 7, Section 7.d)
     */
    private fun parseAndNotifyButtonEvent(gatt: BluetoothGatt, value: Byte) {
        val message = when (value.toInt()) {
            0x00 -> "Button release detected"
            0x01 -> {
                // Trigger quick automatic ACK to turn off buzzing/flashing (required per Section 7.c)
                acknowledgeButtonPress(gatt)
                "Button press detected"
            }
            0x03 -> {
                // Acknowledge long press
                acknowledgeButtonPress(gatt)
                "Button press-release between 2-10 seconds (Long Press)"
            }
            0x04 -> "Fall event detected!"
            0x05 -> "High-G event detected!"
            else -> "Unknown V.BTTN Event: 0x${String.format("%02X", value)}"
        }

        val timeStamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        scope.launch {
            _receivedMessage.emit(Pair(timeStamp, message))
        }
    }

    /**
     * Acknowledge long or short button press as per V.BTTN specification (Page 7, Section 7.c)
     * Write value 01 to BUTTON_ACK_UUID to buzz and flash green LEDs on V.BTTN layout.
     */
    private fun acknowledgeButtonPress(gatt: BluetoothGatt) {
        val service = gatt.getService(VSN_SERVICE_UUID) ?: return
        val ackChar = service.getCharacteristic(BUTTON_ACK_UUID) ?: return
        
        ackChar.value = byteArrayOf(0x01.toByte()) // 01 - Long/Short button press ACK
        mainHandler.post {
            try {
                gatt.writeCharacteristic(ackChar)
            } catch (e: SecurityException) {
                Log.e(TAG, "SecurityException acknowledging press", e)
            }
        }
    }
}
