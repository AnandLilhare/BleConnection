package com.example.data.repository

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.data.ble.VButtonBleManager
import com.example.data.model.BleDevice
import com.example.data.model.BleMessage
import com.example.data.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Production-ready BleRepository delivering clean, architecture-safe data flows.
 * Exposes scan, connection states, and received messages back to the UI state machine.
 */
class BleRepository(
    private val context: Context,
    private val bleManager: VButtonBleManager
) {
    companion object {
        private const val TAG = "BleRepository"
        private const val SCAN_TIMEOUT_MS = 10000L // Configurable 10s scan timeout
    }

    private val bluetoothManager: BluetoothManager? = 
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning

    private val _discoveredDevices = MutableStateFlow<List<BleDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<BleDevice>> = _discoveredDevices

    private val _messages = MutableStateFlow<List<BleMessage>>(emptyList())
    val messages: StateFlow<List<BleMessage>> = _messages

    private val handler = Handler(Looper.getMainLooper())
    private val repositoryScope = CoroutineScope(Dispatchers.Default)

    // Map to quickly find BluetoothDevice objects for connecting
    private val bluetoothDeviceMap = mutableMapOf<String, BluetoothDevice>()

    init {
        // Collect incoming manager notifications and update local message streams
        bleManager.receivedMessage
            .onEach { (timestamp, content) ->
                val newMsg = BleMessage(
                    timestamp = timestamp,
                    content = content,
                    isSystemMessage = content.contains("GATT") || content.contains("Connecting") || content.contains("verified")
                )
                _messages.value = _messages.value + newMsg
            }
            .launchIn(repositoryScope)

        // Observe and update device connection statuses in real-time
        bleManager.connectionState
            .onEach { state ->
                val activeAddress = bleManager.connectedDeviceAddress.value
                if (activeAddress != null) {
                    _discoveredDevices.value = _discoveredDevices.value.map { dev ->
                        if (dev.address == activeAddress) {
                            dev.copy(connectionState = state)
                        } else {
                            // Only allow one connected device at a time, clear others
                            dev.copy(connectionState = ConnectionState.DISCONNECTED)
                        }
                    }
                } else if (state == ConnectionState.DISCONNECTED) {
                    // Reset all
                    _discoveredDevices.value = _discoveredDevices.value.map {
                        it.copy(connectionState = ConnectionState.DISCONNECTED)
                    }
                }
            }
            .launchIn(repositoryScope)
    }

    /**
     * Observable flow of the active connection state
     */
    val connectionState: StateFlow<ConnectionState> = bleManager.connectionState

    /**
     * Check if Bluetooth hardware is active and ready on the device
     */
    fun isBluetoothEnabled(): Boolean {
        return bluetoothAdapter?.isEnabled ?: false
    }

    /**
     * Scan for BLE devices with a configurable timeout of 10 seconds.
     * Integrates permission safety verifications natively.
     */
    @SuppressLint("MissingPermission")
    fun startScan() {
        if (_isScanning.value) return

        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            logError("Bluetooth is disabled. Please enable Bluetooth before scanning.")
            return
        }

        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            logError("BLE scan utility is unavailable on this device.")
            return
        }

        _discoveredDevices.value = emptyList()
        bluetoothDeviceMap.clear()
        _isScanning.value = true
        logMessage("Starting BLE Scan...")

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        try {
            scanner.startScan(null, settings, scanCallback)
            // Schedule automated stop after 10-second timeout
            handler.postDelayed(stopScanRunnable, SCAN_TIMEOUT_MS)
        } catch (e: SecurityException) {
            _isScanning.value = false
            logError("Scan failed: Bluetooth location/scan permission is missing.")
            Log.e(TAG, "Missing standard scan permissions", e)
        } catch (e: Exception) {
            _isScanning.value = false
            logError("Scan exception: ${e.localizedMessage}")
            Log.e(TAG, "Exception starting scanner", e)
        }
    }

    /**
     * Stop the active BLE Device scan.
     */
    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!_isScanning.value) return

        handler.removeCallbacks(stopScanRunnable)
        _isScanning.value = false
        logMessage("Scan stopped.")

        val scanner = bluetoothAdapter?.bluetoothLeScanner
        if (scanner != null) {
            try {
                scanner.stopScan(scanCallback)
            } catch (e: SecurityException) {
                Log.e(TAG, "SecurityException while stopping scan", e)
            } catch (e: Exception) {
                Log.e(TAG, "Exception stopping scanner", e)
            }
        }
    }

    private val stopScanRunnable = Runnable {
        stopScan()
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            super.onScanResult(callbackType, result)
            if (result == null) return

            val device = result.device
            val address = device.address ?: return
            
            @SuppressLint("MissingPermission")
            val name = try {
                device.name ?: "Unknown Device"
            } catch (e: SecurityException) {
                "Unknown Device (No Permission)"
            }

            val rssi = result.rssi
            val isVButtonDevice = name.lowercase().contains("v.bttn") || 
                    name.lowercase().contains("button") ||
                    result.scanRecord?.serviceUuids?.any { it.uuid == VButtonBleManager.VSN_SERVICE_UUID } == true

            val currentList = _discoveredDevices.value
            val existing = currentList.find { it.address == address }

            if (existing == null) {
                bluetoothDeviceMap[address] = device
                val newDevice = BleDevice(
                    name = name,
                    address = address,
                    rssi = rssi,
                    connectionState = ConnectionState.DISCONNECTED,
                    isVButton = isVButtonDevice
                )
                // Put V.BTTN smart buttons at the top of the discovered list!
                val newList = if (isVButtonDevice) {
                    listOf(newDevice) + currentList
                } else {
                    currentList + newDevice
                }
                _discoveredDevices.value = newList
            } else {
                // Update existing RSSI
                _discoveredDevices.value = currentList.map {
                    if (it.address == address) {
                        it.copy(rssi = rssi)
                    } else {
                        it
                    }
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            super.onScanFailed(errorCode)
            _isScanning.value = false
            logError("BLE Scan failed with error code: $errorCode")
        }
    }

    /**
     * Connect to a specific BLE device by MAC Address
     */
    fun connectDevice(address: String) {
        val targetDevice = bluetoothDeviceMap[address]
        if (targetDevice == null) {
            logError("Device $address is no longer in range or not discovered yet.")
            return
        }

        stopScan() // Stop scanning prior to initiating a connection to conserve radio resources
        bleManager.connect(targetDevice)
    }

    /**
     * Terminate the active BLE session
     */
    fun disconnectDevice() {
        bleManager.disconnect()
    }

    /**
     * Clears all log messages displayed in the bottom console panel.
     */
    fun clearMessages() {
        _messages.value = emptyList()
    }

    private fun logMessage(content: String) {
        val timeStamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        _messages.value = _messages.value + BleMessage(timeStamp, content, isSystemMessage = true)
    }

    private fun logError(content: String) {
        val timeStamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        _messages.value = _messages.value + BleMessage(timeStamp, "[Error] $content", isSystemMessage = true)
    }
}
