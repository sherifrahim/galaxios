package com.watchbridge.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Switch
import androidx.wear.compose.material.SwitchDefaults
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.ToggleChip
import androidx.wear.compose.material.ToggleChipDefaults
import com.watchbridge.ui.theme.SystemColors

/** A white symbol on a round colored badge. */
@Composable
fun IconBadge(@DrawableRes icon: Int, color: Color) {
    Box(
        modifier = Modifier.size(30.dp).background(color, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(17.dp)
        )
    }
}

/** A list row that opens something. */
@Composable
fun NavigationRow(
    title: String,
    @DrawableRes icon: Int,
    color: Color,
    detail: String? = null,
    onClick: () -> Unit
) {
    Chip(
        onClick = onClick,
        label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        secondaryLabel = detail?.let {
            {
                Text(
                    it,
                    style = MaterialTheme.typography.caption1,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        icon = { IconBadge(icon, color) },
        colors = ChipDefaults.secondaryChipColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

/** A list row with a green switch. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    detail: String? = null,
    @DrawableRes icon: Int? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    ToggleChip(
        checked = checked,
        onCheckedChange = onCheckedChange,
        label = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        secondaryLabel = detail?.let {
            {
                Text(
                    it,
                    style = MaterialTheme.typography.caption3,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        appIcon = icon?.let {
            { Icon(painterResource(it), contentDescription = null, modifier = Modifier.size(20.dp)) }
        },
        toggleControl = {
            Switch(
                checked = checked,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = SystemColors.Green,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = Color(0xFF39393D)
                )
            )
        },
        // The same card on and off: only the switch shows the state
        colors = ToggleChipDefaults.toggleChipColors(
            checkedStartBackgroundColor = SystemColors.Card,
            checkedEndBackgroundColor = SystemColors.Card,
            uncheckedStartBackgroundColor = SystemColors.Card,
            uncheckedEndBackgroundColor = SystemColors.Card
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

/** One health value: colored symbol and name, then a large number with a small unit. */
@Composable
fun MetricCard(
    name: String,
    @DrawableRes icon: Int,
    color: Color,
    value: String,
    unit: String,
    detail: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SystemColors.Card, RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(icon), contentDescription = null, tint = color,
                modifier = Modifier.size(14.dp)
            )
            Text(
                name,
                style = MaterialTheme.typography.caption1,
                color = color,
                modifier = Modifier.padding(start = 5.dp)
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.title1)
            Text(
                unit,
                style = MaterialTheme.typography.caption1,
                color = MaterialTheme.colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
            )
        }
        detail?.let {
            Text(
                it,
                style = MaterialTheme.typography.caption3,
                color = MaterialTheme.colors.onSurfaceVariant
            )
        }
    }
}
