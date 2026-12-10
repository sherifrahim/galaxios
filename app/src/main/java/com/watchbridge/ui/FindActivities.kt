package com.watchbridge.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.watchbridge.R
import com.watchbridge.phone.PhoneLink
import com.watchbridge.phone.WatchRinger
import com.watchbridge.ui.theme.SystemColors
import com.watchbridge.ui.theme.WatchBridgeTheme

/** On the watch's screen while it rings for Find My Watch. */
class FindWatchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            WatchBridgeTheme {
                val ringing by WatchRinger.ringing.collectAsState()
                LaunchedEffect(ringing) { if (!ringing) finish() }
                BigButton(
                    "Here I am", "Your iPhone is looking for this watch",
                    R.drawable.ic_check, "Stop", SystemColors.Green
                ) { WatchRinger.stop(this) }
            }
        }
    }
}

/** Plays a sound on the iPhone, like the button in the Apple Watch's Control Centre. */
class FindPhoneActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WatchBridgeTheme {
                val connected by PhoneLink.connected.collectAsState()
                val ringing by PhoneLink.phoneRinging.collectAsState()
                BigButton(
                    "Find iPhone",
                    when {
                        !connected -> "Your iPhone is out of reach, or Galaxios isn't running on it"
                        ringing -> "Playing a sound on your iPhone"
                        else -> "Plays a loud sound, also when it's silent"
                    },
                    if (ringing) R.drawable.ic_close else R.drawable.ic_phone,
                    if (ringing) "Stop" else "Play Sound",
                    if (ringing) SystemColors.Red else SystemColors.Green,
                    enabled = connected
                ) { PhoneLink.findPhone(!ringing) }
            }
        }
    }
}

@Composable
private fun BigButton(
    title: String, detail: String, @DrawableRes icon: Int, label: String, color: Color,
    enabled: Boolean = true, onClick: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Text(title, style = MaterialTheme.typography.title3)
        Text(
            detail, style = MaterialTheme.typography.caption2, textAlign = TextAlign.Center,
            color = MaterialTheme.colors.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onClick, enabled = enabled, modifier = Modifier.size(80.dp),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = color, disabledBackgroundColor = SystemColors.Card
            )
        ) { Icon(painterResource(icon), label, Modifier.size(36.dp)) }
        Text(label, style = MaterialTheme.typography.caption1, modifier = Modifier.padding(top = 6.dp))
    }
}
