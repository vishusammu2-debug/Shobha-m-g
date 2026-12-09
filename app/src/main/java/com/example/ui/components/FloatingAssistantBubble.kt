package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.LuminousSapphire
import com.example.ui.theme.RoyalMidnight
import com.example.ui.theme.RoyalSapphireBorder
import com.example.ui.theme.RoyalSapphireElevated
import kotlin.math.roundToInt

@Composable
fun FloatingAssistantBubbleOverlay(
    visible: Boolean,
    isListening: Boolean,
    onVoiceTrigger: () -> Unit,
    onQuickPromptSubmit: (String) -> Unit,
    onLaunchSystemBubble: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    var expanded by remember { mutableStateOf(false) }
    var quickText by remember { mutableStateOf("") }
    var isForegroundStarted by remember { mutableStateOf(true) }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        isForegroundStarted = true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        isForegroundStarted = false
    }

    // Battery optimization: run infinite pulse only when screen is active & listening
    val pulseScale = if (isForegroundStarted && isListening) {
        val pulseTransition = rememberInfiniteTransition(label = "bubble_pulse")
        val animated by pulseTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse_scale",
        )
        animated
    } else {
        1.0f
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val bubblePx = with(density) { 58.dp.toPx() }
        val maxXPx = (with(density) { maxWidth.toPx() } - bubblePx - 24f).coerceAtLeast(16f)
        val maxYPx = (with(density) { maxHeight.toPx() } - bubblePx - 180f).coerceAtLeast(80f)

        var offsetX by remember(maxXPx) { mutableFloatStateOf(maxXPx) }
        var offsetY by remember(maxYPx) { mutableFloatStateOf(maxYPx * 0.62f) }

        AnimatedVisibility(
            visible = expanded,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 92.dp),
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireElevated.copy(alpha = 0.97f)),
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .shadow(16.dp, RoundedCornerShape(22.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ChampagneGold)
                            Text(
                                text = "Aetheron Floating Bubble",
                                style = MaterialTheme.typography.titleMedium,
                                color = ChampagneGold,
                            )
                        }
                        IconButton(
                            onClick = { expanded = false },
                            modifier = Modifier.testTag("floating_bubble_close"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close floating bubble panel")
                        }
                    }

                    OutlinedTextField(
                        value = quickText,
                        onValueChange = { quickText = it },
                        label = { Text("Quick command") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val clean = quickText.trim()
                                    if (clean.isNotEmpty()) {
                                        onQuickPromptSubmit(clean)
                                        quickText = ""
                                        expanded = false
                                    }
                                },
                                modifier = Modifier.testTag("floating_bubble_send"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send quick command")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("floating_bubble_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                expanded = false
                                onVoiceTrigger()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("floating_bubble_voice"),
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            SpacerText("Voice")
                        }
                        OutlinedButton(
                            onClick = {
                                expanded = false
                                onLaunchSystemBubble()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("floating_bubble_system"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            SpacerText("Pop Out")
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .scale(pulseScale)
                .size(58.dp)
                .shadow(14.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(LuminousSapphire, RoyalMidnight)
                    )
                )
                .border(
                    width = 2.dp,
                    color = if (isListening) ChampagneGold else RoyalSapphireBorder,
                    shape = CircleShape,
                )
                .pointerInput(maxXPx, maxYPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(12f, maxXPx)
                        offsetY = (offsetY + dragAmount.y).coerceIn(48f, maxYPx)
                    }
                }
                .clickable { expanded = !expanded }
                .testTag("floating_assistant_bubble"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isListening) Icons.Filled.Mic else Icons.Filled.AutoAwesome,
                contentDescription = "Aetheron Floating Assistant Bubble",
                tint = ChampagneGold,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun SpacerText(label: String) {
    Text(
        text = " $label",
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
    )
}
