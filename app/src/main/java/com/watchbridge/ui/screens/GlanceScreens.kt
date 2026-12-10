package com.watchbridge.ui.screens

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.watchbridge.R
import com.watchbridge.phone.Agenda
import com.watchbridge.phone.PhoneLink
import com.watchbridge.phone.Weather
import com.watchbridge.ui.components.WatchBridgeScaffold
import com.watchbridge.ui.theme.SystemColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private fun seconds() = System.currentTimeMillis() / 1000

fun timeOfDay(context: Context, seconds: Long): String =
    DateFormat.getTimeFormat(context).format(java.util.Date(seconds * 1000))

private fun dayName(seconds: Long): String = if (DateUtils.isToday(seconds * 1000)) "Today" else
    Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()).dayOfWeek
        .getDisplayName(TextStyle.SHORT, Locale.getDefault())

@Composable
private fun GlanceList(first: Int = 1, content: ScalingLazyListScope.() -> Unit) {
    val listState = rememberScalingLazyListState(initialCenterItemIndex = first)
    WatchBridgeScaffold(listState = listState) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 28.dp, start = 10.dp, end = 10.dp, bottom = 48.dp),
            autoCentering = AutoCenteringParams(itemIndex = first),
            content = content
        )
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(SystemColors.Card, RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) { content() }
}

@Composable
private fun Hint(text: String) {
    Text(
        text, style = MaterialTheme.typography.caption2, color = MaterialTheme.colors.onSurfaceVariant,
        textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
fun WeatherScreen() {
    val weather by PhoneLink.weather.collectAsState()
    val connected by PhoneLink.connected.collectAsState()
    val time = seconds()
    // The iPhone app answers with a fresh forecast, if it can
    LaunchedEffect(connected) {
        if (connected && weather?.let { time - it.at > 1800 } != false) PhoneLink.refreshWeather()
    }
    // The temperature in the middle, not the hours below it
    GlanceList(first = 0) {
        val now = weather
        if (now == null) {
            item { Text("Weather", style = MaterialTheme.typography.title3) }
            item { Hint("Turn on Weather in the Galaxios app on your iPhone, under Watch.") }
        } else {
            item { CurrentWeather(now, time) }
            val hours = now.hours.filter { it.time > time }.take(8)
            if (hours.isNotEmpty()) {
                item {
                    Card {
                        hours.chunked(4).forEachIndexed { index, row ->
                            Row(
                                Modifier.fillMaxWidth().padding(top = if (index > 0) 8.dp else 0.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) { row.forEach { HourColumn(it) } }
                        }
                    }
                }
            }
            item { Card { now.days.forEach { DayRow(it) } } }
            item {
                Hint(
                    "Updated " + DateUtils.getRelativeTimeSpanString(
                        now.at * 1000, time * 1000, DateUtils.MINUTE_IN_MILLIS
                    ) + "\nWeather data by Open-Meteo.com"
                )
            }
        }
    }
}

@Composable
private fun CurrentWeather(weather: Weather, time: Long) {
    val (temperature, condition) = weather.now(time)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            weather.place, style = MaterialTheme.typography.caption1, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 30.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(condition.icon), null, Modifier.size(36.dp))
            Text("$temperature°", style = NumberStyle.copy(fontSize = 46.sp), modifier = Modifier.padding(start = 6.dp))
        }
        Text(condition.title, style = MaterialTheme.typography.caption1)
        Text(
            "H:${weather.high}°  L:${weather.low}°  Feels ${weather.feelsLike}°",
            style = MaterialTheme.typography.caption2, color = MaterialTheme.colors.onSurfaceVariant
        )
    }
}

@Composable
private fun HourColumn(hour: Weather.Hour) {
    val context = LocalContext.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            DateFormat.format(if (DateFormat.is24HourFormat(context)) "HH" else "h a", hour.time * 1000).toString(),
            style = MaterialTheme.typography.caption3, color = MaterialTheme.colors.onSurfaceVariant
        )
        Image(painterResource(hour.condition.icon), hour.condition.title, Modifier.size(20.dp))
        Text("${hour.temperature}°", style = MaterialTheme.typography.caption1)
    }
}

@Composable
private fun DayRow(day: Weather.Day) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(dayName(day.time), style = MaterialTheme.typography.caption1, modifier = Modifier.weight(1f))
        Image(painterResource(day.condition.icon), day.condition.title, Modifier.size(20.dp))
        Text(
            "${day.low}°", style = MaterialTheme.typography.caption1, textAlign = TextAlign.End,
            color = MaterialTheme.colors.onSurfaceVariant, modifier = Modifier.width(38.dp)
        )
        Text(
            "${day.high}°", style = MaterialTheme.typography.caption1, textAlign = TextAlign.End,
            modifier = Modifier.width(38.dp)
        )
    }
}

@Composable
fun CalendarScreen() {
    val agenda by PhoneLink.agenda.collectAsState()
    val context = LocalContext.current
    val time = seconds()
    GlanceList {
        item { Text("Up Next", style = MaterialTheme.typography.title3) }
        val shown = agenda
        if (shown == null) {
            item { Hint("Turn on Calendar and Reminders in the Galaxios app on your iPhone, under Watch.") }
            return@GlanceList
        }
        val events = shown.upcoming(time)
        if (events.isEmpty() && shown.reminders.isEmpty()) item { Hint("Nothing coming up") }
        items(events) { EventRow(it, context) }
        if (shown.reminders.isNotEmpty()) {
            item {
                Text(
                    "Reminders", style = MaterialTheme.typography.caption1,
                    color = MaterialTheme.colors.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(shown.reminders, key = { it.id }) { ReminderRow(it, context) }
        }
    }
}

@Composable
private fun EventRow(event: Agenda.Event, context: Context) {
    Row(
        Modifier.fillMaxWidth().background(SystemColors.Card, RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(4.dp).height(38.dp).background(Color(event.color), RoundedCornerShape(2.dp)))
        Column(Modifier.padding(start = 8.dp)) {
            Text(event.title, style = MaterialTheme.typography.body2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(
                    dayName(event.start) + if (event.allDay) "" else " " + timeOfDay(context, event.start), event.place
                ).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.caption2, color = MaterialTheme.colors.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReminderRow(reminder: Agenda.Reminder, context: Context) {
    val connected by PhoneLink.connected.collectAsState()
    Row(
        Modifier.fillMaxWidth().background(SystemColors.Card, RoundedCornerShape(22.dp))
            .padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = { PhoneLink.completeReminder(reminder.id) }, enabled = connected,
            modifier = Modifier.size(34.dp),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = Color(reminder.color).copy(alpha = 0.25f), contentColor = Color(reminder.color)
            )
        ) { Icon(painterResource(R.drawable.ic_check), "Complete", Modifier.size(18.dp)) }
        Column(Modifier.padding(start = 8.dp)) {
            Text(reminder.title, style = MaterialTheme.typography.body2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            reminder.due?.let { due ->
                Text(
                    dayName(due) + " " + timeOfDay(context, due), style = MaterialTheme.typography.caption2,
                    color = if (due < seconds()) SystemColors.Red else MaterialTheme.colors.onSurfaceVariant
                )
            }
        }
    }
}
