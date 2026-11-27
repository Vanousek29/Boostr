package com.stepan.boostr.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stepan.boostr.data.BoostrState
import com.stepan.boostr.data.BoostrStore
import com.stepan.boostr.data.EQ_FREQS
import com.stepan.boostr.data.EffectId
import com.stepan.boostr.data.fmtBand
import com.stepan.boostr.data.fmtDb

@Composable
fun EqualizerScreen(state: BoostrState) {
    val accent = MaterialTheme.colorScheme.primary
    var showSave by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader("Equalizer") {
            BBadge(state.presetLabel, accent.copy(alpha = 0.18f), BColors.Thumb)
        }

        // Graf odezvy
        BCard {
            Box(Modifier.fillMaxWidth().height(140.dp)) {
                Canvas(Modifier.matchParentSize().padding(start = 28.dp)) {
                    val pad = 5.dp.toPx()
                    listOf(pad, size.height / 2, size.height - pad).forEach { y ->
                        drawLine(BColors.Track, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                    }
                }
                EqCurve(
                    bands = state.bands,
                    modifier = Modifier.matchParentSize().padding(start = 28.dp),
                    showZero = false,
                )
                Text("+12", fontSize = 10.sp, color = BColors.Muted, modifier = Modifier.align(Alignment.TopStart))
                Text("0", fontSize = 10.sp, color = BColors.Muted, modifier = Modifier.align(Alignment.CenterStart))
                Text("-12", fontSize = 10.sp, color = BColors.Muted, modifier = Modifier.align(Alignment.BottomStart))
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("20 Hz", "200", "2k", "20 kHz").forEach { Text(it, fontSize = 10.sp, color = BColors.Muted) }
            }
        }

        // 10 pásem
        BCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                state.bands.forEachIndexed { i, v ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            fmtBand(v),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (v != 0f) accent else BColors.Muted,
                        )
                        BandSlider(
                            value = v,
                            onValueChange = { BoostrStore.setBand(i, it) },
                            modifier = Modifier.height(190.dp),
                        )
                        Text(EQ_FREQS[i], fontSize = 11.sp, color = BColors.Muted)
                    }
                }
            }
        }

        // Preamp + headroom
        BCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Preamp", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = BColors.Text, modifier = Modifier.weight(1f))
                Text("${fmtDb(state.preampDb)} dB", fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = Display, color = accent)
            }
            GlowSlider(
                value = state.preampDb,
                onValueChange = { BoostrStore.setPreamp(it) },
                range = -12f..6f,
                step = 0.5f,
            )
            Text(headroomText(state), fontSize = 12.sp, color = BColors.Muted)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { BoostrStore.resetEq() }, modifier = Modifier.weight(1f).height(48.dp)) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp), tint = BColors.Soft)
                Spacer(Modifier.width(6.dp))
                Text("Reset", color = BColors.Soft)
            }
            Button(
                onClick = { showSave = true },
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = BColors.OnAccent),
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save as preset", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (showSave) {
        NameDialog(
            title = "Save preset",
            initial = "",
            confirmLabel = "Save",
            onDismiss = { showSave = false },
            onConfirm = { name ->
                BoostrStore.saveCurrentAsPreset(name).also { ok -> if (ok) showSave = false }
            },
        )
    }
}

/** Celkové zesílení nejhlasitějšího pásma = preamp + boost + nejvyšší kladné pásmo. */
private fun headroomText(s: BoostrState): String {
    val peak = s.preampDb + s.boostDb + (s.bands.maxOrNull() ?: 0f).coerceAtLeast(0f)
    val limiterOn = s.effects[EffectId.LIMITER]?.enabled == true
    return when {
        peak <= 0f -> "Headroom OK · no clipping"
        limiterOn -> "Peak gain ${fmtDb(peak)} dB · the limiter catches the rest"
        else -> "Peak gain ${fmtDb(peak)} dB · may distort, turn on the Limiter"
    }
}
