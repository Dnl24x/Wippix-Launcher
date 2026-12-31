package com.wippix.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal data class LockWidgetCatalogItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val isWide: Boolean,
    val icon: ImageVector
)

internal val LOCK_WIDGET_CATALOG = listOf(
    LockWidgetCatalogItem("weather", "Weather", "Live temp & sky", true, Icons.Default.WbSunny),
    LockWidgetCatalogItem("calendar", "Calendar", "Day & date", true, Icons.Default.CalendarToday),
    LockWidgetCatalogItem("battery", "Battery", "Circular ring", false, Icons.Default.BatteryChargingFull),
    LockWidgetCatalogItem("notifications", "Alerts", "Unread count", false, Icons.Default.Notifications),
    LockWidgetCatalogItem("world_clock", "UTC Clock", "World time", false, Icons.Default.Public),
    LockWidgetCatalogItem("alarm", "Alarm", "Next wake", false, Icons.Default.Alarm),
    LockWidgetCatalogItem("fitness", "Activity", "Daily ring", false, Icons.Default.DirectionsRun),
    LockWidgetCatalogItem("music", "Audio", "Now playing", false, Icons.Default.MusicNote),
    LockWidgetCatalogItem("torch", "Torch", "Quick light", false, Icons.Default.FlashlightOn)
)

/**
 * Shared 1:1 iOS 27 Lock Screen Widget Row used identically in BOTH the live Lock Screen
 * and the Lock Screen Editor — guarantees zero visual drift between preview and editor!
 */
@Composable
internal fun LockScreenWidgetRow(
    widgetIds: List<String>,
    isGlass: Boolean,
    lockCity: String,
    lockTemp: Int,
    lockCond: String,
    batteryPct: Int,
    isChargingNow: Boolean,
    unreadCount: Int,
    now: Date,
    editable: Boolean = false,
    onRemoveWidget: ((String) -> Unit)? = null,
    onTapRowToEdit: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val activeIds = widgetIds.ifEmpty { LockScreenFace.DEFAULT_LOCK_WIDGETS }.take(4)
    val shortDateLine = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now)
    val dayNameOnly = SimpleDateFormat("EEEE", Locale.getDefault()).format(now)
    val dayNumOnly = SimpleDateFormat("d", Locale.getDefault()).format(now)
    val utcTime = SimpleDateFormat("HH:mm", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(now)

    // Material consistency: subtle monochrome Glass vs crisp Solid widget surface (zero streaky bleed)
    val panelTint = if (isGlass) Color(0xFF141824) else Color(0xFF151822)
    val panelAlpha = if (isGlass) 0.36f else 0.78f
    val panelFrost = if (isGlass) 0.14f else 0.06f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (editable) {
                    Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(24.dp))
                        .clickable { onTapRowToEdit?.invoke() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                } else {
                    Modifier.padding(horizontal = 8.dp)
                }
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            activeIds.forEach { id ->
                val isWide = id == "weather" || id == "calendar"
                Box(
                    modifier = if (isWide) Modifier.weight(1.35f).height(56.dp) else Modifier.size(56.dp)
                ) {
                    LiquidGlassPanel(
                        modifier = Modifier.fillMaxSize(),
                        shape = if (isWide) RoundedCornerShape(20.dp) else CircleShape,
                        dockStyle = true,
                        cornerRadiusDp = if (isWide) 20f else 28f,
                        tintOverride = panelTint,
                        tintAlphaOverride = panelAlpha,
                        frostStrength = panelFrost
                    ) {
                        when (id) {
                            "weather" -> {
                                Row(
                                    Modifier.fillMaxSize().padding(horizontal = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    if (lockCity.isNotBlank() || lockTemp != 0) {
                                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text("${lockTemp}°", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                            Text(lockCond, color = Color(0xDDFFFFFF), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Icon(Icons.Default.WbSunny, null, tint = Color(0xFFFFD166), modifier = Modifier.size(20.dp))
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text("Clear", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            Text(shortDateLine, color = Color(0xCCFFFFFF), fontSize = 11.sp, maxLines = 1)
                                        }
                                        Icon(Icons.Default.WbSunny, null, tint = Color(0xFFFFD166), modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            "calendar" -> {
                                Row(
                                    Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(dayNameOnly, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(shortDateLine, color = Color(0xCCFFFFFF), fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(dayNumOnly, color = Color(0xFF7DD3FC), fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                            "battery" -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Canvas(Modifier.size(42.dp)) {
                                        val stroke = 3.6.dp.toPx()
                                        val inset = stroke / 2f
                                        val sz = Size(size.width - stroke, size.height - stroke)
                                        drawArc(
                                            color = Color(0x38FFFFFF),
                                            startAngle = 135f,
                                            sweepAngle = 270f,
                                            useCenter = false,
                                            topLeft = Offset(inset, inset),
                                            size = sz,
                                            style = Stroke(stroke, cap = StrokeCap.Round)
                                        )
                                        drawArc(
                                            color = if (isChargingNow) Color(0xFF5CFF8A) else Color(0xF5FFFFFF),
                                            startAngle = 135f,
                                            sweepAngle = 270f * (batteryPct / 100f),
                                            useCenter = false,
                                            topLeft = Offset(inset, inset),
                                            size = sz,
                                            style = Stroke(stroke, cap = StrokeCap.Round)
                                        )
                                    }
                                    Text("$batteryPct%", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            "notifications" -> {
                                Column(
                                    Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Default.Notifications, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Text("$unreadCount", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            "world_clock" -> {
                                Column(
                                    Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text("UTC", color = Color(0xBBFFFFFF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text(utcTime, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            "alarm" -> {
                                Column(
                                    Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Default.Alarm, null, tint = Color(0xFFFFD166), modifier = Modifier.size(16.dp))
                                    Text("07:00", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            "fitness" -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Canvas(Modifier.size(40.dp)) {
                                        val stroke = 3.6.dp.toPx()
                                        val inset = stroke / 2f
                                        val sz = Size(size.width - stroke, size.height - stroke)
                                        drawArc(Color(0x33FF375F), 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(stroke))
                                        drawArc(Color(0xFFFF375F), -90f, 255f, false, Offset(inset, inset), sz, style = Stroke(stroke, cap = StrokeCap.Round))
                                    }
                                    Icon(Icons.Default.DirectionsRun, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                            "music" -> {
                                Column(
                                    Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Default.MusicNote, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(18.dp))
                                    Text("Audio", color = Color(0xDDFFFFFF), fontSize = 9.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                            else -> {
                                Icon(Icons.Default.FlashlightOn, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    // Minimal iOS minus badge in editor mode
                    if (editable && activeIds.size > 1 && onRemoveWidget != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color(0xDD2A2C34))
                                .border(0.8.dp, Color(0x88FFFFFF), CircleShape)
                                .clickable { onRemoveWidget(id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(11.dp))
                        }
                    }
                }
            }

            if (editable && activeIds.size < 4 && onTapRowToEdit != null) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0x28FFFFFF))
                        .border(1.dp, Color(0x55FFFFFF), CircleShape)
                        .clickable { onTapRowToEdit() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Widget", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
