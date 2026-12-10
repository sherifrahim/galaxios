package com.watchbridge.tile

import android.content.Context
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.ChipColors
import androidx.wear.protolayout.material.CompactChip
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.PrimaryLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.watchbridge.phone.Condition
import com.watchbridge.phone.PhoneLink
import com.watchbridge.ui.FindPhoneActivity
import com.watchbridge.ui.GlanceActivity
import com.watchbridge.ui.screens.timeOfDay

/** The weather and the next event from the iPhone, and a button to find it. */
class TodayTileService : TileService() {

    companion object {
        private const val RESOURCES_VERSION = "1"
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val BLUE = 0xFF0A84FF.toInt()
        private const val GRAY = 0xFFAEAEB2.toInt()

        fun requestUpdate(context: Context) {
            getUpdater(context).requestUpdate(TodayTileService::class.java)
        }
    }

    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest
    ): ListenableFuture<TileBuilders.Tile> {
        val now = System.currentTimeMillis() / 1000
        val content = LayoutElementBuilders.Column.Builder()
        val weather = PhoneLink.weather.value?.takeUnless { it.isOld(now) }
        if (weather != null) {
            val (temperature, condition) = weather.now(now)
            content.addContent(
                LayoutElementBuilders.Row.Builder()
                    .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                    .setModifiers(clickable("weather", GlanceActivity::class.java.name, calendar = false))
                    .addContent(
                        LayoutElementBuilders.Image.Builder().setResourceId(condition.name)
                            .setWidth(dp(30f)).setHeight(dp(30f)).build()
                    )
                    .addContent(LayoutElementBuilders.Spacer.Builder().setWidth(dp(6f)).build())
                    .addContent(text("$temperature°", Typography.TYPOGRAPHY_DISPLAY3, WHITE))
                    .build()
            )
        }
        val agenda = PhoneLink.agenda.value
        val next = agenda?.next(now)
        val (title, detail) = when {
            next != null -> next.title to timeOfDay(this, next.start)
            agenda != null -> "No upcoming events" to ""
            weather != null -> weather.now(now).second.title to "H:${weather.high}° L:${weather.low}°"
            else -> "Nothing here yet" to "Turn on Weather and Calendar in Galaxios on your iPhone"
        }
        content.addContent(
            LayoutElementBuilders.Column.Builder()
                .setModifiers(clickable("calendar", GlanceActivity::class.java.name, calendar = agenda != null))
                .addContent(text(title, Typography.TYPOGRAPHY_BODY1, WHITE))
                .addContent(text(detail, Typography.TYPOGRAPHY_CAPTION2, GRAY, lines = 2))
                .build()
        )

        val device = requestParams.deviceConfiguration
        val layout = PrimaryLayout.Builder(device)
            .setResponsiveContentInsetEnabled(true)
            .setPrimaryLabelTextContent(text(weather?.place ?: "Today", Typography.TYPOGRAPHY_CAPTION1, GRAY))
            .setContent(content.build())
            .setPrimaryChipContent(
                CompactChip.Builder(this, "Find iPhone", click("find", FindPhoneActivity::class.java.name), device)
                    .setChipColors(ChipColors(argb(BLUE), argb(WHITE))).build()
            )
            .build()
        return done(
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RESOURCES_VERSION)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
                .setFreshnessIntervalMillis(15 * 60_000)
                .build()
        )
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> = done(
        ResourceBuilders.Resources.Builder().setVersion(RESOURCES_VERSION).apply {
            Condition.entries.forEach {
                addIdToImageMapping(
                    it.name,
                    ResourceBuilders.ImageResource.Builder().setAndroidResourceByResId(
                        ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(it.icon).build()
                    ).build()
                )
            }
        }.build()
    )

    private fun text(value: String, typography: Int, color: Int, lines: Int = 1) =
        Text.Builder(this, value).setTypography(typography).setColor(argb(color)).setMaxLines(lines).build()

    private fun clickable(id: String, activity: String, calendar: Boolean) =
        ModifiersBuilders.Modifiers.Builder().setClickable(click(id, activity, calendar)).build()

    private fun click(id: String, activity: String, calendar: Boolean = false) =
        ModifiersBuilders.Clickable.Builder().setId(id).setOnClick(
            ActionBuilders.LaunchAction.Builder().setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder().setPackageName(packageName).setClassName(activity)
                    .addKeyToExtraMapping(GlanceActivity.EXTRA_CALENDAR, ActionBuilders.booleanExtra(calendar))
                    .build()
            ).build()
        ).build()

    private fun <T> done(value: T): ListenableFuture<T> = CallbackToFutureAdapter.getFuture { completer ->
        completer.set(value)
        "done"
    }
}
