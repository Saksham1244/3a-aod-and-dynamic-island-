package com.glyph3a.aod.ui.components

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glyph3a.aod.data.AodNotificationItem
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.BatterySnapshot
import com.glyph3a.aod.data.BluetoothDeviceBattery
import com.glyph3a.aod.data.ChargeLimitCap
import com.glyph3a.aod.data.ChargePlanStatus
import com.glyph3a.aod.data.ChargePlannerEngine
import com.glyph3a.aod.data.ChargingSpeedTier
import com.glyph3a.aod.data.ClockStyle
import com.glyph3a.aod.data.MediaPlaybackInfo
import com.glyph3a.aod.data.NotificationFilterMode
import com.glyph3a.aod.data.NotificationPrivacyMode
import com.glyph3a.aod.glyph.FocusTimerState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val NothingRed = Color(0xFFD71921)
private val AodDimGray = Color(0xFF8A8A94)
private val AodBorder = Color(0xFF232328)
private val AodCardBg = Color(0xFF0C0C0E)

private val DOT_GLYPHS: Map<Char, List<String>> = mapOf(
    '0' to listOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
    '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    '2' to listOf("01110", "10001", "00001", "00110", "01000", "10000", "11111"),
    '3' to listOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
    '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
    '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
    '6' to listOf("01110", "10000", "10000", "11110", "10001", "10001", "01110"),
    '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
    '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
    '9' to listOf("01110", "10001", "10001", "01111", "00001", "00001", "01110"),
    ':' to listOf("00", "00", "11", "00", "11", "00", "00"),
    ' ' to listOf("00", "00", "00", "00", "00", "00", "00")
)

@Composable
fun DotMatrixText(
    text: String,
    dotSize: Dp = 6.dp,
    dotGap: Dp = 3.dp,
    charGap: Dp = 8.dp,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color(0xFF17171B),
    modifier: Modifier = Modifier
) {
    val glyphs = remember(text) { text.map { DOT_GLYPHS[it] ?: DOT_GLYPHS[' ']!! } }
    val colsPerGlyph = remember(glyphs) { glyphs.map { it.firstOrNull()?.length ?: 2 } }
    val totalCols = colsPerGlyph.sum()

    Canvas(
        modifier = modifier
            .width(dotSize * totalCols + dotGap * (totalCols - glyphs.size).coerceAtLeast(0) + charGap * (glyphs.size - 1).coerceAtLeast(0))
            .height(dotSize * 7 + dotGap * 6)
    ) {
        val r = dotSize.toPx() / 2f
        val step = dotSize.toPx() + dotGap.toPx()
        val gapPx = charGap.toPx()

        var xCursor = 0f
        glyphs.forEachIndexed { gIdx, matrix ->
            val cols = colsPerGlyph[gIdx]
            for (row in 0 until 7) {
                val rowStr = matrix[row]
                for (col in 0 until cols) {
                    val isOn = col < rowStr.length && rowStr[col] == '1'
                    val cx = xCursor + col * step + r
                    val cy = row * step + r
                    if (isOn) {
                        drawCircle(
                            color = activeColor.copy(alpha = 0.22f),
                            radius = r * 1.45f,
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = activeColor,
                            radius = r,
                            center = Offset(cx, cy)
                        )
                    } else if (inactiveColor.alpha > 0f) {
                        drawCircle(
                            color = inactiveColor,
                            radius = r * 0.65f,
                            center = Offset(cx, cy)
                        )
                    }
                }
            }
            xCursor += cols * step - dotGap.toPx() + gapPx
        }
    }
}

