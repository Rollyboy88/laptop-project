package com.rollyboy.laptopkey.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rollyboy.laptopkey.R
import com.rollyboy.laptopkey.network.LaptopLockState
import com.rollyboy.laptopkey.ui.theme.LaptopKeyColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun MouseKeyboardScreen(
    state: LaptopKeyUiState,
    onBack: () -> Unit,
    onRefreshStatus: () -> Unit,
    onToggleKeyboard: () -> Unit,
    onMoveMouse: (Int, Int) -> Unit,
    onScrollMouse: (Int) -> Unit,
    onClickMouse: (String, Boolean) -> Unit,
    onSendText: (String) -> Unit,
    onSendKey: (String) -> Unit,
    onUnlockWithPassword: (String) -> Unit,
    onDismissBanner: () -> Unit
) {
    var symbolsMode by remember { mutableStateOf(false) }
    var shiftOn by remember { mutableStateOf(false) }
    var lockPasswordBuffer by remember { mutableStateOf("") }
    var showLockPassword by remember { mutableStateOf(false) }

    val isLocked = state.lockState == LaptopLockState.LOCKED
    val (statusLabel, statusColor) = when (state.lockState) {
        LaptopLockState.UNLOCKED -> "${state.config.deviceName} · Connected" to LaptopKeyColors.StatusUnlocked
        LaptopLockState.LOCKED -> "${state.config.deviceName} · Locked" to LaptopKeyColors.StatusLocked
        LaptopLockState.WAKING -> "${state.config.deviceName} · Waking..." to LaptopKeyColors.StatusWaking
        LaptopLockState.OFFLINE -> "${state.config.deviceName} · Offline" to LaptopKeyColors.StatusOffline
    }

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
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Bar matching 02-Mouse-Keyboard-Closed.png
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_back),
                        contentDescription = "Back",
                        tint = LaptopKeyColors.TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onRefreshStatus() }
                ) {
                    Text(
                        text = "Mouse & Keyboard",
                        color = LaptopKeyColors.TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = statusLabel,
                            color = LaptopKeyColors.TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Lock-screen Password Typing Bar when Windows is Locked
            AnimatedVisibility(visible = isLocked) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = LaptopKeyColors.DeviceCard.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, LaptopKeyColors.StatusLocked.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lock),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Laptop Locked — Type password & press Enter",
                                color = LaptopKeyColors.StatusLocked,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (lockPasswordBuffer.isEmpty()) "Waiting for keyboard input..."
                                else if (showLockPassword) lockPasswordBuffer
                                else "•".repeat(lockPasswordBuffer.length),
                                color = LaptopKeyColors.TextPrimary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (lockPasswordBuffer.isNotEmpty()) {
                            TextButton(
                                onClick = { showLockPassword = !showLockPassword },
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Text(
                                    text = if (showLockPassword) "Hide" else "Show",
                                    color = LaptopKeyColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Button(
                                onClick = {
                                    val pw = lockPasswordBuffer
                                    lockPasswordBuffer = ""
                                    onUnlockWithPassword(pw)
                                },
                                enabled = !state.isBusy,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LaptopKeyColors.UnlockTop,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Unlock", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Inline Feedback Banner
            AnimatedVisibility(visible = state.bannerMessage != null) {
                state.bannerMessage?.let { msg ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = LaptopKeyColors.DeviceCard.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (state.bannerIsError) LaptopKeyColors.StatusLocked.copy(alpha = 0.6f)
                            else LaptopKeyColors.PowerBorder.copy(alpha = 0.6f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = msg,
                                color = LaptopKeyColors.TextPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onDismissBanner,
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text("OK", color = LaptopKeyColors.PowerBorder, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Touchpad Box (Swipe to move cursor, tap to click, 2-finger scroll)
            TouchpadArea(
                sensitivity = state.config.touchpadSensitivity,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                onMove = onMoveMouse,
                onTapClick = { onClickMouse("left", false) },
                onDoubleTapClick = { onClickMouse("left", true) },
                onScroll = onScrollMouse
            )

            // Left Click & Right Click Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RemoteActionPill(
                    label = "Left Click",
                    iconRes = R.drawable.ic_mouse_left,
                    modifier = Modifier.weight(1f),
                    onClick = { onClickMouse("left", false) }
                )
                RemoteActionPill(
                    label = "Right Click",
                    iconRes = R.drawable.ic_mouse_right,
                    modifier = Modifier.weight(1f),
                    onClick = { onClickMouse("right", false) }
                )
            }

            // Keyboard / Hide Keyboard Toggle Button
            RemoteActionPill(
                label = if (state.remoteKeyboardOpen) "Hide Keyboard" else "Keyboard",
                iconRes = R.drawable.ic_keyboard,
                modifier = Modifier.fillMaxWidth(),
                onClick = onToggleKeyboard
            )

            // Built-in Dark Neon Keyboard matching 03-Mouse-Keyboard-Open.png
            AnimatedVisibility(
                visible = state.remoteKeyboardOpen,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                OnScreenNeonKeyboard(
                    symbolsMode = symbolsMode,
                    shiftOn = shiftOn,
                    onToggleSymbols = { symbolsMode = !symbolsMode },
                    onToggleShift = { shiftOn = !shiftOn },
                    onChar = { ch ->
                        if (isLocked) {
                            lockPasswordBuffer += ch
                        } else {
                            onSendText(ch)
                        }
                        if (shiftOn) shiftOn = false
                    },
                    onBackspace = {
                        if (isLocked) {
                            if (lockPasswordBuffer.isNotEmpty()) {
                                lockPasswordBuffer = lockPasswordBuffer.dropLast(1)
                            }
                        } else {
                            onSendKey("BACKSPACE")
                        }
                    },
                    onEnter = {
                        if (isLocked && lockPasswordBuffer.isNotEmpty()) {
                            val pw = lockPasswordBuffer
                            lockPasswordBuffer = ""
                            onUnlockWithPassword(pw)
                        } else {
                            onSendKey("ENTER")
                        }
                    },
                    onSpecialKey = { key ->
                        if (isLocked && key == "SPACE") {
                            lockPasswordBuffer += " "
                        } else {
                            onSendKey(key)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun TouchpadArea(
    sensitivity: Float,
    modifier: Modifier = Modifier,
    onMove: (Int, Int) -> Unit,
    onTapClick: () -> Unit,
    onDoubleTapClick: () -> Unit,
    onScroll: (Int) -> Unit
) {
    var accX = 0f
    var accY = 0f
    var scrollAcc = 0f
    var lastTapTime = 0L

    Box(
        modifier = modifier
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(24.dp),
                ambientColor = LaptopKeyColors.KeyboardBorder.copy(alpha = 0.25f),
                spotColor = LaptopKeyColors.KeyboardBorder.copy(alpha = 0.25f)
            )
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1D1147),
                        Color(0xFF110D33),
                        Color(0xFF0A0B24)
                    )
                )
            )
            .border(
                width = 1.6.dp,
                color = LaptopKeyColors.KeyboardBorder.copy(alpha = 0.85f),
                shape = RoundedCornerShape(24.dp)
            )
            .pointerInput(sensitivity) {
                awaitPointerEventScope {
                    while (true) {
                        val downEvent = awaitPointerEvent(PointerEventPass.Main)
                        val downChange = downEvent.changes.firstOrNull { it.pressed } ?: continue
                        val startPos = downChange.position
                        var moved = false
                        var maxPointers = downEvent.changes.count { it.pressed }
                        accX = 0f
                        accY = 0f
                        scrollAcc = 0f

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            maxPointers = maxOf(maxPointers, pressed.size)

                            if (pressed.size >= 2) {
                                // Two-finger vertical scroll
                                val avgDy = pressed.map { it.position.y - it.previousPosition.y }.average().toFloat()
                                if (abs(avgDy) > 0.5f) {
                                    moved = true
                                    scrollAcc += avgDy
                                    if (abs(scrollAcc) >= 12f) {
                                        val wheelDelta = (scrollAcc * 4f).roundToInt()
                                        scrollAcc = 0f
                                        onScroll(-wheelDelta)
                                    }
                                }
                            } else {
                                val p = pressed.first()
                                val delta = p.position - p.previousPosition
                                if ((p.position - startPos).getDistance() > 10f) {
                                    moved = true
                                }
                                if (moved && maxPointers == 1) {
                                    accX += delta.x * sensitivity
                                    accY += delta.y * sensitivity
                                    val dx = accX.roundToInt()
                                    val dy = accY.roundToInt()
                                    if (dx != 0 || dy != 0) {
                                        accX -= dx
                                        accY -= dy
                                        onMove(dx, dy)
                                    }
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }

                        if (!moved && maxPointers == 1) {
                            val now = System.currentTimeMillis()
                            if (now - lastTapTime < 260L) {
                                lastTapTime = 0L
                                onDoubleTapClick()
                            } else {
                                lastTapTime = now
                                onTapClick()
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_cursor),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = "Swipe to move cursor",
                color = LaptopKeyColors.TextPrimary.copy(alpha = 0.92f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Tap = Left Click  •  2-Finger Drag = Scroll",
                color = LaptopKeyColors.TextSecondary.copy(alpha = 0.65f),
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun RemoteActionPill(
    label: String,
    iconRes: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (pressed) LaptopKeyColors.DeviceIconBox else LaptopKeyColors.KeyboardFill.copy(alpha = 0.9f)
            )
            .border(
                width = 1.4.dp,
                color = LaptopKeyColors.KeyboardBorder.copy(alpha = 0.85f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                color = LaptopKeyColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun OnScreenNeonKeyboard(
    symbolsMode: Boolean,
    shiftOn: Boolean,
    onToggleSymbols: () -> Unit,
    onToggleShift: () -> Unit,
    onChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onSpecialKey: (String) -> Unit
) {
    val row1 = if (symbolsMode) {
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    } else {
        listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P")
    }
    val row2 = if (symbolsMode) {
        listOf("@", "#", "$", "_", "&", "-", "+", "(", ")")
    } else {
        listOf("A", "S", "D", "F", "G", "H", "J", "K", "L")
    }
    val row3 = if (symbolsMode) {
        listOf("*", "\"", "'", ":", ";", "!", "?")
    } else {
        listOf("Z", "X", "C", "V", "B", "N", "M")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Quick system & navigation strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf(
                "Esc" to "ESC",
                "Tab" to "TAB",
                "←" to "LEFT",
                "↑" to "UP",
                "↓" to "DOWN",
                "→" to "RIGHT",
                "Lock" to "LOCK",
                "Vol-" to "VOL_DOWN",
                "Vol+" to "VOL_UP"
            ).forEach { (label, code) ->
                KeyCap(
                    label = label,
                    modifier = Modifier.weight(1f),
                    height = 32.dp,
                    fontSize = 11,
                    containerColor = Color(0xFF13173A)
                ) { onSpecialKey(code) }
            }
        }

        // Row 1
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            row1.forEach { key ->
                val out = if (!symbolsMode && !shiftOn) key.lowercase() else key
                KeyCap(
                    label = if (symbolsMode || shiftOn) key else key.lowercase(),
                    modifier = Modifier.weight(1f)
                ) { onChar(out) }
            }
        }

        // Row 2
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            row2.forEach { key ->
                val out = if (!symbolsMode && !shiftOn) key.lowercase() else key
                KeyCap(
                    label = if (symbolsMode || shiftOn) key else key.lowercase(),
                    modifier = Modifier.weight(1f)
                ) { onChar(out) }
            }
        }

        // Row 3: Shift/Sym + 7 keys + Backspace
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            KeyCap(
                label = if (symbolsMode) "/" else "⇧",
                modifier = Modifier.weight(1.35f),
                containerColor = if (!symbolsMode && shiftOn) Color(0xFF7B2BF9) else Color(0xFF1E2249),
                textColor = if (!symbolsMode && shiftOn) Color.White else Color(0xFFA77BFF)
            ) {
                if (symbolsMode) onChar("/") else onToggleShift()
            }

            row3.forEach { key ->
                val out = if (!symbolsMode && !shiftOn) key.lowercase() else key
                KeyCap(
                    label = if (symbolsMode || shiftOn) key else key.lowercase(),
                    modifier = Modifier.weight(1f)
                ) { onChar(out) }
            }

            Box(
                modifier = Modifier
                    .weight(1.45f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1E2249))
                    .clickable(onClick = onBackspace),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_backspace),
                    contentDescription = "Backspace",
                    tint = LaptopKeyColors.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Row 4: ?123 + , + Space + . + Enter
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            KeyCap(
                label = if (symbolsMode) "ABC" else "?123",
                modifier = Modifier.weight(1.4f),
                fontSize = 13,
                containerColor = Color(0xFF1E2249)
            ) { onToggleSymbols() }

            KeyCap(
                label = ",",
                modifier = Modifier.weight(0.95f),
                containerColor = Color(0xFF181D3D)
            ) { onChar(",") }

            KeyCap(
                label = "Space",
                modifier = Modifier.weight(3.8f),
                fontSize = 14,
                containerColor = Color(0xFF1A1F42)
            ) { onSpecialKey("SPACE") }

            KeyCap(
                label = ".",
                modifier = Modifier.weight(0.95f),
                containerColor = Color(0xFF181D3D)
            ) { onChar(".") }

            KeyCap(
                label = "Enter ↵",
                modifier = Modifier.weight(2.0f),
                fontSize = 14,
                containerColor = Color(0xFF7425F5),
                textColor = Color.White
            ) { onEnter() }
        }
    }
}

@Composable
private fun KeyCap(
    label: String,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 44.dp,
    fontSize: Int = 16,
    containerColor: Color = Color(0xFF1A1F42),
    textColor: Color = LaptopKeyColors.TextPrimary,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed) LaptopKeyColors.UnlockTop.copy(alpha = 0.7f) else containerColor)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
