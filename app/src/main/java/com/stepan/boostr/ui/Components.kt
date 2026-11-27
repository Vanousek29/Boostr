package com.stepan.boostr.ui

import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// ---------- karta ----------

@Composable
fun BCard(
    modifier: Modifier = Modifier,
    borderColor: Color = BColors.Border,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(BColors.Surface)
            .border(1.dp, borderColor, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

// ---------- hlavička obrazovky ----------

@Composable
fun ScreenHeader(
    title: String,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Text(
            text = title,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Display,
            color = BColors.Text,
            modifier = Modifier.weight(1f).padding(start = if (leading == null) 4.dp else 0.dp),
        )
        trailing()
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = BColors.Muted,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
    )
}

// ---------- chip / badge / switch ----------

@Composable
fun PillChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.18f) else Color.Transparent)
            .border(1.dp, if (selected) accent else BColors.Outline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) BColors.Thumb else BColors.Soft,
        )
    }
}

@Composable
fun BBadge(text: String, bg: Color, fg: Color) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = fg,
        modifier = Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun BSwitch(checked: Boolean, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = BColors.Thumb,
            checkedTrackColor = accent,
            checkedBorderColor = accent,
            uncheckedThumbColor = BColors.Muted,
            uncheckedTrackColor = BColors.Track,
            uncheckedBorderColor = BColors.Outline,
        ),
    )
}

@Composable
fun WarningBox(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BColors.WarnBg, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Warning, contentDescription = null, tint = BColors.Warn, modifier = Modifier.size(16.dp))
        Text(text, color = BColors.Warn, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

// ---------- křivka EQ ----------

private fun curvePath(points: List<Offset>, width: Float): Path = Path().apply {
    moveTo(0f, points[0].y)
    lineTo(points[0].x, points[0].y)
    for (i in 0 until points.size - 1) {
        val p0 = points.getOrElse(i - 1) { points[i] }
        val p1 = points[i]
        val p2 = points[i + 1]
        val p3 = points.getOrElse(i + 2) { p2 }
        cubicTo(
            p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
            p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
            p2.x, p2.y,
        )
    }
    lineTo(width, points.last().y)
}

@Composable
fun EqCurve(
    bands: List<Float>,
    modifier: Modifier = Modifier,
    fill: Boolean = true,
    showZero: Boolean = true,
    strokeWidth: Dp = 2.5.dp,
) {
    val accent = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val pad = 5.dp.toPx().coerceAtMost(h / 4)
        val mid = h / 2
        val amp = mid - pad
        if (showZero) {
            drawLine(
                color = BColors.Track,
                start = Offset(0f, mid),
                end = Offset(w, mid),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
            )
        }
        if (bands.size < 2) return@Canvas
        val n = bands.size
        val pts = bands.mapIndexed { i, d ->
            Offset(pad + i * (w - 2 * pad) / (n - 1), mid - d.coerceIn(-12f, 12f) / 12f * amp)
        }
        if (fill) {
            val area = curvePath(pts, w).apply {
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(accent.copy(alpha = 0.35f), Color.Transparent)))
        }
        drawPath(
            path = curvePath(pts, w),
            brush = Brush.horizontalGradient(listOf(BColors.Blue, accent)),
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round),
        )
    }
}

// ---------- posuvníky ----------

fun snap(v: Float, step: Float, range: ClosedFloatingPointRange<Float>): Float =
    ((v / step).roundToInt() * step).coerceIn(range.start, range.endInclusive)

