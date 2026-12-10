package com.watchbridge.ui.screens

import android.graphics.BitmapFactory
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.watchbridge.R
import com.watchbridge.phone.PhoneLink
import com.watchbridge.ui.components.NavigationRow
import com.watchbridge.ui.components.WatchBridgeScaffold
import com.watchbridge.ui.theme.SystemColors
import com.watchbridge.workout.Sport
import com.watchbridge.workout.Workout
import com.watchbridge.workout.WorkoutRecorder
import com.watchbridge.workout.WorkoutRecorder.Gps
import com.watchbridge.workout.WorkoutStore
import com.watchbridge.workout.formatDuration
import com.watchbridge.workout.formatPace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val Sport.color: Color
    get() = when (this) {
        Sport.RUN, Sport.TREADMILL -> SystemColors.Orange
        Sport.WALK, Sport.HIKE -> SystemColors.Green
        Sport.RIDE, Sport.SPIN -> SystemColors.Blue
        Sport.YOGA -> SystemColors.Indigo
        else -> SystemColors.Pink
    }

fun formatKm(metres: Double): String = "%.2f".format(metres / 1000)

/** Pace, or speed on a bike. */
fun Sport.rate(metresPerSecond: Double?): String = when {
    showsSpeed -> "%.1f".format((metresPerSecond ?: 0.0) * 3.6)
    else -> formatPace(metresPerSecond?.let { 1000 / it })
}

val Sport.rateUnit get() = if (showsSpeed) "km/h" else "/km"

@Composable
fun WorkoutListScreen(problem: String?, onStart: (Sport) -> Unit, onOpen: (Long) -> Unit) {
    val context = LocalContext.current
    val store = remember { WorkoutStore.get(context) }
    val revision by store.revision.collectAsState()
    val recent by produceState(emptyList<Workout>(), revision) {
        value = withContext(Dispatchers.IO) { store.ids().take(8).mapNotNull(store::load) }
    }
    val listState = rememberScalingLazyListState()
    WatchBridgeScaffold(listState = listState) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 28.dp, start = 10.dp, end = 10.dp, bottom = 48.dp),
            autoCentering = AutoCenteringParams()
        ) {
            item { Text("Workout", style = MaterialTheme.typography.title3) }
            problem?.let {
                item {
                    Text(
                        it, style = MaterialTheme.typography.caption2, color = SystemColors.Orange,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
            items(Sport.entries) { sport ->
                NavigationRow(sport.title, sport.icon, sport.color) { onStart(sport) }
            }
            if (recent.isNotEmpty()) {
                item {
                    Text(
                        "Recent", style = MaterialTheme.typography.caption1,
                        color = MaterialTheme.colors.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp)
                    )
                }
                items(recent) { workout ->
                    NavigationRow(
                        if (workout.distance > 100) "${formatKm(workout.distance.toDouble())} km"
                        else formatDuration(workout.active),
                        workout.sport.icon, workout.sport.color,
                        DateUtils.formatDateTime(
                            context, workout.start * 1000,
                            DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL or DateUtils.FORMAT_SHOW_TIME
                        )
                    ) { onOpen(workout.start) }
                }
            }
        }
    }
}

@Composable
fun ReadyScreen(
    live: WorkoutRecorder.Live, sport: Sport, needsPermission: Boolean, onStart: () -> Unit, onBack: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Text(sport.title, style = MaterialTheme.typography.title3)
        Text(
            when {
                live.gps == Gps.SEARCHING -> "Finding GPS…"
                live.gps == Gps.READY -> "GPS ready"
                needsPermission -> "Location or sensors aren't allowed"
                live.heartRate > 0 -> "${live.heartRate} BPM"
                else -> "Ready when you are"
            },
            style = MaterialTheme.typography.caption1,
            color = if (live.gps == Gps.READY) SystemColors.Green else MaterialTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onStart,
            colors = ButtonDefaults.buttonColors(backgroundColor = SystemColors.Green, contentColor = Color.Black),
            modifier = Modifier.size(86.dp)
        ) { Text("Start", style = MaterialTheme.typography.title3) }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onBack, colors = ButtonDefaults.secondaryButtonColors(), modifier = Modifier.size(36.dp)
        ) { Icon(painterResource(R.drawable.ic_close), "Back", Modifier.size(16.dp)) }
    }
}

