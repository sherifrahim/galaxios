package com.watchbridge.ui.screens

import android.content.Intent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.watchbridge.R
import com.watchbridge.ams.AmsMediaManager
import com.watchbridge.ble.BondManager
import com.watchbridge.ble.ConnectionStateMachine
import com.watchbridge.phone.PhoneLink
import com.watchbridge.service.PhoneSwitch
import com.watchbridge.service.WatchBridgeService
import com.watchbridge.service.switchToIphone
import com.watchbridge.ui.CameraRemoteActivity
import com.watchbridge.ui.FindPhoneActivity
import com.watchbridge.ui.GlanceActivity
import com.watchbridge.ui.WorkoutActivity
import com.watchbridge.ui.components.NavigationRow
import com.watchbridge.ui.components.WatchBridgeScaffold
import com.watchbridge.ui.theme.StatusConnected
import com.watchbridge.ui.theme.StatusConnecting
import com.watchbridge.ui.theme.StatusDisconnected
import com.watchbridge.ui.theme.StatusIdle
import com.watchbridge.ui.theme.SurfaceCard
import com.watchbridge.ui.theme.SystemColors
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun HomeScreen(
    onNavigateToPairing: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToMedia: () -> Unit,
    onNavigateToHealth: () -> Unit,
    onReconnect: () -> Unit,
    onTurnOnBluetooth: () -> Unit
) {
    val context = LocalContext.current
    val phone by PhoneSwitch.current(context).collectAsState()
    val sm = WatchBridgeService.stateMachine
    val session = WatchBridgeService.sessionManager
    val noMedia = remember { MutableStateFlow(AmsMediaManager.MediaState()) }
    val media by (WatchBridgeService.mediaManager?.state ?: noMedia).collectAsState()

    val notStarted = remember { MutableStateFlow(ConnectionStateMachine.State.IDLE) }
    val smState by (sm?.state ?: notStarted).collectAsState()

    val weather by PhoneLink.weather.collectAsState()
    val agenda by PhoneLink.agenda.collectAsState()
    val now = System.currentTimeMillis() / 1000
    val listState = rememberScalingLazyListState()

    WatchBridgeScaffold(listState = listState) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 28.dp, start = 10.dp, end = 10.dp, bottom = 48.dp),
            autoCentering = AutoCenteringParams()
        ) {
            // Title
            item {
                Text(
                    text = "Galaxios",
                    style = MaterialTheme.typography.title3,
                    textAlign = TextAlign.Center
                )
            }

            // Status card
            item {
                Spacer(Modifier.height(8.dp))
                StatusCard(
                    smState = smState,
                    usingAndroid = phone == PhoneSwitch.Phone.ANDROID,
                    activeCount = session?.getActiveUidCount() ?: 0
                )
            }

            // Action button
            item {
                Spacer(Modifier.height(8.dp))
                if (phone == PhoneSwitch.Phone.ANDROID) {
                    SwitchChip("Switch to iPhone", "Takes a second") { switchToIphone(context) }
                } else {
                    ActionChip(
                        smState = smState,
                        onNavigateToPairing = onNavigateToPairing,
                        onReconnect = onReconnect,
                        onTurnOnBluetooth = onTurnOnBluetooth,
                        onUseAndroid = { PhoneSwitch.use(context, PhoneSwitch.Phone.ANDROID) }
                    )
                }
            }

            item {
                NavigationRow(
                    "Health", R.drawable.ic_health, SystemColors.Pink, "Steps, heart, sleep",
                    onNavigateToHealth
                )
            }

            item {
                NavigationRow("Workout", R.drawable.ic_run, SystemColors.Green, "Map, pace, heart rate") {
                    context.startActivity(Intent(context, WorkoutActivity::class.java))
                }
            }

            if (phone == PhoneSwitch.Phone.IPHONE) {
                item {
                    NavigationRow("Find iPhone", R.drawable.ic_phone, SystemColors.Teal, "Plays a sound on it") {
                        context.startActivity(Intent(context, FindPhoneActivity::class.java))
                    }
                }
                item {
                    NavigationRow(
                        "Weather", weather?.now(now)?.second?.icon ?: R.drawable.ic_w_sun, SystemColors.Blue,
                        weather?.let { "${it.now(now).first}° in ${it.place}" } ?: "From your iPhone"
                    ) { context.startActivity(GlanceActivity.intent(context, calendar = false)) }
                }
                item {
                    NavigationRow(
                        "Up Next", R.drawable.ic_calendar, SystemColors.Orange,
                        agenda?.let { it.next(now)?.title ?: "Nothing coming up" } ?: "Calendar and reminders"
                    ) { context.startActivity(GlanceActivity.intent(context, calendar = true)) }
                }
                item {
                    NavigationRow("Camera", R.drawable.ic_camera, SystemColors.Gray, "See through your iPhone") {
                        context.startActivity(Intent(context, CameraRemoteActivity::class.java))
                    }
                }
            }

            // iPhone media controls
            item {
                NavigationRow(
                    "Now Playing", R.drawable.ic_music_note, SystemColors.Red,
                    when {
                        media.title.isNotEmpty() -> media.title
                        media.hasPlayer -> media.playerName
                        else -> "Control phone music"
                    },
                    onNavigateToMedia
                )
            }

            // Settings chip
            item {
                NavigationRow("Settings", R.drawable.ic_settings, SystemColors.Gray, onClick = onNavigateToSettings)
            }
        }
    }
}

