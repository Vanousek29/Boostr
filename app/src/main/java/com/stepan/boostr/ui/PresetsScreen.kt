package com.stepan.boostr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stepan.boostr.data.BUILT_IN_PRESETS
import com.stepan.boostr.data.BoostrState
import com.stepan.boostr.data.BoostrStore
import com.stepan.boostr.data.Preset

private enum class PresetFilter(val label: String) { ALL("All"), BUILT_IN("Built-in"), CUSTOM("Custom") }

@Composable
fun PresetsScreen(state: BoostrState) {
    val accent = MaterialTheme.colorScheme.primary
    var filter by remember { mutableStateOf(PresetFilter.ALL) }
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Preset?>(null) }

    val list = when (filter) {
        PresetFilter.ALL -> state.allPresets
        PresetFilter.BUILT_IN -> BUILT_IN_PRESETS
        PresetFilter.CUSTOM -> state.customPresets
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader("Presets") {
            TextButton(onClick = { creating = true }) {
                Icon(Icons.Rounded.Add, null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("New", color = accent, fontWeight = FontWeight.SemiBold)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PresetFilter.entries.forEach { f ->
                PillChip(f.label, selected = f == filter) { filter = f }
            }
        }

        if (list.isEmpty()) {
            Text(
                "No custom presets yet. Tune the EQ and tap New.",
                fontSize = 13.sp,
                color = BColors.Muted,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }

        list.forEach { p ->
            PresetRow(
                preset = p,
                active = p.name == state.activePreset,
                onApply = { BoostrStore.applyPreset(p) },
                onRename = { renaming = p },
                onDuplicate = { BoostrStore.duplicatePreset(p) },
                onDelete = { BoostrStore.deletePreset(p) },
            )
        }

        SectionLabel("Auto-switch by device")
        BCard {
            Text(
                "Pick a preset that loads automatically when headphones or a speaker connect.",
                fontSize = 13.sp,
                color = BColors.Muted,
            )
            Text("Coming soon", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accent)
        }
    }

    if (creating) {
        NameDialog(
            title = "New preset from current EQ",
            initial = "",
            confirmLabel = "Save",
            onDismiss = { creating = false },
            onConfirm = { name -> BoostrStore.saveCurrentAsPreset(name).also { if (it) creating = false } },
        )
    }

    renaming?.let { p ->
        NameDialog(
            title = "Rename preset",
            initial = p.name,
            confirmLabel = "Rename",
            onDismiss = { renaming = null },
            onConfirm = { name -> BoostrStore.renamePreset(p, name).also { if (it) renaming = null } },
        )
    }
}

@Composable
private fun PresetRow(
    preset: Preset,
    active: Boolean,
    onApply: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    var menu by remember { mutableStateOf(false) }

    BCard(borderColor = if (active) accent else BColors.Border, onClick = onApply) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 64.dp, height = 34.dp)
                    .background(BColors.Chip, RoundedCornerShape(10.dp))
                    .padding(horizontal = 4.dp),
            ) {
                EqCurve(preset.bands, Modifier.fillMaxSize(), fill = false, showZero = false, strokeWidth = 2.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(preset.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = BColors.Text)
                    if (active) BBadge("ACTIVE", accent.copy(alpha = 0.18f), accent)
                }
                Text(if (preset.builtIn) "Built-in" else "Custom", fontSize = 12.5.sp, color = BColors.Muted)
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = BColors.Soft)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        enabled = !preset.builtIn,
                        onClick = { menu = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate") },
                        onClick = { menu = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text("Assign to device… (soon)") },
                        enabled = false,
                        onClick = {},
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        enabled = !preset.builtIn,
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}
