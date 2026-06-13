package com.example.ui.screens

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.BleDevice
import com.example.data.model.BleMessage
import com.example.data.model.ConnectionState
import com.example.viewmodel.BleViewModel
import com.example.viewmodel.ScannerUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BleScannerScreen(
    viewModel: BleViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    // Permissions check
    var permissionsGranted by remember {
        mutableStateOf(
            viewModel.requiredPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    // Permission launcher Contract
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.all { it }
        permissionsGranted = granted
        viewModel.updatePermissionState(granted)
    }

    // Automatically trigger permission check & check on launch
    LaunchedEffect(key1 = Unit) {
        if (!permissionsGranted) {
            permissionLauncher.launch(viewModel.requiredPermissions.toTypedArray())
        }
        viewModel.checkBluetoothStatus()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Bluetooth,
                            contentDescription = "Bluetooth Logo",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "BLE Scanner",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 20.sp
                            )
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.testTag("top_navigation_bar")
            )
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // BLE Permissions / Bluetooth State Notice Headers
            AnimatedAvailabilityHeaders(
                uiState = uiState,
                permissionsGranted = permissionsGranted,
                onRequestPermissions = {
                    permissionLauncher.launch(viewModel.requiredPermissions.toTypedArray())
                }
            )

            // Dynamic Action Button (Scan / Stop Scan) Block
            ScanActionButtonBlock(
                uiState = uiState,
                permissionsGranted = permissionsGranted,
                onToggleScan = { viewModel.toggleScan() }
            )

            // Discovered Devices Heading
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DISCOVERED DEVICES (${uiState.discoveredDevices.size})",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                )

                if (uiState.isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Scrollable discovered device items
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (uiState.discoveredDevices.isEmpty()) {
                    EmptyDevicesPlaceholder(isScanning = uiState.isScanning)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(
                            items = uiState.discoveredDevices,
                            key = { it.address }
                        ) { device ->
                            DeviceItemCard(
                                device = device,
                                activeConnectingAddress = uiState.activeConnectingAddress,
                                onSelectDevice = {
                                    if (device.connectionState == ConnectionState.CONNECTED) {
                                        viewModel.disconnect()
                                    } else {
                                        viewModel.connectToDevice(device)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Received Messages Box (Console Interface)
            ReceivedMessagesPanel(
                messages = uiState.messages,
                onClearAll = { viewModel.clearAllMessages() }
            )
        }
    }
}

@Composable
fun AnimatedAvailabilityHeaders(
    uiState: ScannerUiState,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit
) {
    Column {
        AnimatedVisibility(
            visible = !permissionsGranted,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "info error",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Permissions Missing",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Grant Bluetooth approvals to discover nearby sensors & V.BTTN wearables.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 16.sp
                        )
                    }
                    Button(
                        onClick = onRequestPermissions,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(max = 32.dp).testTag("allow_permission_btn")
                    ) {
                        Text("Allow", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = permissionsGranted && !uiState.bluetoothEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFFFEAEE))
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.BluetoothDisabled,
                        contentDescription = "Bluetooth state disabled",
                        tint = Color(0xFFC62828),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Bluetooth Disabled",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFC62828),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Please enable Bluetooth in your quick settings to perform BLE Discovery.",
                            color = Color(0xFFC62828).copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ScanActionButtonBlock(
    uiState: ScannerUiState,
    permissionsGranted: Boolean,
    onToggleScan: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        val btnColor by animateColorAsState(
            targetValue = if (uiState.isScanning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            label = "scan_btn_color"
        )

        Button(
            onClick = onToggleScan,
            enabled = permissionsGranted,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("scan_devices_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = btnColor
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (uiState.isScanning) Icons.Default.Stop else Icons.Default.Refresh,
                    contentDescription = "scan action icon",
                    tint = Color.White
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.isScanning) "Stop Discovery" else "Scan Devices",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun DeviceItemCard(
    device: BleDevice,
    activeConnectingAddress: String?,
    onSelectDevice: () -> Unit
) {
    val isItemConnecting = device.address == activeConnectingAddress && device.connectionState == ConnectionState.CONNECTING
    val isAnyConnecting = activeConnectingAddress != null && device.connectionState != ConnectionState.CONNECTED
    // Disable other clicks during connection attempts
    val isInteractive = !isAnyConnecting || device.address == activeConnectingAddress

    // Styled gradients representing special devices vs standard discover cards
    val cardBorderBrush = if (device.connectionState == ConnectionState.CONNECTED) {
        Brush.horizontalGradient(listOf(Color(0xFF2E7D32), Color(0xFF4CAF50)))
    } else if (device.connectionState == ConnectionState.FAILED) {
        Brush.horizontalGradient(listOf(Color(0xFFC62828), Color(0xFFEF5350)))
    } else if (device.isVButton) {
        Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))
    } else {
        null
    }

    val cardElevation = if (device.connectionState == ConnectionState.CONNECTED) 4.dp else 1.dp

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("device_item_card_${device.address}"),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation),
        shape = RoundedCornerShape(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = isInteractive) { onSelectDevice() }
        ) {
            // Apply high-contrast border brush indicators
            if (cardBorderBrush != null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            brush = cardBorderBrush,
                            alpha = 0.08f
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(6.dp)
                            .background(brush = cardBorderBrush)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (cardBorderBrush != null) 18.dp else 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Ambient state dot
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when (device.connectionState) {
                                        ConnectionState.CONNECTED -> Color(0xFF2E7D32)
                                        ConnectionState.CONNECTING -> Color(0xFFFFA000)
                                        ConnectionState.FAILED -> Color(0xFFC62828)
                                        else -> if (device.isVButton) MaterialTheme.colorScheme.primary else Color(0xFF757575)
                                    }
                                )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = device.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color(0xFF1C1B1F),
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1
                        )
                        
                        // Green Checkmark icon upon connection success
                        if (device.connectionState == ConnectionState.CONNECTED) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "verified",
                                tint = Color(0xFF2E7D32),
                                modifier = Modifier.size(16.dp)
                            )
                        } else if (device.connectionState == ConnectionState.FAILED) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.Error,
                                contentDescription = "error status",
                                tint = Color(0xFFC62828),
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Special label if designated V.BTTN wearable
                        if (device.isVButton && device.connectionState == ConnectionState.DISCONNECTED) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    "V.BTTN",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "MAC: ${device.address}",
                        color = Color(0xFF757575),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // Connection Badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                when (device.connectionState) {
                                    ConnectionState.CONNECTED -> Color(0xFFE8F5E9)
                                    ConnectionState.CONNECTING -> Color(0xFFFFF3E0)
                                    ConnectionState.FAILED -> Color(0xFFFFEBEE)
                                    else -> Color(0xFFF5F5F5)
                                }
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = when (device.connectionState) {
                                ConnectionState.CONNECTED -> "CONNECTED"
                                ConnectionState.CONNECTING -> "CONNECTING..."
                                ConnectionState.FAILED -> "CONNECTION FAILED"
                                else -> "NOT CONNECTED"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = when (device.connectionState) {
                                ConnectionState.CONNECTED -> Color(0xFF2E7D32)
                                ConnectionState.CONNECTING -> Color(0xFFE65100)
                                ConnectionState.FAILED -> Color(0xFFC62828)
                                else -> Color(0xFF757575)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                // RSSI & Signal Strength Graph Section
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (isItemConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        SignalStrengthRssiBlock(rssi = device.rssi, level = device.signalLevel)
                    }
                }
            }
        }
    }
}