@Composable
fun DotMatrixAnalogClock(
    nowMillis: Long,
    size: Dp = 170.dp,
    showSecondHand: Boolean = false,
    accentColor: Color = NothingRed,
    modifier: Modifier = Modifier
) {
    val cal = remember(nowMillis) {
        Calendar.getInstance().apply { timeInMillis = nowMillis }
    }
    val hours = cal.get(Calendar.HOUR)
    val minutes = cal.get(Calendar.MINUTE)
    val seconds = cal.get(Calendar.SECOND)

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val radius = minOf(cx, cy) - 10.dp.toPx()

        // 60 outer dots
        for (i in 0 until 60) {
            val angle = Math.toRadians((i * 6 - 90).toDouble())
            val isHour = i % 5 == 0
            val px = cx + (radius * cos(angle)).toFloat()
            val py = cy + (radius * sin(angle)).toFloat()
            drawCircle(
                color = if (showSecondHand && i == seconds) accentColor else if (isHour) Color.White else Color(0xFF33333A),
                radius = if (isHour) 3.dp.toPx() else 1.5.dp.toPx(),
                center = Offset(px, py)
            )
        }

        // Hour hand dots
        val hourAngle = Math.toRadians((((hours + minutes / 60f) * 30f) - 90f).toDouble())
        for (step in 1..4) {
            val d = radius * (step / 8.0f)
            drawCircle(
                color = Color.White,
                radius = 3.2.dp.toPx(),
                center = Offset(cx + (d * cos(hourAngle)).toFloat(), cy + (d * sin(hourAngle)).toFloat())
            )
        }

        // Minute hand dots
        val minAngle = Math.toRadians(((minutes * 6f) - 90f).toDouble())
        for (step in 1..6) {
            val d = radius * (step / 8.2f)
            drawCircle(
                color = Color(0xFFD6D6DC),
                radius = 2.4.dp.toPx(),
                center = Offset(cx + (d * cos(minAngle)).toFloat(), cy + (d * sin(minAngle)).toFloat())
            )
        }

        // Accent pivot dot
        drawCircle(color = accentColor, radius = 4.5.dp.toPx(), center = Offset(cx, cy))
    }
}

