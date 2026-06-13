package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.di.ServiceLocator
import com.example.ui.screens.BleScannerScreen
import com.example.ui.theme.MyApplicationTheme

/**
 * Main entrance of the Single-Screen Android BLE Scanner Application.
 * Initializes permissions, checks hardware adapters, and binds local view models correctly.
 */
class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    
    // Instantiate ViewModel securely using ServiceLocator
    val viewModel = ServiceLocator.provideBleViewModel(this)

    setContent {
      MyApplicationTheme {
        BleScannerScreen(
            viewModel = viewModel,
            modifier = Modifier.fillMaxSize()
        )
      }
    }
  }
}
