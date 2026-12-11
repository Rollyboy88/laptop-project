package com.rollyboy.laptopkey.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rollyboy.laptopkey.data.LaptopConfig
import com.rollyboy.laptopkey.ui.theme.LaptopKeyColors
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    config: LaptopConfig,
    detectedUsername: String = "",
    onGenerateSecret: () -> String,
    onTestConnection: suspend (LaptopConfig) -> String,
    onSave: (LaptopConfig) -> Unit,
    onBack: () -> Unit
) {
    var deviceName by remember(config) { mutableStateOf(config.deviceName) }
    var networkLabel by remember(config) { mutableStateOf(config.networkLabel) }
    var macAddress by remember(config) { mutableStateOf(config.macAddress) }
    var broadcastIp by remember(config) { mutableStateOf(config.broadcastIp) }
    var laptopIp by remember(config) { mutableStateOf(config.laptopIp) }
    var portText by remember(config) { mutableStateOf(config.companionPort.toString()) }
    var pairingSecret by remember(config) { mutableStateOf(config.pairingSecret) }
    var windowsUsername by remember(config) { mutableStateOf(config.windowsUsername) }
    var windowsPassword by remember(config) { mutableStateOf(config.windowsPassword) }
    var requireBiometric by remember(config) { mutableStateOf(config.requireBiometric) }
    var touchpadSensitivity by remember(config) { mutableFloatStateOf(config.touchpadSensitivity) }
    var showPassword by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    fun currentDraft(): LaptopConfig = LaptopConfig(
        deviceName = deviceName,
        networkLabel = networkLabel,
        macAddress = macAddress,
        broadcastIp = broadcastIp,
        laptopIp = laptopIp,
        companionPort = portText.toIntOrNull()?.coerceIn(1, 65535) ?: 8765,
        pairingSecret = pairingSecret,
        windowsUsername = windowsUsername,
        windowsPassword = windowsPassword,
        requireBiometric = requireBiometric,
        touchpadSensitivity = touchpadSensitivity
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(LaptopKeyColors.BackgroundTop, LaptopKeyColors.Background)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Laptop Settings",
                    color = LaptopKeyColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onBack) {
                    Text("Done", color = LaptopKeyColors.PowerBorder, fontSize = 16.sp)
                }
            }

            SectionCard(title = "Device Identity") {
                StyledField(
                    label = "Laptop Name",
                    value = deviceName,
                    onValueChange = { deviceName = it },
                    placeholder = "My Laptop"
                )
                StyledField(
                    label = "Wi-Fi Label",
                    value = networkLabel,
                    onValueChange = { networkLabel = it },
                    placeholder = "Home Wi-Fi"
                )
            }

            SectionCard(title = "Wake-on-LAN (Power On)") {
                StyledField(
                    label = "Laptop MAC Address",
                    value = macAddress,
                    onValueChange = { macAddress = it },
                    placeholder = "AA:BB:CC:DD:EE:FF"
                )
                StyledField(
                    label = "Broadcast IP",
                    value = broadcastIp,
                    onValueChange = { broadcastIp = it },
                    placeholder = "255.255.255.255"
                )
            }

            SectionCard(title = "Windows Companion & Win+L Unlock") {
                StyledField(
                    label = "Laptop Local IP",
                    value = laptopIp,
                    onValueChange = { laptopIp = it },
                    placeholder = "192.168.1.50"
                )
                StyledField(
                    label = "Companion Port",
                    value = portText,
                    onValueChange = { portText = it.filter { c -> c.isDigit() } },
                    placeholder = "8765",
                    keyboardType = KeyboardType.Number
                )
                StyledField(
                    label = "Pairing Secret",
                    value = pairingSecret,
                    onValueChange = { pairingSecret = it },
                    placeholder = "Shared secret token"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(pairingSecret))
                            testStatus = "Pairing Secret copied to clipboard"
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LaptopKeyColors.DeviceCardBorder)
                    ) {
                        Text("Copy Secret", color = LaptopKeyColors.TextSecondary, fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            pairingSecret = onGenerateSecret()
                            testStatus = "Generated new Pairing Secret — copy to Windows companion"
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LaptopKeyColors.KeyboardBorder.copy(alpha = 0.6f))
                    ) {
                        Text("New Secret", color = LaptopKeyColors.KeyboardBorder, fontSize = 13.sp)
                    }
                }

                StyledField(
                    label = "Windows Username (Optional)",
                    value = windowsUsername,
                    onValueChange = { windowsUsername = it },
                    placeholder = detectedUsername.ifBlank { "Auto-detects logged-in Windows user" }
                )

                StyledField(
                    label = "Windows Account Password (for Fingerprint Unlock)",
                    value = windowsPassword,
                    onValueChange = { windowsPassword = it },
                    placeholder = "Use Account Password (not PIN) • Encrypted",
                    isPassword = !showPassword,
                    trailingActionLabel = if (showPassword) "Hide" else "Show",
                    onTrailingAction = { showPassword = !showPassword }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Require Fingerprint",
                            color = LaptopKeyColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Verify biometric before sending Unlock",
                            color = LaptopKeyColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = requireBiometric,
                        onCheckedChange = { requireBiometric = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = LaptopKeyColors.UnlockTop
                        )
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (isTesting) return@OutlinedButton
                        isTesting = true
                        testStatus = "Testing connection..."
                        scope.launch {
                            testStatus = onTestConnection(currentDraft())
                            isTesting = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, LaptopKeyColors.PowerBorder.copy(alpha = 0.8f))
                ) {
                    Text(
                        text = if (isTesting) "Checking..." else "Test Companion Connection",
                        color = LaptopKeyColors.PowerBorder,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (!testStatus.isNullOrBlank()) {
                    Text(
                        text = testStatus!!,
                        color = if (testStatus!!.startsWith("Offline")) LaptopKeyColors.StatusLocked else LaptopKeyColors.StatusUnlocked,
                        fontSize = 13.sp
                    )
                }
            }

            SectionCard(title = "Mouse Touchpad") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Cursor Speed", color = LaptopKeyColors.TextPrimary, fontSize = 14.sp)
                    Text(
                        text = "${"%.1f".format(touchpadSensitivity)}x",
                        color = LaptopKeyColors.PowerBorder,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Slider(
                    value = touchpadSensitivity,
                    onValueChange = { touchpadSensitivity = it },
                    valueRange = 0.6f..3.5f,
                    colors = SliderDefaults.colors(
                        thumbColor = LaptopKeyColors.KeyboardBorder,
                        activeTrackColor = LaptopKeyColors.UnlockTop
                    )
                )
            }

            SectionCard(title = "Quick Setup Guide") {
                Text(
                    text = "1. On Windows, run setup-windows.ps1 as Administrator to install LaptopKeyCredProvider.dll (for Win+L unlock), enable Wake-on-LAN, and open TCP/UDP port 8765.\n" +
                        "2. Start LaptopKeyAgent.exe and enter your MAC, Laptop IP, Pairing Secret, and Windows Account Password here.\n" +
                        "3. Unlock with Fingerprint or open Mouse & Keyboard to swipe cursor, click, and type your password to unlock!",
                    color = LaptopKeyColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }

            Button(
                onClick = {
                    onSave(currentDraft())
                    onBack()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LaptopKeyColors.UnlockTop,
                    contentColor = Color.White
                )
            ) {
                Text("Save Configuration", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = LaptopKeyColors.DeviceCard.copy(alpha = 0.9f),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, LaptopKeyColors.DeviceCardBorder)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                color = LaptopKeyColors.PowerBorder,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
private fun StyledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
    trailingActionLabel: String? = null,
    onTrailingAction: (() -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        placeholder = { Text(placeholder, color = LaptopKeyColors.TextSecondary.copy(alpha = 0.5f)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (trailingActionLabel != null && onTrailingAction != null) {
            {
                TextButton(onClick = onTrailingAction) {
                    Text(trailingActionLabel, color = LaptopKeyColors.PowerBorder, fontSize = 12.sp)
                }
            }
        } else null,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = LaptopKeyColors.PowerBorder,
            unfocusedBorderColor = LaptopKeyColors.DeviceCardBorder,
            focusedLabelColor = LaptopKeyColors.PowerBorder,
            unfocusedLabelColor = LaptopKeyColors.TextSecondary,
            focusedTextColor = LaptopKeyColors.TextPrimary,
            unfocusedTextColor = LaptopKeyColors.TextPrimary,
            focusedContainerColor = LaptopKeyColors.Background.copy(alpha = 0.55f),
            unfocusedContainerColor = LaptopKeyColors.Background.copy(alpha = 0.55f)
        )
    )
}
