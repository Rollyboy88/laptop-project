package com.rollyboy.laptopkey

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rollyboy.laptopkey.ui.KeyboardSheet
import com.rollyboy.laptopkey.ui.LaptopKeyScreen
import com.rollyboy.laptopkey.ui.LaptopKeyViewModel
import com.rollyboy.laptopkey.ui.SettingsScreen
import com.rollyboy.laptopkey.ui.theme.LaptopKeyTheme

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            LaptopKeyTheme {
                val vm: LaptopKeyViewModel = viewModel()
                val state by vm.uiState.collectAsState()

                if (state.showSettings) {
                    BackHandler { vm.closeSettings() }
                    SettingsScreen(
                        config = state.config,
                        onGenerateSecret = { vm.generateSecret() },
                        onTestConnection = { candidate -> vm.testConnection(candidate) },
                        onSave = { updated -> vm.saveConfig(updated) },
                        onBack = { vm.closeSettings() }
                    )
                } else {
                    LaptopKeyScreen(
                        state = state,
                        onSettingsClick = { vm.openSettings() },
                        onRefreshStatus = { vm.refreshStatus(silent = false) },
                        onPowerOnClick = { vm.powerOn() },
                        onUnlockClick = { vm.unlockWithFingerprint(this@MainActivity) },
                        onKeyboardClick = { vm.openKeyboard() },
                        onDismissBanner = { vm.dismissBanner() }
                    )

                    if (state.showKeyboard) {
                        KeyboardSheet(
                            deviceName = state.config.deviceName,
                            onDismiss = { vm.closeKeyboard() },
                            onSendText = { text -> vm.sendText(text) },
                            onSendKey = { key -> vm.sendKey(key) }
                        )
                    }
                }
            }
        }
    }
}
