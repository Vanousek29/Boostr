package com.stepan.boostr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stepan.boostr.data.BoostrState
import com.stepan.boostr.data.BoostrStore
import com.stepan.boostr.data.EffectId
import com.stepan.boostr.data.EffectState
import com.stepan.boostr.data.fmtEffect

private fun effectIcon(id: EffectId): ImageVector = when (id) {
    EffectId.BASS -> Icons.Rounded.MusicNote
    EffectId.LOUDNESS -> Icons.AutoMirrored.Rounded.VolumeUp
    EffectId.LIMITER -> Icons.Rounded.Compress
    EffectId.VIRTUALIZER -> Icons.Rounded.SurroundSound
}

@Composable
fun EffectsScreen(state: BoostrState) {
    val expanded = remember { mutableStateMapOf(EffectId.BASS to true, EffectId.LIMITER to true) }
    val active = state.effects.count { it.value.enabled }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader("Effects") {
            Text("$active active", fontSize = 13.sp, color = BColors.Muted, modifier = Modifier.padding(end = 8.dp))
        }
        Text(
            "Effects run after the equalizer, in this order.",
            fontSize = 13.sp,
            color = BColors.Muted,
            modifier = Modifier.padding(start = 4.dp),
        )
        EffectId.entries.forEach { id ->
            EffectCard(
                id = id,
                effect = state.effects.getValue(id),
                expanded = expanded[id] == true,
                onToggleExpand = { expanded[id] = expanded[id] != true },
            )
        }
    }
}

@Composable
private fun EffectCard(id: EffectId, effect: EffectState, expanded: Boolean, onToggleExpand: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    BCard {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggleExpand),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (effect.enabled) accent.copy(alpha = 0.18f) else BColors.Chip),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    effectIcon(id),
                    null,
                    tint = if (effect.enabled) accent else BColors.Muted,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(id.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = BColors.Text)
                Text(
                    if (effect.enabled) "${id.param} ${fmtEffect(id, effect.value)}" else "Off · ${id.desc}",
                    fontSize = 12.5.sp,
                    color = BColors.Muted,
                )
            }
            BSwitch(effect.enabled) { BoostrStore.setEffectEnabled(id, it) }
            Icon(
                if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = BColors.Muted,
                modifier = Modifier.padding(start = 4.dp),
            )
        }

        if (expanded) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(id.param, fontSize = 13.sp, color = BColors.Muted)
                Text(fmtEffect(id, effect.value), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = accent)
            }
            GlowSlider(
                value = effect.value,
                onValueChange = { BoostrStore.setEffectValue(id, it) },
                range = id.min..id.max,
                step = id.step,
                enabled = effect.enabled,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmtEffect(id, id.min), fontSize = 11.sp, color = BColors.Muted)
                Text(fmtEffect(id, id.max), fontSize = 11.sp, color = BColors.Muted)
            }
            if (id == EffectId.LIMITER) {
                Text(
                    "Keep it on whenever Volume Boost is above 0 dB.",
                    fontSize = 12.sp,
                    color = BColors.Muted,
                )
            }
        }
    }
}
