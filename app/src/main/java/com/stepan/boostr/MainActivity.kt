package com.stepan.boostr

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.stepan.boostr.data.BoostrState
import com.stepan.boostr.data.BoostrStore
import com.stepan.boostr.service.BoostrService
import com.stepan.boostr.ui.BColors
import com.stepan.boostr.ui.BoostrTheme
import com.stepan.boostr.ui.EffectsScreen
import com.stepan.boostr.ui.EqualizerScreen
import com.stepan.boostr.ui.HomeScreen
import com.stepan.boostr.ui.OnboardingScreen
import com.stepan.boostr.ui.PresetsScreen
import com.stepan.boostr.ui.SettingsScreen

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* nic, notifikace je bonus */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        BoostrStore.init(this) // načte uložené nastavení

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val state by BoostrStore.state.collectAsState()
            val context = LocalContext.current

            // Service = audio engine. Musí běžet, aby efekty fungovaly i se zavřenou appkou.
            LaunchedEffect(Unit) { BoostrService.start(context) }

            BoostrTheme(accent = Color(state.accent)) {
                if (state.onboardingDone) {
                    BoostrApp(state)
                } else {
                    OnboardingScreen(onDone = { BoostrStore.setOnboardingDone(true) })
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        BoostrStore.persistNow()
    }
}

private enum class Screen(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    EQ("Equalizer", Icons.Rounded.Equalizer),
    EFFECTS("Effects", Icons.Rounded.GraphicEq),
    PRESETS("Presets", Icons.Rounded.Layers),
}

@Composable
private fun BoostrApp(state: BoostrState) {
    val accent = MaterialTheme.colorScheme.primary
    var tab by rememberSaveable { mutableStateOf(Screen.HOME) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = settingsOpen || tab != Screen.HOME) {
        if (settingsOpen) settingsOpen = false else tab = Screen.HOME
    }

    if (settingsOpen) {
        SettingsScreen(
            state = state,
            onBack = { settingsOpen = false },
            onShowGuide = { settingsOpen = false; BoostrStore.setOnboardingDone(false) },
        )
    } else {
        Scaffold(
            containerColor = BColors.Bg,
            bottomBar = {
                NavigationBar(containerColor = BColors.NavBg) {
                    Screen.entries.forEach { t ->
                        NavigationBarItem(
                            selected = t == tab,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = accent,
                                selectedTextColor = BColors.Text,
                                indicatorColor = accent.copy(alpha = 0.18f),
                                unselectedIconColor = BColors.Muted,
                                unselectedTextColor = BColors.Muted,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    Screen.HOME -> HomeScreen(
                        state = state,
                        onOpenEq = { tab = Screen.EQ },
                        onOpenSettings = { settingsOpen = true },
                    )
                    Screen.EQ -> EqualizerScreen(state)
                    Screen.EFFECTS -> EffectsScreen(state)
                    Screen.PRESETS -> PresetsScreen(state)
                }
            }
        }
    }
}