@Composable
fun GlyphOrbitClock(
    timeText: String,
    amPmText: String,
    batteryPercent: Int,
    isCharging: Boolean,
    hasUnread: Boolean,
    accentColor: Color,
    isPreview: Boolean,
    modifier: Modifier = Modifier
) {
    val ringSize = if (isPreview) 136.dp else 226.dp
    val cColor = when {
        isCharging -> Color(0xFF4ADE80)
        batteryPercent <= 20 -> NothingRed
        else -> Color.White
    }

    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = if (isPreview) 4.dp.toPx() else 6.dp.toPx()
            val inset = strokePx * 1.5f
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Zone C (20 segments): Bottom-left -> Bottom -> Bottom-right battery arc
            val litC = ((batteryPercent.coerceIn(0, 100) / 100f) * 20f).roundToInt()
            for (i in 0 until 20) {
                val startDeg = 185f - i * 7.1f
                val isLit = i < litC || (batteryPercent > 0 && i == 0)
                drawArc(
                    color = if (isLit) cColor else Color(0xFF222229),
                    startAngle = startDeg - 4.4f,
                    sweepAngle = 4.4f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Zone A (11 segments): Right arc (charging glow or ambient ring)
            for (i in 0 until 11) {
                val startDeg = -64f + i * 8.2f
                val active = isCharging || i >= (11 - (batteryPercent * 11 / 100))
                drawArc(
                    color = if (isCharging) Color(0xFF4ADE80).copy(alpha = 0.85f) else if (active) Color(0xFF6A6A76) else Color(0xFF1E1E24),
                    startAngle = startDeg,
                    sweepAngle = 4.6f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Zone B (5 segments): Top-left unread message accent bar
            for (i in 0 until 5) {
                val startDeg = -158f + i * 10.5f
                drawArc(
                    color = if (hasUnread) accentColor else Color(0xFF222229),
                    startAngle = startDeg,
                    sweepAngle = 6.2f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DotMatrixText(
                text = timeText,
                dotSize = if (isPreview) 3.2.dp else 5.2.dp,
                dotGap = if (isPreview) 1.5.dp else 2.2.dp,
                charGap = if (isPreview) 4.dp else 7.dp,
                activeColor = Color.White,
                inactiveColor = Color(0xFF121216)
            )
            Spacer(modifier = Modifier.height(if (isPreview) 4.dp else 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (amPmText.isNotEmpty()) {
                    Text(
                        text = "$amPmText • ",
                        color = accentColor,
                        fontSize = if (isPreview) 9.sp else 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Text(
                    text = "$batteryPercent%",
                    color = cColor,
                    fontSize = if (isPreview) 10.sp else 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun StackedEditorialClock(
    timeText: String,
    amPmText: String,
    accentColor: Color,
    isPreview: Boolean
) {
    val parts = timeText.split(":")
    val hours = parts.getOrElse(0) { "12" }
    val mins = parts.getOrElse(1) { "00" }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DotMatrixText(
                text = hours,
                dotSize = if (isPreview) 4.6.dp else 7.5.dp,
                dotGap = if (isPreview) 2.dp else 3.2.dp,
                charGap = if (isPreview) 6.dp else 10.dp,
                activeColor = Color.White,
                inactiveColor = Color(0xFF131318)
            )
            Spacer(modifier = Modifier.height(if (isPreview) 6.dp else 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.size(if (isPreview) 4.dp else 6.dp).clip(CircleShape).background(accentColor))
                Box(modifier = Modifier.size(if (isPreview) 4.dp else 6.dp).clip(CircleShape).background(accentColor))
            }
            Spacer(modifier = Modifier.height(if (isPreview) 6.dp else 10.dp))
            DotMatrixText(
                text = mins,
                dotSize = if (isPreview) 4.6.dp else 7.5.dp,
                dotGap = if (isPreview) 2.dp else 3.2.dp,
                charGap = if (isPreview) 6.dp else 10.dp,
                activeColor = Color(0xFFDCDCE4),
                inactiveColor = Color(0xFF131318)
            )
        }
        if (amPmText.isNotEmpty()) {
            Spacer(modifier = Modifier.width(if (isPreview) 8.dp else 14.dp))
            Text(
                text = amPmText,
                color = accentColor,
                fontSize = if (isPreview) 11.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
fun DotHorizonClock(
    timeText: String,
    amPmText: String,
    battery: BatterySnapshot,
    accentColor: Color,
    isPreview: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        Column(horizontalAlignment = Alignment.Start) {
            DotMatrixText(
                text = timeText,
                dotSize = if (isPreview) 3.5.dp else 5.6.dp,
                dotGap = if (isPreview) 1.6.dp else 2.5.dp,
                charGap = if (isPreview) 4.5.dp else 7.5.dp,
                inactiveColor = Color(0xFF141418)
            )
            if (amPmText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = amPmText,
                    color = accentColor,
                    fontSize = if (isPreview) 10.sp else 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Box(
            modifier = Modifier
                .width(1.5.dp)
                .height(if (isPreview) 44.dp else 66.dp)
                .background(accentColor)
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${battery.percent}%",
                color = Color.White,
                fontSize = if (isPreview) 18.sp else 24.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = battery.speedTier.badgeLabel,
                color = if (battery.isCharging) Color(0xFF4ADE80) else AodDimGray,
                fontSize = if (isPreview) 9.sp else 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun DotMatrixBatteryBar(
    percent: Int,
    isCharging: Boolean,
    segments: Int = 20,
    dotSize: Dp = 7.dp,
    modifier: Modifier = Modifier
) {
    val litSegments = ((percent.coerceIn(0, 100) / 100f) * segments).roundToInt()
    val accent = when {
        isCharging -> Color(0xFF4ADE80)
        percent <= 20 -> NothingRed
        else -> Color.White
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until segments) {
            val isLit = i < litSegments || (percent > 0 && i == 0)
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(if (isLit) accent else Color(0xFF23232A))
            )
        }
    }
}

@Composable
fun AodDisplayContent(
    settings: AppSettings,
    battery: BatterySnapshot,
    notifications: List<AodNotificationItem>,
    bluetoothDevices: List<BluetoothDeviceBattery> = emptyList(),
    focusTimer: FocusTimerState = FocusTimerState(),
    mediaInfo: MediaPlaybackInfo? = null,
    isPreview: Boolean = false,
    isPocketCovered: Boolean = false,
    onDismiss: () -> Unit = {},
    onFingerprintUnlock: () -> Unit = onDismiss,
    onNotificationClick: (AodNotificationItem) -> Unit = {},
    onMediaPlayPause: () -> Unit = {},
    onMediaNext: () -> Unit = {},
    onMediaPrevious: () -> Unit = {}
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var shiftStep by remember { mutableIntStateOf(0) }
    var expandedNotifs by remember { mutableStateOf(true) }

    // In live AOD mode, update only once per minute so the display stays idle for lowest VRR/Hz power draw.
    LaunchedEffect(isPreview, settings.aodLowRefreshRate) {
        while (true) {
            val now = System.currentTimeMillis()
            nowMillis = now
            val waitMs = if (isPreview || !settings.aodLowRefreshRate) {
                1000L
            } else {
                (60_000L - (now % 60_000L)).coerceIn(250L, 60_000L)
            }
            delay(waitMs)
        }
    }

    LaunchedEffect(settings.aodPixelShift) {
        if (!settings.aodPixelShift) {
            shiftStep = 0
        } else {
            while (true) {
                delay(60_000L)
                shiftStep = (shiftStep + 1) % 12
            }
        }
    }

    val accentColor = remember(settings.aodAccentTheme) { Color(settings.aodAccentTheme.colorHex) }

    val shiftOffsetX = if (settings.aodPixelShift && !isPreview) {
        ((sin(shiftStep * 0.52) * 14f)).roundToInt()
    } else 0
    val shiftOffsetY = if (settings.aodPixelShift && !isPreview) {
        ((cos(shiftStep * 0.52) * 24f)).roundToInt()
    } else 0

    val timePattern = if (settings.use24HourClock) "HH:mm" else "hh:mm"
    val timeText = remember(nowMillis, timePattern) {
        SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(nowMillis))
    }
    val amPmText = remember(nowMillis, settings.use24HourClock) {
        if (settings.use24HourClock) "" else SimpleDateFormat("a", Locale.getDefault()).format(Date(nowMillis)).uppercase()
    }
    val dateText = remember(nowMillis) {
        SimpleDateFormat("EEE  •  MMM dd", Locale.getDefault()).format(Date(nowMillis)).uppercase()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isPreview) {
                detectTapGestures(
                    onDoubleTap = { onDismiss() },
                    onTap = {
                        if (isPreview) onDismiss()
                    }
                )
            }
            .pointerInput(isPreview) {
                if (isPreview) return@pointerInput
                var totalDragY = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDragY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        totalDragY += dragAmount
                        if (totalDragY < -110f) {
                            onDismiss()
                        }
                    }
                )
            }
    ) {
        if (isPocketCovered && !isPreview) {
            // Pure black AMOLED screen when inside pocket / face-down
            return@Box
        }

        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(shiftOffsetX, shiftOffsetY) }
                    .padding(
                        start = if (isPreview) 16.dp else 26.dp,
                        end = if (isPreview) 16.dp else 26.dp,
                        top = if (isPreview) 16.dp else 36.dp,
                        bottom = if (isPreview) 36.dp else 128.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            // Top Date + Unread indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateText,
                    color = AodDimGray,
                    fontSize = if (isPreview) 11.sp else 13.sp,
                    letterSpacing = 2.sp,
                    fontFamily = FontFamily.Monospace
                )
                if (notifications.isNotEmpty() && settings.notificationPrivacyMode != NotificationPrivacyMode.HIDDEN) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(AodCardBg)
                            .border(1.dp, AodBorder, RoundedCornerShape(50))
                            .clickable { expandedNotifs = !expandedNotifs }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${notifications.size} NEW",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            if (settings.aodShowOwnerTag && settings.ownerDisplayName.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = settings.ownerDisplayName.uppercase(),
                    color = Color(0xFF5C5C68),
                    fontSize = if (isPreview) 9.sp else 10.sp,
                    letterSpacing = 1.6.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (focusTimer.isRunning) {
                Spacer(modifier = Modifier.height(6.dp))
                val m = focusTimer.remainingSeconds / 60
                val s = focusTimer.remainingSeconds % 60
                Text(
                    text = "FOCUS TIMER %02d:%02d".format(m, s),
                    color = Color(0xFF4ADE80),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(if (isPreview) 18.dp else 36.dp))

            // Clock Section
            when (settings.aodClockStyle) {
                ClockStyle.DOT_MATRIX_DIGITAL -> {
                    Row(verticalAlignment = Alignment.Bottom) {
                        DotMatrixText(
                            text = timeText,
                            dotSize = if (isPreview) 4.dp else 6.5.dp,
                            dotGap = if (isPreview) 2.dp else 3.dp,
                            charGap = if (isPreview) 6.dp else 10.dp,
                            inactiveColor = Color(0xFF141418)
                        )
                        if (amPmText.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = amPmText,
                                color = accentColor,
                                fontSize = if (isPreview) 11.sp else 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }
                }

                ClockStyle.GLYPH_ORBIT_RING -> {
                    GlyphOrbitClock(
                        timeText = timeText,
                        amPmText = amPmText,
                        batteryPercent = battery.percent,
                        isCharging = battery.isCharging,
                        hasUnread = notifications.isNotEmpty(),
                        accentColor = accentColor,
                        isPreview = isPreview
                    )
                }

                ClockStyle.STACKED_EDITORIAL -> {
                    StackedEditorialClock(
                        timeText = timeText,
                        amPmText = amPmText,
                        accentColor = accentColor,
                        isPreview = isPreview
                    )
                }

                ClockStyle.DOT_HORIZON -> {
                    DotHorizonClock(
                        timeText = timeText,
                        amPmText = amPmText,
                        battery = battery,
                        accentColor = accentColor,
                        isPreview = isPreview
                    )
                }

                ClockStyle.DOT_MATRIX_ANALOG -> {
                    DotMatrixAnalogClock(
                        nowMillis = nowMillis,
                        size = if (isPreview) 116.dp else 184.dp,
                        showSecondHand = isPreview || !settings.aodLowRefreshRate,
                        accentColor = accentColor
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (amPmText.isNotEmpty()) "$timeText $amPmText" else timeText,
                        color = AodDimGray,
                        fontSize = if (isPreview) 12.sp else 15.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.sp
                    )
                }

                ClockStyle.MINIMAL_SANS -> {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = timeText,
                            color = Color.White,
                            fontSize = if (isPreview) 44.sp else 68.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = 2.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        if (amPmText.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = amPmText,
                                color = accentColor,
                                fontSize = if (isPreview) 12.sp else 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (isPreview) 14.dp else 24.dp))

            // Battery Dot-Matrix Ring / Bar Block
            val speedColor = when (battery.speedTier) {
                ChargingSpeedTier.SUPERFAST, ChargingSpeedTier.CHARGED -> Color(0xFF4ADE80)
                ChargingSpeedTier.RAPID, ChargingSpeedTier.FAST -> Color(0xFF38BDF8)
                ChargingSpeedTier.WIRELESS -> Color(0xFFA78BFA)
                ChargingSpeedTier.SLOW -> Color(0xFFFBBF24)
                ChargingSpeedTier.DISCHARGING -> AodDimGray
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AodCardBg)
                    .border(1.dp, AodBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = if (isPreview) 10.dp else 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (battery.isCharging) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Charging",
                            tint = speedColor,
                            modifier = Modifier.size(if (isPreview) 16.dp else 20.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = "${battery.percent}%",
                        color = Color.White,
                        fontSize = if (isPreview) 18.sp else 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = battery.statusLabel.uppercase(),
                        color = speedColor,
                        fontSize = if (isPreview) 10.sp else 12.sp,
                        fontWeight = if (battery.isCharging) FontWeight.Bold else FontWeight.Normal,
                        letterSpacing = 1.2.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                DotMatrixBatteryBar(
                    percent = battery.percent,
                    isCharging = battery.isCharging,
                    segments = 20,
                    dotSize = if (isPreview) 5.dp else 7.dp
                )

                if (settings.aodShowBatteryDetails) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val wattsPart = if (battery.isCharging && battery.displayWatts > 0.5f) {
                        "${battery.displayWatts}W • "
                    } else if (battery.estimatedWatts > 0.2f) {
                        "${battery.estimatedWatts}W • "
                    } else ""
                    val etaPart = if (battery.isCharging && battery.timeToFullMinutes != null) {
                        "~${battery.timeToFullMinutes}m left • "
                    } else ""
                    Text(
                        text = "$wattsPart$etaPart${battery.temperatureC}°C • ${battery.voltageMv / 1000f}V • ${battery.healthLabel}",
                        color = AodDimGray,
                        fontSize = if (isPreview) 10.sp else 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (settings.chargeLimitCap != ChargeLimitCap.OFF || settings.chargeTargetTimeEnabled) {
                    val targetMs = ChargePlannerEngine.nextTargetEpochMs(
                        nowMillis,
                        settings.chargeTargetHour,
                        settings.chargeTargetMinute
                    )
                    val plan = ChargePlannerEngine.computePlan(
                        battery = battery,
                        cap = settings.chargeLimitCap,
                        targetTimeEnabled = settings.chargeTargetTimeEnabled,
                        targetReadyEpochMs = targetMs,
                        nowMs = nowMillis
                    )
                    val timeFmt = SimpleDateFormat(if (settings.use24HourClock) "HH:mm" else "hh:mm a", Locale.getDefault())
                    val bannerText = when (plan.status) {
                        ChargePlanStatus.AT_CAP_UNPLUG -> "CAP ${plan.capPercent}% REACHED — UNPLUG CHARGER"
                        ChargePlanStatus.WILL_FINISH_EARLY -> "TARGET ${timeFmt.format(Date(plan.targetReadyEpochMs))} • EARLY BY ${plan.minutesEarly}M"
                        ChargePlanStatus.PLUG_IN_LATER -> "PLUG IN AT ${timeFmt.format(Date(plan.recommendedPlugInEpochMs))} FOR 100%"
                        ChargePlanStatus.TARGET_READY -> "100% TARGET REACHED"
                        ChargePlanStatus.ON_TRACK -> if (settings.chargeLimitCap != ChargeLimitCap.OFF) {
                            "CAP ${plan.capPercent}% • ~${plan.estimatedMinutesToCap}M LEFT"
                        } else {
                            "100% TARGET AT ${timeFmt.format(Date(plan.targetReadyEpochMs))}"
                        }
                        ChargePlanStatus.NO_PLAN -> ""
                    }
                    if (bannerText.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val bannerColor = when (plan.status) {
                            ChargePlanStatus.AT_CAP_UNPLUG -> NothingRed
                            ChargePlanStatus.WILL_FINISH_EARLY -> Color(0xFFFBBF24)
                            else -> Color(0xFF4ADE80)
                        }
                        Text(
                            text = bannerText,
                            color = bannerColor,
                            fontSize = if (isPreview) 9.sp else 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                if (settings.thermalAlertEnabled && battery.temperatureC >= settings.thermalThresholdC) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "HOT BATTERY ${battery.temperatureC}°C — COOL DOWN",
                        color = NothingRed,
                        fontSize = if (isPreview) 9.sp else 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (settings.aodShowBluetoothBatteries && bluetoothDevices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        bluetoothDevices.take(2).forEach { bt ->
                            val split = bt.budsSplit
                            val chipValue = if (split != null && split.hasAnyValue()) {
                                split.formatCompactParts()
                            } else {
                                bt.batteryPercent?.let { "$it%" } ?: "--%"
                            }
                            Text(
                                text = "${bt.displayName}: $chipValue",
                                color = Color(0xFFD0D0DA),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF15151A))
                                    .border(1.dp, AodBorder, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // Now Playing Media Pill
            if (settings.aodShowMediaControls && mediaInfo != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AodCardBg)
                        .border(1.dp, AodBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mediaInfo.title,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (mediaInfo.artist.isNotBlank()) {
                            Text(
                                text = mediaInfo.artist,
                                color = AodDimGray,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onMediaPrevious, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                    }
                    IconButton(onClick = onMediaPlayPause, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (mediaInfo.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play or Pause",
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = onMediaNext, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White)
                    }
                }
            }

            // Notifications Section
            if (settings.notificationPrivacyMode != NotificationPrivacyMode.HIDDEN) {
                Spacer(modifier = Modifier.height(14.dp))
                if (notifications.isEmpty()) {
                    Text(
                        text = if (settings.notificationFilterMode == NotificationFilterMode.MAIN_MESSAGES_ONLY) {
                            "NO MAIN MESSAGES"
                        } else {
                            "NO UNREAD NOTIFICATIONS"
                        },
                        color = Color(0xFF45454E),
                        fontSize = 11.sp,
                        letterSpacing = 1.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                } else {
                    // Icon strip
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { expandedNotifs = !expandedNotifs }
                    ) {
                        notifications.take(6).forEach { item ->
                            Box(
                                modifier = Modifier
                                    .size(if (isPreview) 26.dp else 32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF151519))
                                    .border(1.dp, AodBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.iconBitmap != null) {
                                    Image(
                                        bitmap = item.iconBitmap,
                                        contentDescription = item.appName,
                                        modifier = Modifier.size(if (isPreview) 15.dp else 18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Notifications,
                                        contentDescription = item.appName,
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isPreview) 14.dp else 16.dp)
                                    )
                                }
                            }
                        }
                        if (notifications.size > 6) {
                            Text(
                                text = "+${notifications.size - 6}",
                                color = AodDimGray,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = expandedNotifs &&
                            settings.notificationPrivacyMode == NotificationPrivacyMode.ICONS_AND_PREVIEWS,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(notifications.take(if (isPreview) 2 else 5), key = { it.key }) { item ->
                                AodNotificationCard(
                                    item = item,
                                    compact = isPreview,
                                    onClick = { onNotificationClick(item) }
                                )
                            }
                        }
                    }
                }
            }

            }

            // Optical Fingerprint Access Ring anchored directly over Nothing Phone 3a UDFPS (~82dp from bottom center)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (isPreview) 12.dp else 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!isPreview) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0B0B0E))
                            .border(1.5.dp, Color(0xFF3E3E48), CircleShape)
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.type == PointerEventType.Press) {
                                            onFingerprintUnlock()
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = "Fingerprint Unlock",
                            tint = Color(0xFFDCDCE6),
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isPreview) {
                            "TAP TO EXIT PREVIEW"
                        } else {
                            "TOUCH FINGERPRINT • SWIPE UP • DOUBLE TAP"
                        },
                        color = AodDimGray,
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun AodNotificationCard(
    item: AodNotificationItem,
    compact: Boolean,
    onClick: () -> Unit
) {
    val relativeTime = remember(item.postTime) {
        DateUtils.getRelativeTimeSpanString(
            item.postTime,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE
        ).toString()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AodCardBg)
            .border(1.dp, AodBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color(0xFF1A1A20)),
            contentAlignment = Alignment.Center
        ) {
            if (item.iconBitmap != null) {
                Image(
                    bitmap = item.iconBitmap,
                    contentDescription = item.appName,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Notifications,
                    contentDescription = item.appName,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.appName.uppercase(),
                    color = AodDimGray,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = relativeTime,
                    color = AodDimGray,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.text.isNotBlank()) {
                Text(
                    text = item.text,
                    color = Color(0xFFB5B5BF),
                    fontSize = 12.sp,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