@Composable
private fun SwitchChip(label: String, detail: String, onClick: () -> Unit) {
    Chip(
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        secondaryLabel = { Text(detail, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_swap),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        },
        colors = ChipDefaults.primaryChipColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun StatusCard(
    smState: ConnectionStateMachine.State,
    usingAndroid: Boolean,
    activeCount: Int
) {
    val (statusText, statusColor, isPulsing) = if (usingAndroid) {
        Triple("Using Android", StatusIdle, false)
    } else when (smState) {
        ConnectionStateMachine.State.IDLE -> Triple("Not Connected", StatusIdle, false)
        ConnectionStateMachine.State.ADVERTISING -> Triple("Ready to Pair", StatusConnecting, true)
        ConnectionStateMachine.State.CONNECTING -> Triple("Connecting…", StatusConnecting, true)
        ConnectionStateMachine.State.CONNECTED -> Triple("Connecting…", StatusConnecting, true)
        ConnectionStateMachine.State.READY -> Triple("Connected", StatusConnected, false)
        ConnectionStateMachine.State.DISCONNECTED -> Triple("Disconnected", StatusDisconnected, false)
        ConnectionStateMachine.State.WAITING_TO_RECONNECT -> Triple("Reconnecting soon…", SystemColors.Orange, true)
        ConnectionStateMachine.State.RECONNECTING -> Triple("Reconnecting…", StatusConnecting, true)
        ConnectionStateMachine.State.WAITING_FOR_PHONE -> Triple("Waiting for phone", SystemColors.Orange, true)
        ConnectionStateMachine.State.BLUETOOTH_OFF -> Triple("Bluetooth Off", StatusDisconnected, false)
        ConnectionStateMachine.State.FAILED -> Triple("Not Paired", StatusDisconnected, false)
    }

    val dotAlpha = if (isPulsing) {
        val transition = rememberInfiniteTransition(label = "pulse")
        val alpha by transition.animateFloat(
            initialValue = 0.3f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(800),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dotAlpha"
        )
        alpha
    } else {
        1f
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceCard, RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .alpha(dotAlpha)
                        .background(statusColor, CircleShape)
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.body1,
                    color = statusColor,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (usingAndroid)
                    if (smState == ConnectionStateMachine.State.READY) "iPhone connected, quiet" else "iPhone not connected"
                else if (activeCount > 0)
                    "$activeCount active notification${if (activeCount != 1) "s" else ""}"
                else
                    "No notifications",
                style = MaterialTheme.typography.caption3,
                color = MaterialTheme.colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ActionChip(
    smState: ConnectionStateMachine.State,
    onNavigateToPairing: () -> Unit,
    onReconnect: () -> Unit,
    onTurnOnBluetooth: () -> Unit,
    onUseAndroid: () -> Unit
) {
    when (smState) {
        ConnectionStateMachine.State.BLUETOOTH_OFF -> {
            Chip(
                onClick = onTurnOnBluetooth,
                label = { Text("Turn on Bluetooth") },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_bluetooth),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                colors = ChipDefaults.primaryChipColors(),
                modifier = Modifier.fillMaxWidth()
            )
        }
        ConnectionStateMachine.State.IDLE,
        ConnectionStateMachine.State.FAILED -> {
            // A phone paired before is reconnected directly; pairing is only for a first phone
            val context = LocalContext.current
            val paired = remember(smState) { BondManager(context).hasPairedPhone() }
            Chip(
                onClick = if (paired) onReconnect else onNavigateToPairing,
                label = { Text(if (paired) "Reconnect" else "Connect") },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_bluetooth),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                colors = ChipDefaults.primaryChipColors(),
                modifier = Modifier.fillMaxWidth()
            )
        }
        ConnectionStateMachine.State.READY -> {
            SwitchChip("Switch to Android", "iPhone goes quiet", onUseAndroid)
        }
        ConnectionStateMachine.State.DISCONNECTED,
        ConnectionStateMachine.State.WAITING_TO_RECONNECT,
        ConnectionStateMachine.State.WAITING_FOR_PHONE -> {
            Chip(
                onClick = onReconnect,
                label = { Text("Reconnect now") },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_bluetooth),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                colors = ChipDefaults.primaryChipColors(),
                modifier = Modifier.fillMaxWidth()
            )
        }
        else -> {
            Text(
                text = "One moment…",
                style = MaterialTheme.typography.caption2,
                color = MaterialTheme.colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
