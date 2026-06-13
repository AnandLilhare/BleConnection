package com.example.viewmodel

import android.Manifest
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BleDevice
import com.example.data.model.BleMessage
import com.example.data.model.ConnectionState
import com.example.data.repository.BleRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Clean architectural UI State representing the BLE Scanner screen components.
 */
data class ScannerUiState(
    val discoveredDevices: List<BleDevice> = emptyList(),
    val isScanning: Boolean = false,
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val messages: List<BleMessage> = emptyList(),
    val bluetoothEnabled: Boolean = false,
    val showPermissionSettingsTip: Boolean = false,
    val activeConnectingAddress: String? = null
)

/**
 * Modern MVVM Jetpack Compose ViewModel handling scan triggers, permissions states,
 * device selection, connection requests, and clear-messaging controls.
 */
class BleViewModel(private val repository: BleRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    // Required permissions dynamically mapped by Android API level
    val requiredPermissions: List<String>
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            listOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }

    init {
        // Feed model updates directly to the reactive uiState
        viewModelScope.launch {
            repository.discoveredDevices.collect { list ->
                _uiState.value = _uiState.value.copy(discoveredDevices = list)
            }
        }

        viewModelScope.launch {
            repository.isScanning.collect { scanning ->
                _uiState.value = _uiState.value.copy(isScanning = scanning)
            }
        }

        viewModelScope.launch {
            repository.connectionState.collect { connState ->
                val newAddress = if (connState == ConnectionState.CONNECTING || connState == ConnectionState.CONNECTED) {
                    _uiState.value.activeConnectingAddress
                } else {
                    null
                }
                _uiState.value = _uiState.value.copy(
                    connectionState = connState,
                    activeConnectingAddress = newAddress
                )
            }
        }

        viewModelScope.launch {
            repository.messages.collect { logs ->
                _uiState.value = _uiState.value.copy(messages = logs)
            }
        }

        // Perform initial hardware state check
        checkBluetoothStatus()
    }

    /**
     * Refreshes dynamic information on whether the system Bluetooth adapter is enabled.
     */
    fun checkBluetoothStatus() {
        val isEnabled = repository.isBluetoothEnabled()
        _uiState.value = _uiState.value.copy(bluetoothEnabled = isEnabled)
    }

    /**
     * Toggles Scan states inside the BLE Repository, respecting permissions.
     */
    fun toggleScan() {
        checkBluetoothStatus()
        if (_uiState.value.isScanning) {
            repository.stopScan()
        } else {
            repository.startScan()
        }
    }

    /**
     * Stop active scanner
     */
    fun stopScanning() {
        repository.stopScan()
    }

    /**
     * Connects to a selected BLE target, stopping active scan first.
     */
    fun connectToDevice(device: BleDevice) {
        if (_uiState.value.connectionState == ConnectionState.CONNECTING) {
            return // Prevent matching concurrent connectivity steps
        }
        
        _uiState.value = _uiState.value.copy(activeConnectingAddress = device.address)
        repository.connectDevice(device.address)
    }

    /**
     * Clear and disconnect current active BLE sessions.
     */
    fun disconnect() {
        repository.disconnectDevice()
        _uiState.value = _uiState.value.copy(activeConnectingAddress = null)
    }

    /**
     * Clears all log entries inside the bottom message panels.
     */
    fun clearAllMessages() {
        repository.clearMessages()
    }

    /**
     * Updates permission visibility states inside the UI feedback flows.
     */
    fun updatePermissionState(isGranted: Boolean) {
        _uiState.value = _uiState.value.copy(showPermissionSettingsTip = !isGranted)
    }
}
