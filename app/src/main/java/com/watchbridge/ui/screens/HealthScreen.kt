package com.watchbridge.ui.screens

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.watchbridge.R
import com.watchbridge.health.HealthGattServer
import com.watchbridge.health.HealthRecorder
import com.watchbridge.health.HealthStore
import com.watchbridge.health.HealthType
import com.watchbridge.ui.components.MetricCard
import com.watchbridge.ui.components.NavigationRow
import com.watchbridge.ui.components.SwitchRow
import com.watchbridge.ui.components.WatchBridgeScaffold
import com.watchbridge.ui.theme.SystemColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

private data class HealthSummary(
    val steps: Long = 0,
    val distanceM: Double = 0.0,
    val bpm: Int? = null,
    val bpmAt: Long = 0,
    val waiting: Int = 0,
    val syncedAt: Long = 0
)

private fun summary(store: HealthStore): HealthSummary {
    val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
    val heart = store.latestHeartRate()
    return HealthSummary(
        steps = store.total(HealthType.STEPS, midnight).toLong(),
        distanceM = store.total(HealthType.DISTANCE, midnight),
        bpm = heart?.value?.toInt(),
        bpmAt = heart?.start ?: 0,
        waiting = store.waitingCount(),
        syncedAt = store.ackedAt
    )
}

private fun ago(seconds: Long): String =
    DateUtils.getRelativeTimeSpanString(
        seconds * 1000, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
    ).toString()

@Composable
fun HealthScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { HealthStore.get(context) }
    val revision by store.revision.collectAsState()
    val health by produceState(HealthSummary(), revision) {
        value = withContext(Dispatchers.IO) { summary(store) }
    }
    val problem by HealthRecorder.problem.collectAsState()
    var enabled by remember { mutableStateOf(HealthRecorder.isEnabled(context)) }

    fun backgroundGranted() =
        HealthRecorder.BACKGROUND_PERMISSION?.let { HealthRecorder.isGranted(context, it) } ?: true
    var inBackground by remember { mutableStateOf(backgroundGranted()) }

    fun setRecording(on: Boolean) {
        HealthRecorder.setEnabled(context, on)
        enabled = on
        HealthGattServer.instance?.monitor?.refreshRecording()
        scope.launch { HealthRecorder.apply(context.applicationContext) }
    }

    val backgroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        inBackground = backgroundGranted()
        if (enabled) setRecording(true)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            setRecording(true)
            // Android only lets an app ask for background access after the normal one
            if (!backgroundGranted()) backgroundLauncher.launch(HealthRecorder.BACKGROUND_PERMISSION!!)
        }
    }

    val listState = rememberScalingLazyListState()
    WatchBridgeScaffold(listState = listState) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 28.dp, start = 10.dp, end = 10.dp, bottom = 48.dp),
            autoCentering = AutoCenteringParams()
        ) {
            item { Text("Health", style = MaterialTheme.typography.title3) }

            if (enabled) {
                item {
                    MetricCard(
                        "Steps", R.drawable.ic_steps, SystemColors.Orange,
                        "%,d".format(health.steps), "today"
                    )
                }
                item {
                    MetricCard(
                        "Heart Rate", R.drawable.ic_health, SystemColors.Pink,
                        health.bpm?.toString() ?: "--", "BPM",
                        if (health.bpm != null) ago(health.bpmAt) else "Wear the watch to measure"
                    )
                }
                item {
                    MetricCard(
                        "Distance", R.drawable.ic_distance, SystemColors.Teal,
                        "%.2f".format(health.distanceM / 1000), "km"
                    )
                }
            }

            item {
                SwitchRow("Record health", enabled, "Steps, distance, heart rate and sleep") { on ->
                    val missing = HealthRecorder.PERMISSIONS
                        .filterNot { HealthRecorder.isGranted(context, it) }
                    when {
                        !on -> setRecording(false)
                        missing.isNotEmpty() -> permissionLauncher.launch(missing.toTypedArray())
                        else -> setRecording(true)
                    }
                }
            }
            if (enabled && !inBackground) {
                item {
                    NavigationRow(
                        "Allow all the time", R.drawable.ic_health, SystemColors.Blue,
                        "For heart rate in the background"
                    ) { backgroundLauncher.launch(HealthRecorder.BACKGROUND_PERMISSION!!) }
                }
            }
            item {
                Text(
                    text = problem ?: when {
                        !enabled -> "Stays on your watch until the Galaxios app on your iPhone collects it."
                        health.syncedAt == 0L -> "Not sent to an iPhone yet"
                        health.waiting > 0 -> "Last sent ${ago(health.syncedAt)}, ${health.waiting} waiting"
                        else -> "Up to date on your iPhone, ${ago(health.syncedAt)}"
                    },
                    style = MaterialTheme.typography.caption3,
                    color = if (problem != null) SystemColors.Orange else MaterialTheme.colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }
        }
    }
}
