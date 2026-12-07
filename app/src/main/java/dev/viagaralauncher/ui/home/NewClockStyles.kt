// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Calendar
import java.util.Date
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------------------
// 1. Split-Flap Mechanical Flip Clock
// ---------------------------------------------------------------------------

@Composable
internal fun FlipClockContent(
    hoursString: String,
    minutesString: String,
    dateString: String,
    contentColor: Color,
    widthFactor: Float = 1.0f,
    onClockClick: () -> Unit,
    onDateClick: () -> Unit,
) {
    val flipAnim = remember { Animatable(1f) }
    LaunchedEffect(hoursString, minutesString) {
        flipAnim.snapTo(0.86f)
        flipAnim.animateTo(1f, animationSpec = tween(260, easing = FastOutSlowInEasing))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((8 * widthFactor).dp.coerceAtLeast(4.dp)),
            modifier = Modifier
                .graphicsLayer { scaleY = flipAnim.value }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClockClick,
                ),
        ) {
            FlipTile(
                text = hoursString,
                contentColor = contentColor,
                tileWidth = (74 * widthFactor).dp.coerceAtLeast(48.dp),
                tileHeight = (78 * widthFactor).dp.coerceAtLeast(52.dp),
                fontSizeSp = (40 * widthFactor).coerceAtLeast(24f),
            )
            FlipTile(
                text = minutesString,
                contentColor = contentColor,
                tileWidth = (74 * widthFactor).dp.coerceAtLeast(48.dp),
                tileHeight = (78 * widthFactor).dp.coerceAtLeast(52.dp),
                fontSizeSp = (40 * widthFactor).coerceAtLeast(24f),
            )
        }
        Spacer(Modifier.height((10 * widthFactor).dp.coerceAtLeast(4.dp)))
        Text(
            text = dateString.uppercase(),
            color = contentColor.copy(alpha = 0.8f),
            fontSize = (12 * widthFactor).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDateClick,
            ),
        )
    }
}

@Composable
internal fun FlipClockPreview(
    hoursString: String,
    minutesString: String,
    shortDateString: String,
    tint: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            FlipTile(
                text = hoursString,
                contentColor = tint,
                tileWidth = 34.dp,
                tileHeight = 38.dp,
                fontSizeSp = 18f,
            )
            FlipTile(
                text = minutesString,
                contentColor = tint,
                tileWidth = 34.dp,
                tileHeight = 38.dp,
                fontSizeSp = 18f,
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = shortDateString.uppercase(),
            color = tint.copy(alpha = 0.75f),
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
        )
    }
}

@Composable
private fun FlipTile(
    text: String,
    contentColor: Color,
    tileWidth: Dp,
    tileHeight: Dp,
    fontSizeSp: Float,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(width = tileWidth, height = tileHeight)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        contentColor.copy(alpha = 0.16f),
                        contentColor.copy(alpha = 0.08f),
                    ),
                ),
            )
            .border(1.dp, contentColor.copy(alpha = 0.24f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
        // Mechanical split-flap horizontal seam across the center
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(Color.Black.copy(alpha = 0.35f))
                .align(Alignment.Center),
        )
    }
}

// ---------------------------------------------------------------------------
// 2. Binary-Coded Decimal (BCD) LED Matrix Clock
// ---------------------------------------------------------------------------