/** Vodorovný posuvník s glow efektem (Volume Boost, Preamp, efekty). */
@Composable
fun GlowSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val accent = MaterialTheme.colorScheme.primary
    val onChange by rememberUpdatedState(onValueChange)
    val isEnabled by rememberUpdatedState(enabled)
    val span = range.endInclusive - range.start

    fun toValue(x: Float, width: Float, pad: Float): Float {
        val f = ((x - pad) / (width - 2 * pad)).coerceIn(0f, 1f)
        return snap(range.start + f * span, step, range)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .pointerInput(range, step) {
                val pad = 11.dp.toPx()
                detectTapGestures { if (isEnabled) onChange(toValue(it.x, size.width.toFloat(), pad)) }
            }
            .pointerInput(range, step) {
                val pad = 11.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { if (isEnabled) onChange(toValue(it.x, size.width.toFloat(), pad)) },
                ) { change, _ ->
                    if (isEnabled) {
                        change.consume()
                        onChange(toValue(change.position.x, size.width.toFloat(), pad))
                    }
                }
            },
    ) {
        val pad = 11.dp.toPx()
        val cy = size.height / 2
        val f = ((value - range.start) / span).coerceIn(0f, 1f)
        val x = pad + f * (size.width - 2 * pad)
        val track = 6.dp.toPx()
        drawLine(BColors.Track, Offset(pad, cy), Offset(size.width - pad, cy), track, StrokeCap.Round)
        drawLine(
            brush = Brush.horizontalGradient(listOf(BColors.Blue, accent), startX = pad, endX = size.width - pad),
            start = Offset(pad, cy),
            end = Offset(x, cy),
            strokeWidth = track,
            cap = StrokeCap.Round,
        )
        drawCircle(accent.copy(alpha = 0.22f), radius = 16.dp.toPx(), center = Offset(x, cy))
        drawCircle(BColors.Thumb, radius = 11.dp.toPx(), center = Offset(x, cy))
    }
}

/** Svislý posuvník jednoho pásma EQ (−12 až +12 dB, výplň od nuly). */
@Composable
fun BandSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = -12f..12f,
    step: Float = 0.5f,
) {
    val accent = MaterialTheme.colorScheme.primary
    val onChange by rememberUpdatedState(onValueChange)
    val span = range.endInclusive - range.start

    fun toValue(y: Float, height: Float, pad: Float): Float {
        val f = 1f - ((y - pad) / (height - 2 * pad)).coerceIn(0f, 1f)
        return snap(range.start + f * span, step, range)
    }

    Canvas(
        modifier = modifier
            .width(28.dp)
            .pointerInput(range, step) {
                val pad = 10.dp.toPx()
                detectTapGestures { onChange(toValue(it.y, size.height.toFloat(), pad)) }
            }
            .pointerInput(range, step) {
                val pad = 10.dp.toPx()
                detectVerticalDragGestures(
                    onDragStart = { onChange(toValue(it.y, size.height.toFloat(), pad)) },
                ) { change, _ ->
                    change.consume()
                    onChange(toValue(change.position.y, size.height.toFloat(), pad))
                }
            },
    ) {
        val pad = 10.dp.toPx()
        val cx = size.width / 2
        val top = pad
        val bottom = size.height - pad
        fun yOf(v: Float) = bottom - (v - range.start) / span * (bottom - top)
        val y0 = yOf(0f.coerceIn(range.start, range.endInclusive))
        val y = yOf(value)
        val track = 4.dp.toPx()
        drawLine(BColors.Track, Offset(cx, top), Offset(cx, bottom), track, StrokeCap.Round)
        drawLine(accent, Offset(cx, y0), Offset(cx, y), track, StrokeCap.Round)
        drawCircle(accent.copy(alpha = 0.22f), radius = 14.dp.toPx(), center = Offset(cx, y))
        drawCircle(BColors.Thumb, radius = 9.dp.toPx(), center = Offset(cx, y))
    }
}

// ---------- dialog na jméno presetu ----------

@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Boolean,
) {
    var text by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(24); error = null },
                singleLine = true,
                label = { Text("Name") },
                isError = error != null,
                supportingText = { error?.let { Text(it) } },
            )
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = { if (!onConfirm(text.trim())) error = "This name is already used" },
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------- výstupní zařízení ----------

/** Jméno a popis aktuálního výstupu. Zatím jen při otevření obrazovky, živě v kroku 5. */
@Composable
fun rememberOutputDevice(): Pair<String, String> {
    val context = LocalContext.current
    return remember {
        val am = context.getSystemService(AudioManager::class.java)
        val devices = am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: emptyArray()
        val preferred = listOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP to "Bluetooth",
            AudioDeviceInfo.TYPE_USB_HEADSET to "USB",
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES to "Wired",
            AudioDeviceInfo.TYPE_WIRED_HEADSET to "Wired",
        )
        preferred.firstNotNullOfOrNull { (type, label) ->
            devices.firstOrNull { it.type == type }?.let { it.productName.toString() to "$label · Connected" }
        } ?: ("Phone speaker" to "Built-in")
    }
}
