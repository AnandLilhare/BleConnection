package com.example.di

import android.content.Context
import com.example.data.ble.VButtonBleManager
import com.example.data.repository.BleRepository
import com.example.viewmodel.BleViewModel

/**
 * Modern DI Container / Service Locator pattern designed for Jetpack Compose.
 * Leverages constructor injection to preserve rapid local unit testability with Robolectric.
 */
object ServiceLocator {
    private var bleManager: VButtonBleManager? = null
    private var bleRepository: BleRepository? = null

    /**
     * Single instance provider for VButtonBleManager
     */
    fun provideBleManager(context: Context): VButtonBleManager {
        return bleManager ?: synchronized(this) {
            bleManager ?: VButtonBleManager(context.applicationContext).also { bleManager = it }
        }
    }

    /**
     * Single instance provider for BleRepository
     */
    fun provideBleRepository(context: Context): BleRepository {
        return bleRepository ?: synchronized(this) {
            val manager = provideBleManager(context)
            bleRepository ?: BleRepository(context.applicationContext, manager).also { bleRepository = it }
        }
    }

    /**
     * Viewmodel Factory equivalent helper method
     */
    fun provideBleViewModel(context: Context): BleViewModel {
        val repo = provideBleRepository(context)
        return BleViewModel(repo)
    }
}
