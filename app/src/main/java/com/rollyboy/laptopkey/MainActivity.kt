package com.rollyboy.laptopkey

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rollyboy.laptopkey.ui.LaptopKeyScreen
import com.rollyboy.laptopkey.ui.LaptopKeyViewModel
import com.rollyboy.laptopkey.ui.MouseKeyboardScreen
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

                when {
                    state.showSettings -> {
                        BackHandler { vm.closeSettings() }
                        SettingsScreen(
                            config = state.config,
                            detectedUsername = state.detectedUsername,
                            onGenerateSecret = { vm.generateSecret() },
                            onTestConnection = { candidate -> vm.testConnection(candidate) },
                            onSave = { updated -> vm.saveConfig(updated) },
                            onBack = { vm.closeSettings() }
                        )
                    }
                    state.showRemote -> {
                        BackHandler { vm.closeRemote() }
                        MouseKeyboardScreen(
                            state = state,
                            onBack = { vm.closeRemote() },
                            onRefreshStatus = { vm.refreshStatus(silent = false) },
                            onToggleKeyboard = { vm.toggleRemoteKeyboard() },
                            onMoveMouse = { dx, dy -> vm.moveMouse(dx, dy) },
                            onScrollMouse = { dy -> vm.scrollMouse(dy) },
                            onClickMouse = { btn, dbl -> vm.clickMouse(btn, dbl) },
                            onSendText = { txt -> vm.sendText(txt) },
                            onSendKey = { key -> vm.sendKey(key) },
                            onUnlockWithPassword = { pw -> vm.unlockWithTypedPassword(pw) },
                            onDismissBanner = { vm.dismissBanner() }
                        )
                    }
                    else -> {
                        LaptopKeyScreen(
                            state = state,
                            onSettingsClick = { vm.openSettings() },
                            onRefreshStatus = { vm.refreshStatus(silent = false) },
                            onPowerOnClick = { vm.powerOn() },
                            onUnlockClick = { vm.unlockWithFingerprint(this@MainActivity) },
                            onKeyboardClick = { vm.openKeyboardRemote() },
                            onMouseClick = { vm.openMouseRemote() },
                            onDismissBanner = { vm.dismissBanner() }
                        )
                    }
                }
            }
        }
    }
}