@Composable
fun WorkoutSummaryScreen(id: Long, onDone: () -> Unit) {
    val context = LocalContext.current
    val store = remember { WorkoutStore.get(context) }
    val revision by store.revision.collectAsState()
    val max by PhoneLink.maxHeartRate.collectAsState()
    val workout by produceState<Workout?>(null, id) { value = withContext(Dispatchers.IO) { store.load(id) } }
    val map by produceState<ImageBitmap?>(null, id, revision) {
        value = withContext(Dispatchers.IO) {
            store.map(id)?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }
        }
    }
    val listState = rememberScalingLazyListState()
    WatchBridgeScaffold(listState = listState) {
        val done = workout ?: return@WatchBridgeScaffold
        val splits = remember(done) { done.splits() }
        val hasRoute = remember(done) { done.points.count { it.latitude != null } > 1 }
        val hasClimbs = remember(done) { done.points.mapNotNull { it.altitude }.distinct().size > 5 }
        val synced = remember(revision) { store.isSynced(id) }
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 28.dp, start = 10.dp, end = 10.dp, bottom = 48.dp),
            autoCentering = AutoCenteringParams()
        ) {
            item { Text(done.sport.title, style = MaterialTheme.typography.title3, color = done.sport.color) }
            if (hasRoute) {
                item {
                    val box = Modifier.fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(22.dp))
                        .background(SystemColors.Card)
                    val image = map
                    if (image != null) Image(image, "Map of the route", box, contentScale = ContentScale.Crop)
                    else Box(box) { RouteView(done.points, Modifier.fillMaxSize().padding(18.dp)) }
                }
            }
            item { Totals(done) }
            if (done.heartRates.size > 5) {
                item { ChartCard("Heart Rate") { HeartRateChart(done.points, max, it) } }
            }
            if (hasClimbs) item { ChartCard("Elevation") { ElevationChart(done.points, it) } }
            if (splits.isNotEmpty()) item { SplitsCard(splits, done.sport) }
            item {
                Text(
                    if (synced) "Saved on your iPhone" else "Goes to your iPhone when it's near",
                    style = MaterialTheme.typography.caption3, color = MaterialTheme.colors.onSurfaceVariant
                )
            }
            item {
                Button(
                    onClick = onDone, modifier = Modifier.size(48.dp), colors = ButtonDefaults.primaryButtonColors()
                ) { Icon(painterResource(R.drawable.ic_check), "Done", Modifier.size(22.dp)) }
            }
        }
    }
}

@Composable
private fun Totals(done: Workout) {
    Column(Modifier.fillMaxWidth().background(SystemColors.Card, RoundedCornerShape(22.dp)).padding(14.dp)) {
        SummaryRow("Time", formatDuration(done.active), WorkoutYellow)
        if (done.distance > 10) {
            SummaryRow("Distance", "${formatKm(done.distance.toDouble())} km", SystemColors.Teal)
            val speed = done.distance.toDouble() / done.active.coerceAtLeast(1)
            SummaryRow(
                if (done.sport.showsSpeed) "Avg Speed" else "Avg Pace",
                "${done.sport.rate(speed)} ${done.sport.rateUnit}", SystemColors.Blue
            )
        }
        if (done.ascent >= 1) SummaryRow("Climbed", "${done.ascent.toInt()} m", SystemColors.Green)
        done.averageHeartRate?.let { SummaryRow("Avg Heart Rate", "$it BPM", SystemColors.Pink) }
        if (done.calories >= 1) SummaryRow("Calories", "${done.calories.toInt()} kcal", SystemColors.Orange)
    }
}

@Composable
private fun SummaryRow(name: String, value: String, color: Color) {
    Column(Modifier.padding(vertical = 3.dp)) {
        Text(name, style = MaterialTheme.typography.caption1)
        Text(value, style = NumberStyle.copy(fontSize = 22.sp), color = color)
    }
}
