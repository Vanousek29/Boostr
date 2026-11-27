package com.stepan.boostr.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stepan.boostr.data.EngineStatusStore

const val SPOTIFY_PACKAGE = "com.spotify.music"

/** Dvoustránkový úvod: co Boostr umí → jak zapnout Spotify. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = page == 1) { page = 0 }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BColors.Bg)
            .systemBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDone) {
                Text(if (page == 0) "Skip" else "Later", color = BColors.Muted)
            }
        }
        if (page == 0) WelcomePage(onNext = { page = 1 }) else SpotifyPage(onDone = onDone)
    }
}

@Composable
private fun ColumnScope.WelcomePage(onNext: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.GraphicEq, null, tint = BColors.OnAccent, modifier = Modifier.size(44.dp))
        }
        Text(
            buildAnnotatedString {
                append("Make every track\n")
                withStyle(SpanStyle(color = accent)) { append("hit harder.") }
            },
            fontSize = 34.sp,
            lineHeight = 40.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Display,
            color = BColors.Text,
        )
        Text(
            "A clean equalizer and volume booster for Spotify and your music apps.",
            fontSize = 16.sp,
            color = BColors.Muted,
            lineHeight = 22.sp,
        )
        Feature(Icons.Rounded.Tune, "10-band equalizer with live response curve")
        Feature(Icons.AutoMirrored.Rounded.VolumeUp, "Volume boost up to +12 dB, with a limiter")
        Feature(Icons.Rounded.Headphones, "Presets that switch with your headphones")
    }
    Button(
        onClick = onNext,
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(bottom = 0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = BColors.OnAccent),
    ) { Text("Get started", fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun Feature(icon: ImageVector, text: String) {
    val accent = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(14.dp))
        Text(text, fontSize = 15.sp, color = BColors.Text)
    }
}

@Composable
private fun ColumnScope.SpotifyPage(onDone: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    val status by EngineStatusStore.status.collectAsState()
    val connected = status.attachedTo.isNotEmpty()

    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Text("One switch in Spotify", fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Display, color = BColors.Text)
        Text(
            "Boostr hooks into Spotify's audio when playback starts. If it doesn't connect, turn on Device Broadcast Status.",
            fontSize = 15.sp,
            color = BColors.Muted,
            lineHeight = 21.sp,
        )
        Step(1, "Open Spotify and tap your profile → Settings and privacy")
        Step(2, "Go to Apps (older versions: Playback)")
        Step(3, "Turn on Device Broadcast Status")
        Step(4, "Play a song. If it was already playing, pause and play again.")

        BCard(borderColor = if (connected) accent else BColors.Border) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (connected) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = accent, modifier = Modifier.size(22.dp))
                } else {
                    CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    if (connected) "Connected to ${status.attachedTo.joinToString()}" else "Waiting for music…",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (connected) accent else BColors.Text,
                )
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = {
                val intent = context.packageManager.getLaunchIntentForPackage(SPOTIFY_PACKAGE)
                if (intent != null) context.startActivity(intent)
                else Toast.makeText(context, "Spotify is not installed", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.weight(1f).height(56.dp),
        ) { Text("Open Spotify", color = BColors.Soft) }
        Button(
            onClick = onDone,
            modifier = Modifier.weight(1f).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = BColors.OnAccent),
        ) { Text("Done", fontWeight = FontWeight.SemiBold) }
    }
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun Step(n: Int, text: String) {
    val accent = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).border(1.5.dp, accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("$n", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent) }
        Spacer(Modifier.width(12.dp))
        Text(text, fontSize = 14.sp, color = BColors.Text, lineHeight = 19.sp)
    }
}
