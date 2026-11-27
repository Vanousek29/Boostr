package com.stepan.boostr.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stepan.boostr.BuildConfig
import com.stepan.boostr.data.BoostrState
import com.stepan.boostr.data.BoostrStore
import com.stepan.boostr.data.ProcessingMode
import com.stepan.boostr.data.ThemeMode

private const val SPOTIFY_PACKAGE = "com.spotify.music"

@Composable
fun SettingsScreen(state: BoostrState, onBack: () -> Unit) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BColors.Bg)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(
            title = "Settings",
            leading = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = BColors.Text)
                }
            },
        )

        SectionLabel("Processing mode")
        ModeCard(
            selected = state.mode == ProcessingMode.MUSIC_APPS,
            title = "Spotify & music apps",
            desc = "Attaches to music players that broadcast their audio session. Most reliable.",
            badge = "Recommended",
            warn = false,
            onClick = { BoostrStore.setMode(ProcessingMode.MUSIC_APPS) },
        )
        ModeCard(
            selected = state.mode == ProcessingMode.GLOBAL,
            title = "Global",
            desc = "Applies to all system audio. May not work with every app or device.",
            badge = "Experimental",
            warn = true,
            onClick = { BoostrStore.setMode(ProcessingMode.GLOBAL) },
        )

        SectionLabel("Controls")
        BCard {
            SettingRow("Persistent notification", "Always on · Android needs it to keep effects running in the background") {
                BSwitch(checked = true, enabled = false) {}
            }
            HorizontalDivider(color = BColors.Border)
            SettingRow("Quick Settings tile", "Toggle effects from the notification shade") {
                OutlinedButton(onClick = {}, enabled = false) { Text("Add tile") }
            }
        }

        SectionLabel("Appearance")
        BCard {
            Text("Theme", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = BColors.Text)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { t ->
                    PillChip(
                        label = t.name.lowercase().replaceFirstChar { it.uppercase() },
                        selected = t == state.theme,
                    ) { BoostrStore.setTheme(t) }
                }
            }
            Text("Accent color", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = BColors.Text)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ACCENTS.forEach { (name, argb) ->
                    val selected = argb == state.accent
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(if (selected) 3.dp else 0.dp, if (selected) BColors.Thumb else Color.Transparent, CircleShape)
                            .clickable { BoostrStore.setAccent(argb) }
                            .semantics { contentDescription = name },
                    )
                }
            }
        }

        SectionLabel("About")
        BCard {
            AboutRow("Boostr", "Version ${BuildConfig.VERSION_NAME}")
            AboutRow("Spotify setup guide", "Spotify → Settings → Apps → Device Broadcast Status") {
                val intent = context.packageManager.getLaunchIntentForPackage(SPOTIFY_PACKAGE)
                if (intent != null) context.startActivity(intent)
                else Toast.makeText(context, "Spotify is not installed", Toast.LENGTH_SHORT).show()
            }
            AboutRow("Open-source licenses", null)
            AboutRow("Privacy policy", "Nothing leaves your phone")
        }
    }
}

@Composable
private fun ModeCard(
    selected: Boolean,
    title: String,
    desc: String,
    badge: String,
    warn: Boolean,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    BCard(borderColor = if (selected) accent else BColors.Border, onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(selectedColor = accent, unselectedColor = BColors.Muted),
                modifier = Modifier.padding(top = 2.dp, end = 12.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = BColors.Text)
                    if (warn) BBadge(badge, BColors.WarnBg, BColors.Warn)
                    else BBadge(badge, accent.copy(alpha = 0.18f), accent)
                }
                Text(desc, fontSize = 12.5.sp, color = BColors.Muted, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = BColors.Text)
            Text(subtitle, fontSize = 12.5.sp, color = BColors.Muted, lineHeight = 17.sp)
        }
        trailing()
    }
}

@Composable
private fun AboutRow(title: String, subtitle: String?, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = BColors.Text)
            if (subtitle != null) Text(subtitle, fontSize = 12.5.sp, color = BColors.Muted)
        }
        if (onClick != null) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = BColors.Muted)
        }
    }
}
