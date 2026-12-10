package com.watchbridge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.watchbridge.ui.components.WatchBridgeScaffold

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit
) {
    val listState = rememberScalingLazyListState()

    WatchBridgeScaffold(listState = listState, showTimeText = false) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 24.dp, start = 10.dp, end = 10.dp, bottom = 48.dp),
            autoCentering = AutoCenteringParams()
        ) {
            item {
                Text(
                    text = "Galaxios",
                    style = MaterialTheme.typography.title2,
                    textAlign = TextAlign.Center
                )
            }

            item {
                Text(
                    text = "Phone notifications\non your Galaxy Watch",
                    style = MaterialTheme.typography.body2,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Getting started",
                    style = MaterialTheme.typography.caption1,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            val steps = listOf(
                "1" to "Allow Bluetooth when asked",
                "2" to "Tap 'Connect', then 'Start Pairing', and pick Galaxios in your phone's Bluetooth settings",
                "3" to "Tap Pair on your phone",
                "4" to "Notifications then appear here"
            )

            for ((num, text) in steps) {
                item {
                    Chip(
                        onClick = { },
                        label = {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.caption2,
                                maxLines = 5
                            )
                        },
                        icon = {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(MaterialTheme.colors.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = num,
                                    style = MaterialTheme.typography.body1.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        },
                        colors = ChipDefaults.secondaryChipColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Chip(
                    onClick = { },
                    label = {
                        Text(
                            text = "Keep your phone's Bluetooth on and nearby for a stable connection",
                            style = MaterialTheme.typography.caption3,
                            color = MaterialTheme.colors.onSurfaceVariant,
                            maxLines = 5
                        )
                    },
                    colors = ChipDefaults.secondaryChipColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Spacer(Modifier.height(12.dp))
                Chip(
                    onClick = onComplete,
                    label = {
                        Text(
                            text = "Get Started",
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    colors = ChipDefaults.primaryChipColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
