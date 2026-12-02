package com.stepan.boostr.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stepan.boostr.data.BoostrState
import com.stepan.boostr.data.BoostrStore
import com.stepan.boostr.data.EngineStatusStore
import com.stepan.boostr.data.engineSummary
import com.stepan.boostr.data.MAX_BOOST_DB
import com.stepan.boostr.data.fmtDb

@Composable
fun HomeScreen(state: BoostrState, onOpenEq: () -> Unit, onOpenSettings: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val dim = if (state.enabled) 1f else 0.45f
    val status by EngineStatusStore.status.collectAsState()
    val attached = status.attachedTo.isNotEmpty()
    val device = status.device
    val autoPreset = state.autoPresetFor(device.key, device.name)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Hlavička s logem
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.GraphicEq, null, tint = BColors.OnAccent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                "Boostr",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Display,
                color = BColors.Text,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = BColors.Soft)
            }
        }

        PowerButton(
            on = state.enabled,
            hint = if (state.enabled) engineSummary(state, status) else "Tap to turn Boostr on",
            hintColor = if (state.enabled && attached) accent else BColors.Muted,
            onToggle = { BoostrStore.toggle() },
        )

        if (state.enabled && !attached && status.error == null) {
            WarningBox("Music already playing? Pause and play it again in Spotify so Boostr can hook in.")
        }

        // Výstupní zařízení
        BCard(Modifier.alpha(dim)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (device.isHeadphones) Icons.Rounded.Headphones else Icons.Rounded.Speaker,
                        null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(device.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = BColors.Text, maxLines = 1)
                    Text(device.kind, fontSize = 12.5.sp, color = BColors.Muted)
                }
                if (autoPreset != null) BBadge("Auto · $autoPreset", accent.copy(alpha = 0.18f), accent)
            }
        }

        // Volume Boost
        BCard(Modifier.alpha(dim)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = BColors.Text, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Volume Boost", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = BColors.Text, modifier = Modifier.weight(1f))
                Text(
                    "${fmtDb(state.boostDb)} dB",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = Display,
                    color = accent,
                )
            }
            GlowSlider(
                value = state.boostDb,
                onValueChange = { BoostrStore.setBoost(it) },
                range = 0f..MAX_BOOST_DB,
                step = 0.5f,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("0 dB", "+6", "+12 dB").forEach { Text(it, fontSize = 11.sp, color = BColors.Muted) }
            }
            if (state.boostDb >= 9f) {
                WarningBox("High boost. Take listening breaks to protect your hearing.")
            }
        }

        // Aktivní preset
        BCard(Modifier.alpha(dim)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Active preset", fontSize = 12.sp, color = BColors.Muted)
                    Text(state.presetLabel, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = Display, color = BColors.Text)
                }
                TextButton(onClick = onOpenEq) {
                    Text("Edit EQ", color = accent, fontWeight = FontWeight.SemiBold)
                }
            }
            EqCurve(state.bands, Modifier.fillMaxWidth().height(52.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.allPresets.forEach { p ->
                    PillChip(p.name, selected = p.name == state.activePreset) { BoostrStore.applyPreset(p) }
                }
            }
        }
    }
}

@Composable
private fun PowerButton(on: Boolean, hint: String, hintColor: Color, onToggle: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val ring by animateColorAsState(if (on) accent else BColors.Outline, label = "ring")
    val iconColor by animateColorAsState(if (on) accent else BColors.Muted, label = "icon")
    val glow by animateFloatAsState(if (on) 1f else 0f, label = "glow")

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(168.dp)
                .drawBehind {
                    if (glow > 0f) {
                        val r = size.minDimension * 0.62f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(accent.copy(alpha = 0.45f * glow), Color.Transparent),
                                center = center,
                                radius = r,
                            ),
                            radius = r,
                        )
                    }
                    drawCircle(
                        color = BColors.Track,
                        radius = size.minDimension / 2 - 1.dp.toPx(),
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                        ),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .clip(CircleShape)
                    .background(BColors.PowerBg)
                    .border(2.dp, ring, CircleShape)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PowerSettingsNew,
                    contentDescription = "Toggle all effects",
                    tint = iconColor,
                    modifier = Modifier.size(52.dp),
                )
            }
        }
        Text(
            if (on) "Effects on" else "Effects off",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Display,
            color = iconColor,
        )
        Text(
            hint,
            fontSize = 13.sp,
            color = hintColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}
