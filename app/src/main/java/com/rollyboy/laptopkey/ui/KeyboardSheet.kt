package com.rollyboy.laptopkey.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rollyboy.laptopkey.R
import com.rollyboy.laptopkey.ui.theme.LaptopKeyColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyboardSheet(
    deviceName: String,
    onDismiss: () -> Unit,
    onSendText: (String) -> Unit,
    onSendKey: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inputText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LaptopKeyColors.SheetBackground,
        contentColor = LaptopKeyColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_keyboard),
                    contentDescription = null,
                    tint = LaptopKeyColors.KeyboardBorder,
                    modifier = Modifier.size(24.dp)
                )
                Column {
                    Text(
                        text = "Remote Keyboard",
                        color = LaptopKeyColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Send text & shortcuts to $deviceName",
                        color = LaptopKeyColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text("Type text to send...", color = LaptopKeyColors.TextSecondary.copy(alpha = 0.6f))
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LaptopKeyColors.KeyboardBorder,
                        unfocusedBorderColor = LaptopKeyColors.DeviceCardBorder,
                        focusedTextColor = LaptopKeyColors.TextPrimary,
                        unfocusedTextColor = LaptopKeyColors.TextPrimary,
                        focusedContainerColor = LaptopKeyColors.DeviceCard,
                        unfocusedContainerColor = LaptopKeyColors.DeviceCard
                    )
                )
                Button(
                    onClick = {
                        if (inputText.isNotEmpty()) {
                            onSendText(inputText)
                            inputText = ""
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LaptopKeyColors.UnlockTop,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Text("Send", fontWeight = FontWeight.SemiBold)
                }
            }

            Text(
                text = "Typing Keys",
                color = LaptopKeyColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickKeyButton("Enter", Modifier.weight(1f)) { onSendKey("ENTER") }
                QuickKeyButton("Space", Modifier.weight(1f)) { onSendKey("SPACE") }
                QuickKeyButton("Back", Modifier.weight(1f)) { onSendKey("BACKSPACE") }
                QuickKeyButton("Esc", Modifier.weight(1f)) { onSendKey("ESC") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickKeyButton("←", Modifier.weight(1f)) { onSendKey("LEFT") }
                QuickKeyButton("↑", Modifier.weight(1f)) { onSendKey("UP") }
                QuickKeyButton("↓", Modifier.weight(1f)) { onSendKey("DOWN") }
                QuickKeyButton("→", Modifier.weight(1f)) { onSendKey("RIGHT") }
            }

            Text(
                text = "System & Media",
                color = LaptopKeyColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickKeyButton("Vol -", Modifier.weight(1f)) { onSendKey("VOL_DOWN") }
                QuickKeyButton("Mute", Modifier.weight(1f)) { onSendKey("VOL_MUTE") }
                QuickKeyButton("Vol +", Modifier.weight(1f)) { onSendKey("VOL_UP") }
                QuickKeyButton("Alt+Tab", Modifier.weight(1f)) { onSendKey("ALT_TAB") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickKeyButton(
                    label = "Lock Screen",
                    modifier = Modifier.weight(1f),
                    borderColor = LaptopKeyColors.StatusLocked
                ) { onSendKey("LOCK") }
                QuickKeyButton(
                    label = "Sleep PC",
                    modifier = Modifier.weight(1f),
                    borderColor = LaptopKeyColors.PowerBorder
                ) { onSendKey("SLEEP") }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun QuickKeyButton(
    label: String,
    modifier: Modifier = Modifier,
    borderColor: Color = LaptopKeyColors.DeviceCardBorder,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(46.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = LaptopKeyColors.DeviceCard,
            contentColor = LaptopKeyColors.TextPrimary
        ),
        contentPadding = PaddingValues(horizontal = 6.dp)
    ) {
        Text(text = label, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
