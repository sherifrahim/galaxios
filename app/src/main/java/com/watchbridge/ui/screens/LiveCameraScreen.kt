package com.watchbridge.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.watchbridge.R
import com.watchbridge.phone.PhoneLink
import kotlinx.coroutines.delay

/** What the iPhone's camera sees, with a shutter: the camera is in the Galaxios app. */
@Composable
fun LiveCameraScreen() {
    val state by PhoneLink.camera.collectAsState()
    val connected by PhoneLink.connected.collectAsState()
    val preview by PhoneLink.preview.collectAsState()
    val haptics = LocalHapticFeedback.current
    var countdown by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        PhoneLink.openCamera()
        onDispose { PhoneLink.closeCamera() }
    }
    LaunchedEffect(countdown) {
        if (countdown == 0) return@LaunchedEffect
        delay(1000)
        if (countdown == 1) {
            PhoneLink.takePhoto()
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        countdown -= 1
    }

    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        val image = preview
        if (state == PhoneLink.Camera.ON && image != null) {
            Image(
                image.asImageBitmap(), "What the iPhone sees", Modifier.fillMaxSize(), contentScale = ContentScale.Crop
            )
            if (countdown > 0) Text("$countdown", style = NumberStyle.copy(fontSize = 70.sp))
        } else {
            Text(
                when {
                    !connected -> "Your iPhone is out of reach"
                    state == PhoneLink.Camera.TAP_PHONE -> "Tap the notification on your iPhone to open the camera"
                    state == PhoneLink.Camera.NOT_ALLOWED -> "Allow the camera for Galaxios in your iPhone's Settings"
                    else -> "Opening the camera on your iPhone…"
                },
                style = MaterialTheme.typography.caption1, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 34.dp)
            )
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            val on = state == PhoneLink.Camera.ON
            SmallButton(R.drawable.ic_timer, "Timer", on) { countdown = if (countdown > 0) 0 else 3 }
            Box(
                Modifier.size(54.dp).border(3.dp, Color.White, CircleShape).padding(6.dp).clip(CircleShape)
                    .background(if (on) Color.White else Color.Gray)
                    .clickable(enabled = on, onClickLabel = "Take photo") {
                        PhoneLink.takePhoto()
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
            )
            SmallButton(R.drawable.ic_swap, "Switch camera", on) { PhoneLink.flipCamera() }
        }
    }
}

@Composable
private fun SmallButton(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, modifier = Modifier.size(36.dp),
        colors = ButtonDefaults.buttonColors(
            backgroundColor = Color.Black.copy(alpha = 0.55f), contentColor = Color.White,
            disabledBackgroundColor = Color.Black.copy(alpha = 0.3f)
        )
    ) { Icon(painterResource(icon), label, Modifier.size(18.dp)) }
}
