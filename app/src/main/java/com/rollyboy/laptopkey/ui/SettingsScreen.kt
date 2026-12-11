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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    onTestConnection: suspend (LaptopConfig) -> LaptopKeyViewModel.ConnectionCheckResult,
    onSave: (LaptopConfig) -> Unit,
    onBack: () -> Unit
) {
    var laptopIp by remember(config) { mutableStateOf(config.laptopIp) }
    var macAddress by remember(config) { mutableStateOf(config.macAddress) }
    var pairingSecret by remember(config) { mutableStateOf(config.pairingSecret) }
    var windowsPassword by remember(config) { mutableStateOf(config.windowsPassword) }
    var showPassword by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    fun currentDraft(): LaptopConfig = config.copy(
        laptopIp = laptopIp.trim(),
        macAddress = macAddress.trim().uppercase(),
        pairingSecret = pairingSecret.trim(),
        windowsPassword = windowsPassword,
        windowsUsername = "",
        companionPort = 8765,
        broadcastIp = "255.255.255.255",
        requireBiometric = true,
        touchpadSensitivity = 1.8f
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
                    text = "Settings",
                    color = LaptopKeyColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onBack) {
                    Text("Back", color = LaptopKeyColors.PowerBorder, fontSize = 16.sp)
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = LaptopKeyColors.DeviceCard.copy(alpha = 0.9f),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, LaptopKeyColors.DeviceCardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    StyledField(
                        label = "Laptop IP",
                        value = laptopIp,
                        onValueChange = { laptopIp = it },
                        placeholder = "e.g. 10.158.102.138"
                    )

                    StyledField(
                        label = "MAC Address (Power On)",
                        value = macAddress,
                        onValueChange = { macAddress = it },
                        placeholder = "e.g. F8:59:71:01:80:47"
                    )

                    StyledField(
                        label = "Pairing Secret",
                        value = pairingSecret,
                        onValueChange = { pairingSecret = it },
                        placeholder = "Paste secret from LaptopKeyAgent"
                    )

                    StyledField(
                        label = "Windows Password",
                        value = windowsPassword,
                        onValueChange = { windowsPassword = it },
                        placeholder = "Windows login password",
                        isPassword = !showPassword,
                        trailingActionLabel = if (showPassword) "Hide" else "Show",
                        onTrailingAction = { showPassword = !showPassword }
                    )

                    OutlinedButton(
                        onClick = {
                            if (isTesting) return@OutlinedButton
                            isTesting = true
                            testStatus = "Checking / scanning Hotspot & Wi-Fi..."
                            scope.launch {
                                val res = onTestConnection(currentDraft())
                                if (!res.discoveredIp.isNullOrBlank()) {
                                    laptopIp = res.discoveredIp
                                }
                                testStatus = res.message
                                isTesting = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LaptopKeyColors.PowerBorder.copy(alpha = 0.8f))
                    ) {
                        Text(
                            text = if (isTesting) "Scanning..." else "Test / Auto-Find Laptop",
                            color = LaptopKeyColors.PowerBorder,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (!testStatus.isNullOrBlank()) {
                        Text(
                            text = testStatus!!,
                            color = if (testStatus!!.startsWith("Offline") || testStatus!!.contains("mismatch", ignoreCase = true)) {
                                LaptopKeyColors.StatusLocked
                            } else {
                                LaptopKeyColors.StatusUnlocked
                            },
                            fontSize = 13.sp
                        )
                    }
                }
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
                Text("Save", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(12.dp))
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
