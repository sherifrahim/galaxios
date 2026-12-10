package com.watchbridge.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.watchbridge.R
import com.watchbridge.phone.PhoneLink
import com.watchbridge.ui.theme.SystemColors
import com.watchbridge.workout.Sport
import com.watchbridge.workout.WorkoutRecorder
import com.watchbridge.workout.WorkoutRecorder.Gps
import com.watchbridge.workout.WorkoutRecorder.Phase
import com.watchbridge.workout.formatDuration
import com.watchbridge.workout.formatPace
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val WorkoutYellow = Color(0xFFFFD60A)

/** Digits of equal width, so running numbers don't jump. */
val NumberStyle = TextStyle(
    fontWeight = FontWeight.Medium, fontSize = 29.sp, fontFeatureSettings = "tnum", letterSpacing = (-0.5).sp
)

/** Controls, numbers, map: swipe between them, starting at the numbers. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiveWorkoutScreen(
    live: WorkoutRecorder.Live, onPause: () -> Unit, onResume: () -> Unit, onEnd: () -> Unit
) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    // The workout goes on with the screen off, but its clock needn't
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = SystemClock.elapsedRealtime()
                delay(250)
            }
        }
    }
    val pager = rememberPagerState(initialPage = 1) { if (live.gps != Gps.OFF) 3 else 2 }
    val scope = rememberCoroutineScope()
    var announced by remember { mutableIntStateOf(live.splits.size) }
    var banner by remember { mutableStateOf<WorkoutRecorder.Split?>(null) }
    LaunchedEffect(live.splits.size) {
        if (live.splits.size > announced) {
            announced = live.splits.size
            banner = live.splits.last()
            delay(6000)
            banner = null
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            fun showNumbers() = scope.launch { pager.animateScrollToPage(1) }
            when (page) {
                0 -> Controls(live, {
                    onPause()
                    showNumbers()
                }, {
                    onResume()
                    showNumbers()
                }, onEnd)
                1 -> Numbers(live, live.activeSeconds(now))
                else -> LiveMap(live)
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            repeat(pager.pageCount) { page ->
                val color = if (page == pager.currentPage) Color.White else Color(0xFF48484A)
                Box(Modifier.size(5.dp).background(color, CircleShape))
            }
        }
        banner?.let { SplitBanner(it, live.sport) }
    }
}

@Composable
private fun SplitBanner(split: WorkoutRecorder.Split, sport: Sport) {
    Column(
        Modifier.fillMaxSize().background(Color.Black),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Text("${split.number} km", style = MaterialTheme.typography.title3, color = sport.color)
        Text(
            if (sport.showsSpeed) "%.1f".format(3600.0 / split.seconds.coerceAtLeast(1))
            else formatPace(split.seconds.toDouble()),
            style = NumberStyle.copy(fontSize = 46.sp)
        )
        Text(
            if (sport.showsSpeed) "km/h" else "last kilometre",
            style = MaterialTheme.typography.caption1, color = MaterialTheme.colors.onSurfaceVariant
        )
    }
}

@Composable
private fun Numbers(live: WorkoutRecorder.Live, seconds: Int) {
    val paused = live.phase == Phase.PAUSED
    val max by PhoneLink.maxHeartRate.collectAsState()
    Column(
        Modifier.fillMaxSize().padding(start = 32.dp, end = 12.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(live.sport.icon), null, Modifier.size(15.dp), tint = live.sport.color)
            Text(
                when {
                    live.autoPaused -> "Auto-paused"
                    paused -> "Paused"
                    live.phase == Phase.ENDING -> "Saving…"
                    live.gps == Gps.SEARCHING -> "Finding GPS…"
                    else -> live.sport.title
                },
                style = MaterialTheme.typography.caption2,
                color = if (paused) WorkoutYellow else MaterialTheme.colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
        Text(
            formatDuration(seconds), style = NumberStyle.copy(fontSize = 38.sp),
            color = if (paused) WorkoutYellow.copy(alpha = 0.55f) else WorkoutYellow
        )
        if (live.sport.hasDistance) {
            LiveValue(formatKm(live.distance), "km")
            LiveValue(live.sport.rate(live.speed), live.sport.rateUnit)
        } else {
            LiveValue(live.calories.toInt().toString(), "kcal")
        }
        val zone = zoneOf(live.heartRate, max)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (live.heartRate > 0) live.heartRate.toString() else "--", style = NumberStyle)
            Icon(
                painterResource(R.drawable.ic_health), "BPM", Modifier.padding(start = 4.dp).size(17.dp),
                tint = if (live.heartRate > 0) ZoneColors[zone] else SystemColors.Gray
            )
            if (live.heartRate > 0) {
                Spacer(Modifier.width(6.dp))
                ZoneBar(zone)
            }
        }
    }
}

@Composable
private fun LiveValue(value: String, unit: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, style = NumberStyle)
        Text(
            unit, style = MaterialTheme.typography.caption1, color = MaterialTheme.colors.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 5.dp)
        )
    }
}

@Composable
private fun ZoneBar(zone: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        ZoneColors.forEachIndexed { index, color ->
            Box(
                Modifier.size(width = if (index == zone) 16.dp else 8.dp, height = 6.dp)
                    .background(if (index == zone) color else color.copy(alpha = 0.3f), CircleShape)
            )
        }
    }
}

@Composable
private fun Controls(live: WorkoutRecorder.Live, onPause: () -> Unit, onResume: () -> Unit, onEnd: () -> Unit) {
    Row(
        Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlButton("End", R.drawable.ic_close, SystemColors.Red, live.isRunning, onEnd)
        Spacer(Modifier.width(18.dp))
        if (live.phase == Phase.PAUSED) ControlButton("Resume", R.drawable.ic_play, SystemColors.Green, true, onResume)
        else ControlButton("Pause", R.drawable.ic_pause, WorkoutYellow, live.isRunning, onPause)
    }
}

@Composable
private fun ControlButton(label: String, icon: Int, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = onClick, enabled = enabled, modifier = Modifier.size(64.dp),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = color.copy(alpha = 0.25f), contentColor = color,
                disabledBackgroundColor = SystemColors.Card
            )
        ) { Icon(painterResource(icon), label, Modifier.size(30.dp)) }
        Text(label, style = MaterialTheme.typography.caption1, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun LiveMap(live: WorkoutRecorder.Live) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (live.route.isEmpty()) {
            Text(
                if (live.gps == Gps.READY) "Start moving to draw your route" else "Finding GPS…",
                style = MaterialTheme.typography.caption1, textAlign = TextAlign.Center,
                color = MaterialTheme.colors.onSurfaceVariant, modifier = Modifier.padding(40.dp)
            )
        } else {
            RouteView(live.route, Modifier.fillMaxSize().padding(36.dp), showPosition = true)
            Text(
                "${formatKm(live.distance)} km", style = MaterialTheme.typography.caption1,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
            )
        }
    }
}
