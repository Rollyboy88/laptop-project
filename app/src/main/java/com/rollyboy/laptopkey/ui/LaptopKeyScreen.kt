package com.rollyboy.laptopkey.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rollyboy.laptopkey.R
import com.rollyboy.laptopkey.network.LaptopLockState
import com.rollyboy.laptopkey.ui.theme.LaptopKeyColors

@Composable
fun LaptopKeyScreen(
    state: LaptopKeyUiState,
    onSettingsClick: () -> Unit,
    onRefreshStatus: () -> Unit,
    onPowerOnClick: () -> Unit,
    onUnlockClick: () -> Unit,
    onKeyboardClick: () -> Unit,
    onMouseClick: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ambientGlow")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        LaptopKeyColors.BackgroundTop,
                        LaptopKeyColors.Background
                    )
                )
            )
    ) {
        Image(
            painter = painterResource(id = R.drawable.bg_space_glow),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (state.lockState == LaptopLockState.WAKING) pulseAlpha else 0.95f)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_laptop),
                        contentDescription = "Laptop Key",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Laptop Key",
                        color = LaptopKeyColors.TextPrimary,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp
                    )
                }

                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_settings),
                        contentDescription = "Settings",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            // Hero Laptop Artwork
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(245.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.laptop_hero),
                    contentDescription = "Laptop Preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(24.dp))
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to LaptopKeyColors.BackgroundTop.copy(alpha = 0.55f),
                                0.22f to Color.Transparent,
                                0.72f to Color.Transparent,
                                1.0f to LaptopKeyColors.Background
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to LaptopKeyColors.Background.copy(alpha = 0.65f),
                                0.14f to Color.Transparent,
                                0.86f to Color.Transparent,
                                1.0f to LaptopKeyColors.Background.copy(alpha = 0.65f)
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Device Card (#181C4A)
            DeviceStatusCard(
                deviceName = state.config.deviceName,
                networkLabel = state.config.networkLabel,
                lockState = state.lockState,
                latencyMs = state.lastLatencyMs,
                pulseAlpha = pulseAlpha,
                onClick = onRefreshStatus
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 1. Power On Button (#30CCF0 neon cyan border)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = RoundedCornerShape(20.dp),
                        ambientColor = LaptopKeyColors.PowerBorder.copy(alpha = 0.45f),
                        spotColor = LaptopKeyColors.PowerBorder.copy(alpha = 0.45f)
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .background(LaptopKeyColors.PowerFill.copy(alpha = 0.92f))
                    .border(
                        width = 1.6.dp,
                        color = LaptopKeyColors.PowerBorder,
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable(enabled = !state.isBusy, onClick = onPowerOnClick),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_power),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = if (state.lockState == LaptopLockState.WAKING) "Sending Power On..." else "Power On",
                        color = LaptopKeyColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Unlock with Fingerprint Button (#A426DC -> #4915A2 vibrant purple gradient)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .shadow(
                        elevation = 20.dp,
                        shape = RoundedCornerShape(20.dp),
                        ambientColor = LaptopKeyColors.UnlockTop.copy(alpha = 0.7f),
                        spotColor = LaptopKeyColors.UnlockTop.copy(alpha = 0.7f)
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFB52BF0),
                                LaptopKeyColors.UnlockTop,
                                LaptopKeyColors.UnlockBottom
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = Color(0xFFE09EFF).copy(alpha = 0.45f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable(enabled = !state.isBusy, onClick = onUnlockClick),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_fingerprint),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Unlock with Fingerprint",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Keyboard Button + Circular Mouse Button (matching 01-Home-Mouse-Button.png)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(LaptopKeyColors.KeyboardFill.copy(alpha = 0.88f))
                        .border(
                            width = 1.5.dp,
                            color = LaptopKeyColors.KeyboardBorder,
                            shape = RoundedCornerShape(20.dp)
                        )
                        .clickable(onClick = onKeyboardClick),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_keyboard),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = "Keyboard",
                            color = LaptopKeyColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF151638))
                        .border(
                            width = 1.6.dp,
                            color = LaptopKeyColors.KeyboardBorder,
                            shape = CircleShape
                        )
                        .clickable(onClick = onMouseClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_mouse),
                        contentDescription = "Mouse",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Inline Action Feedback Banner
            AnimatedVisibility(
                visible = state.bannerMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                state.bannerMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = LaptopKeyColors.DeviceCard.copy(alpha = 0.95f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (state.bannerIsError) LaptopKeyColors.StatusLocked.copy(alpha = 0.65f)
                            else LaptopKeyColors.PowerBorder.copy(alpha = 0.55f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = msg,
                                color = LaptopKeyColors.TextPrimary,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                if (state.bannerNeedsSettings) {
                                    TextButton(onClick = {
                                        onDismissBanner()
                                        onSettingsClick()
                                    }) {
                                        Text("Settings", color = LaptopKeyColors.PowerBorder, fontSize = 12.sp)
                                    }
                                }
                                TextButton(onClick = onDismissBanner) {
                                    Text("OK", color = LaptopKeyColors.TextSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(LaptopKeyColors.TextSecondary.copy(alpha = 0.55f))
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DeviceStatusCard(
    deviceName: String,
    networkLabel: String,
    lockState: LaptopLockState,
    latencyMs: Long?,
    pulseAlpha: Float,
    onClick: () -> Unit
) {
    val (statusLabel, statusColor) = when (lockState) {
        LaptopLockState.LOCKED -> "Locked" to LaptopKeyColors.StatusLocked
        LaptopLockState.UNLOCKED -> "Unlocked" to LaptopKeyColors.StatusUnlocked
        LaptopLockState.OFFLINE -> "Offline" to LaptopKeyColors.StatusOffline
        LaptopLockState.WAKING -> "Waking" to LaptopKeyColors.StatusWaking
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        color = LaptopKeyColors.DeviceCard.copy(alpha = 0.88f),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, LaptopKeyColors.DeviceCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(LaptopKeyColors.DeviceIconBox),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_laptop),
                        contentDescription = null,
                        tint = LaptopKeyColors.PowerBorder,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = deviceName,
                        color = LaptopKeyColors.TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_wifi),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (latencyMs != null) "$networkLabel • ${latencyMs}ms" else networkLabel,
                            color = LaptopKeyColors.TextSecondary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(statusColor.copy(alpha = 0.16f))
                    .border(
                        width = 1.dp,
                        color = statusColor.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(50)
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .alpha(if (lockState == LaptopLockState.WAKING) pulseAlpha else 1f)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = statusLabel,
                    color = statusColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