@Composable
internal fun BinaryMatrixClockContent(
    hoursString: String,
    minutesString: String,
    timeString: String,
    dateString: String,
    contentColor: Color,
    widthFactor: Float = 1.0f,
    onClockClick: () -> Unit,
    onDateClick: () -> Unit,
) {
    val digits = remember(hoursString, minutesString) {
        val hh = hoursString.padStart(2, '0').takeLast(2)
        val mm = minutesString.padStart(2, '0').takeLast(2)
        listOf(
            hh[0].digitToIntOrNull() ?: 0,
            hh[1].digitToIntOrNull() ?: 0,
            mm[0].digitToIntOrNull() ?: 0,
            mm[1].digitToIntOrNull() ?: 0,
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(contentColor.copy(alpha = 0.07f))
                .border(1.dp, contentColor.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClockClick,
                )
                .padding(horizontal = (18 * widthFactor).dp, vertical = (14 * widthFactor).dp),
        ) {
            BinaryLedGrid(
                digits = digits,
                tint = contentColor,
                dotSize = (11 * widthFactor).dp.coerceAtLeast(7.dp),
                dotSpacing = (7 * widthFactor).dp.coerceAtLeast(4.dp),
            )
        }
        Spacer(Modifier.height((8 * widthFactor).dp.coerceAtLeast(4.dp)))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = timeString,
                color = contentColor,
                fontSize = (15 * widthFactor).sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClockClick,
                ),
            )
            Text(
                text = "· $dateString",
                color = contentColor.copy(alpha = 0.72f),
                fontSize = (12 * widthFactor).sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDateClick,
                ),
            )
        }
    }
}