@Composable
fun SignalStrengthRssiBlock(rssi: Int, level: Int) {
    Column(horizontalAlignment = Alignment.End) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.height(16.dp)
        ) {
            val primaryColor = MaterialTheme.colorScheme.primary
            val inactiveColor = Color(0xFFE0E0E0)
            
            for (i in 1..4) {
                val barHeight = (i * 4).dp
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(barHeight)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (i <= level) primaryColor else inactiveColor)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "$rssi dBm",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF424242)
        )
    }
}

@Composable
fun EmptyDevicesPlaceholder(isScanning: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Sensors,
            contentDescription = "sensor search background icon",
            modifier = Modifier.size(48.dp),
            tint = Color(0xFF9E9E9E)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (isScanning) "Searching for nearby devices..." else "No Discovered Devices",
            fontWeight = FontWeight.Bold,
            color = Color(0xFF616161),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isScanning) "Bring your BLE smart cards, keys, or V.BTTN close to scan." 
                    else "Press 'Scan Devices' above to start finding devices in range.",
            color = Color(0xFF9E9E9E),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun ReceivedMessagesPanel(
    messages: List<BleMessage>,
    onClearAll: () -> Unit
) {
    val scrollState = rememberLazyListState()

    // Scroll to latest message index when length grows
    LaunchedEffect(key1 = messages.size) {
        if (messages.isNotEmpty()) {
            scrollState.animateScrollToItem(messages.size - 1)
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp)
            .padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF1E1E1E) // High-utility technical console color
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Sensors,
                        contentDescription = "Received data icon indicator",
                        tint = Color(0xFF91F78E),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "RECEIVED MESSAGES",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp
                    )
                }

                IconButton(
                    onClick = onClearAll,
                    modifier = Modifier.size(28.dp).testTag("clear_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Clear logs and values",
                        tint = Color(0xFFEF5350),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Divider(color = Color(0xFF333333), thickness = 1.dp)

            // Inner log contents
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                if (messages.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No logged messages received yet.",
                            color = Color(0xFF757575),
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        state = scrollState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(messages) { message ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "[${message.timestamp}]",
                                    color = Color(0xFF4355B9),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = message.content,
                                    color = if (message.isSystemMessage) Color(0xFF9E9E9E) else Color(0xFF91F78E),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