@Composable
internal fun BinaryMatrixClockPreview(
    hoursString: String,
    minutesString: String,
    timeString: String,
    tint: Color,
) {
    val digits = remember(hoursString, minutesString) {
        val hh = hoursString.padStart(2, '0').takeLast(2)
        val mm = minutesString.padStart(2, '0').takeLast(2)
        listOf(
            hh[0].digitToIntOrNull() ?: 0,
            hh[1].digitToIntOrNull() ?: 0,
            mm[0].digitToIntOrNull() ?: 0,
            mm[1].digitToIntOrNull() ?: 0,
        )
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BinaryLedGrid(digits = digits, tint = tint, dotSize = 7.dp, dotSpacing = 4.dp)
        Spacer(Modifier.height(6.dp))
        Text(
            text = timeString,
            color = tint.copy(alpha = 0.85f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun BinaryLedGrid(
    digits: List<Int>,
    tint: Color,
    dotSize: Dp,
    dotSpacing: Dp,
) {
    val bits = intArrayOf(8, 4, 2, 1)
    Row(
        horizontalArrangement = Arrangement.spacedBy(dotSpacing * 1.4f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        digits.forEachIndexed { colIndex, digit ->
            if (colIndex == 2) {
                Spacer(Modifier.width(dotSpacing))
            }
            Column(verticalArrangement = Arrangement.spacedBy(dotSpacing)) {
                bits.forEach { mask ->
                    val isLit = (digit and mask) != 0
                    Box(
                        modifier = Modifier
                            .size(dotSize)
                            .clip(CircleShape)
                            .background(if (isLit) tint else tint.copy(alpha = 0.14f))
                            .border(
                                0.8.dp,
                                if (isLit) tint else tint.copy(alpha = 0.25f),
                                CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Concentric Radial Arc Progress Clock
// ---------------------------------------------------------------------------

@Composable
internal fun RadialArcClockContent(
    currentTime: Date,
    timeString: String,
    dateString: String,
    contentColor: Color,
    widthFactor: Float = 1.0f,
    onClockClick: () -> Unit,
    onDateClick: () -> Unit,
) {
    var secTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1000L)
            secTick++
        }
    }

    val cal = remember(currentTime, secTick) { Calendar.getInstance() }
    val hour24 = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    val second = cal.get(Calendar.SECOND)

    val dayProgress = ((hour24 * 60 + minute) / 1440f).coerceIn(0f, 1f)
    val hourProgress = ((minute * 60 + second) / 3600f).coerceIn(0f, 1f)
    val secProgress = (second / 60f).coerceIn(0f, 1f)

    val dialSize = (132 * widthFactor).dp.coerceAtLeast(88.dp)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(dialSize)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClockClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            RadialRingsCanvas(
                dayProgress = dayProgress,
                hourProgress = hourProgress,
                secProgress = secProgress,
                tint = contentColor,
                strokeWidthDp = (5.5f * widthFactor).dp.coerceAtLeast(3.5.dp),
                modifier = Modifier.size(dialSize),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = timeString,
                    color = contentColor,
                    fontSize = (22 * widthFactor).sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = String.format("%02ds", second),
                    color = contentColor.copy(alpha = 0.65f),
                    fontSize = (10 * widthFactor).sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
        Spacer(Modifier.height((8 * widthFactor).dp.coerceAtLeast(4.dp)))
        Text(
            text = dateString,
            color = contentColor.copy(alpha = 0.85f),
            fontSize = (14 * widthFactor).sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDateClick,
            ),
        )
    }
}

@Composable
internal fun RadialArcClockPreview(
    currentTime: Date,
    timeString: String,
    shortDateString: String,
    tint: Color,
) {
    val cal = remember(currentTime) { Calendar.getInstance().apply { time = currentTime } }
    val dayProgress = ((cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)) / 1440f).coerceIn(0f, 1f)
    val hourProgress = (cal.get(Calendar.MINUTE) / 60f).coerceIn(0f, 1f)
    val secProgress = 0.72f

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(62.dp), contentAlignment = Alignment.Center) {
            RadialRingsCanvas(
                dayProgress = dayProgress,
                hourProgress = hourProgress,
                secProgress = secProgress,
                tint = tint,
                strokeWidthDp = 3.2.dp,
                modifier = Modifier.size(62.dp),
            )
            Text(
                text = timeString,
                color = tint,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = shortDateString,
            color = tint.copy(alpha = 0.75f),
            fontSize = 9.sp,
        )
    }
}

@Composable
private fun RadialRingsCanvas(
    dayProgress: Float,
    hourProgress: Float,
    secProgress: Float,
    tint: Color,
    strokeWidthDp: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokePx = strokeWidthDp.toPx()
        val gapPx = strokePx * 1.45f
        val rings = listOf(
            Triple(0f, dayProgress, 1.0f),
            Triple(gapPx, hourProgress, 0.72f),
            Triple(gapPx * 2f, secProgress, 0.48f),
        )
        rings.forEach { (inset, progress, alpha) ->
            val pad = strokePx / 2f + inset
            val arcSize = Size(
                width = (size.width - pad * 2f).coerceAtLeast(1f),
                height = (size.height - pad * 2f).coerceAtLeast(1f),
            )
            val topLeft = Offset(pad, pad)
            drawArc(
                color = tint.copy(alpha = 0.14f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            drawArc(
                color = tint.copy(alpha = alpha),
                startAngle = -90f,
                sweepAngle = (progress * 360f).coerceAtLeast(4f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 4. Swiss Railway Station Analog Clock
// ---------------------------------------------------------------------------

@Composable
internal fun SwissRailwayClockContent(
    currentTime: Date,
    dateString: String,
    contentColor: Color,
    widthFactor: Float = 1.0f,
    onClockClick: () -> Unit,
    onDateClick: () -> Unit,
) {
    var secTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1000L)
            secTick++
        }
    }

    val liveTime = remember(currentTime, secTick) { Date() }
    val dialSize = (122 * widthFactor).dp.coerceAtLeast(82.dp)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SwissRailwayDial(
            time = liveTime,
            tint = contentColor,
            sizeDp = dialSize,
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClockClick,
            ),
        )
        Spacer(Modifier.height((8 * widthFactor).dp.coerceAtLeast(4.dp)))
        Text(
            text = dateString.uppercase(),
            color = contentColor.copy(alpha = 0.85f),
            fontSize = (12 * widthFactor).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDateClick,
            ),
        )
    }
}

@Composable
internal fun SwissRailwayClockPreview(
    currentTime: Date,
    shortDateString: String,
    tint: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SwissRailwayDial(time = currentTime, tint = tint, sizeDp = 56.dp)
        Spacer(Modifier.height(5.dp))
        Text(
            text = shortDateString.uppercase(),
            color = tint.copy(alpha = 0.78f),
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
    }
}

@Composable
private fun SwissRailwayDial(
    time: Date,
    tint: Color,
    sizeDp: Dp,
    modifier: Modifier = Modifier,
) {
    val accentRed = Color(0xFFE11D48)
    val cal = remember(time) { Calendar.getInstance().apply { this.time = time } }
    val hour = cal.get(Calendar.HOUR)
    val minute = cal.get(Calendar.MINUTE)
    val second = cal.get(Calendar.SECOND)

    Canvas(modifier = modifier.size(sizeDp)) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        drawCircle(
            color = tint.copy(alpha = 0.08f),
            radius = radius,
            center = center,
        )
        drawCircle(
            color = tint.copy(alpha = 0.85f),
            radius = radius - 1.5.dp.toPx(),
            center = center,
            style = Stroke(width = (2.2f * (sizeDp / 100.dp)).dp.toPx().coerceAtLeast(1.2f)),
        )

        // 12 bold station indices + 60 subtle minute ticks
        for (i in 0 until 60) {
            val angleRad = (i * 6.0 - 90.0) * PI / 180.0
            val isHour = i % 5 == 0
            val innerR = radius * if (isHour) 0.74f else 0.86f
            val outerR = radius * 0.92f
            drawLine(
                color = tint.copy(alpha = if (isHour) 0.95f else 0.4f),
                start = Offset(
                    center.x + (innerR * cos(angleRad)).toFloat(),
                    center.y + (innerR * sin(angleRad)).toFloat(),
                ),
                end = Offset(
                    center.x + (outerR * cos(angleRad)).toFloat(),
                    center.y + (outerR * sin(angleRad)).toFloat(),
                ),
                strokeWidth = if (isHour) (radius * 0.06f).coerceAtLeast(1.6f) else (radius * 0.022f).coerceAtLeast(0.8f),
                cap = StrokeCap.Butt,
            )
        }

        // Hour hand
        val hourAngle = ((hour + minute / 60f) * 30f - 90f) * PI / 180.0
        drawLine(
            color = tint,
            start = Offset(
                center.x - (radius * 0.14f * cos(hourAngle)).toFloat(),
                center.y - (radius * 0.14f * sin(hourAngle)).toFloat(),
            ),
            end = Offset(
                center.x + (radius * 0.56f * cos(hourAngle)).toFloat(),
                center.y + (radius * 0.56f * sin(hourAngle)).toFloat(),
            ),
            strokeWidth = (radius * 0.09f).coerceAtLeast(2.2f),
            cap = StrokeCap.Butt,
        )

        // Minute hand
        val minuteAngle = ((minute + second / 60f) * 6f - 90f) * PI / 180.0
        drawLine(
            color = tint,
            start = Offset(
                center.x - (radius * 0.16f * cos(minuteAngle)).toFloat(),
                center.y - (radius * 0.16f * sin(minuteAngle)).toFloat(),
            ),
            end = Offset(
                center.x + (radius * 0.82f * cos(minuteAngle)).toFloat(),
                center.y + (radius * 0.82f * sin(minuteAngle)).toFloat(),
            ),
            strokeWidth = (radius * 0.065f).coerceAtLeast(1.6f),
            cap = StrokeCap.Butt,
        )

        // Signature Swiss lollipop second hand
        val secAngle = (second * 6f - 90f) * PI / 180.0
        val lollipopCenter = Offset(
            center.x + (radius * 0.65f * cos(secAngle)).toFloat(),
            center.y + (radius * 0.65f * sin(secAngle)).toFloat(),
        )
        drawLine(
            color = accentRed,
            start = Offset(
                center.x - (radius * 0.2f * cos(secAngle)).toFloat(),
                center.y - (radius * 0.2f * sin(secAngle)).toFloat(),
            ),
            end = lollipopCenter,
            strokeWidth = (radius * 0.032f).coerceAtLeast(1.0f),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = accentRed,
            radius = (radius * 0.075f).coerceAtLeast(2.2f),
            center = lollipopCenter,
        )
        drawCircle(
            color = accentRed,
            radius = (radius * 0.045f).coerceAtLeast(1.5f),
            center = center,
        )
    }
}
