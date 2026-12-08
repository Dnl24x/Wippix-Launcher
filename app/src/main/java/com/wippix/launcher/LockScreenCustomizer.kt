package com.wippix.launcher

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun LockScreenCustomizer(
    wallpaper: ImageBitmap?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
    var clockStyle by remember { mutableStateOf(prefs.getString("lock_clock_style", "Classic") ?: "Classic") }
    var clockHeight by remember { mutableFloatStateOf(prefs.getFloat("lock_clock_height", 1f).coerceIn(0.75f, 1.35f)) }
    var clockSize by remember { mutableFloatStateOf(prefs.getFloat("lock_clock_size", 1f).coerceIn(0.8f, 1.3f)) }
    var glassClock by remember { mutableStateOf(prefs.getBoolean("lock_clock_glass", true)) }
    var showWidgets by remember { mutableStateOf(prefs.getBoolean("lock_widgets_enabled", true)) }
    var showShortcuts by remember { mutableStateOf(prefs.getBoolean("lock_shortcuts_enabled", true)) }
    val time = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
    val date = remember { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()) }

    Box(Modifier.fillMaxSize()) {
        if (wallpaper != null) {
            Image(wallpaper, contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                listOf(Color(0xFF1D3554), Color(0xFF101722), Color(0xFF384D6C))
            )))
        }
        Box(Modifier.fillMaxSize().background(Color(0x66060B13)))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0x44FFFFFF))
                    .clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                    Text("‹", color = Color.White, fontSize = 27.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("WIPPIX", color = Color(0xDDEEF2F8), fontSize = 9.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("Lock Screen", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(28.dp))
                .border(1.dp, Color(0x88FFFFFF), RoundedCornerShape(28.dp))) {
                if (wallpaper != null) {
                    Image(wallpaper, contentDescription = null, modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                        listOf(Color(0xFF426B99), Color(0xFF182A43))
                    )))
                }
                Column(Modifier.align(Alignment.TopCenter).padding(top = 35.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(date, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Box(Modifier.height((88 * clockHeight).dp), contentAlignment = Alignment.Center) {
                        Text(time, color = Color.White, fontSize = (70 * clockSize).sp,
                            fontWeight = if (clockStyle == "Thin") FontWeight.Light else FontWeight.Bold,
                            letterSpacing = (-3).sp)
                    }
                    if (showWidgets) {
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            LockWidgetChip("Weather")
                            LockWidgetChip("Calendar")
                        }
                    }
                }
                if (showShortcuts) {
                    Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(17.dp),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        LockShortcut("◉")
                        LockShortcut("⌁")
                    }
                }
                if (glassClock) {
                    Box(Modifier.align(Alignment.TopCenter).padding(top = 34.dp)
                        .width(210.dp).height(118.dp).clip(RoundedCornerShape(25.dp))
                        .background(Color(0x18FFFFFF)).border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(25.dp)))
                }
            }
            LockSectionTitle("CLOCK STYLE")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Classic", "Thin", "Bold").forEach { style ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (clockStyle == style) Color(0xFF3478D4) else Color(0x33FFFFFF))
                        .clickable {
                            clockStyle = style
                            prefs.edit().putString("lock_clock_style", style).apply()
                        }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text(style, color = Color.White, fontSize = 12.sp)
                    }
                }
            }
            LockSlider("Clock size", clockSize, 0.8f..1.3f) {
                clockSize = it
                prefs.edit().putFloat("lock_clock_size", it).apply()
            }
            LockSlider("Vertical clock stretch", clockHeight, 0.75f..1.35f) {
                clockHeight = it
                prefs.edit().putFloat("lock_clock_height", it).apply()
            }
            LockToggle("Liquid Glass clock", "Translucent clock treatment in this preview", glassClock) {
                glassClock = it
                prefs.edit().putBoolean("lock_clock_glass", it).apply()
            }
            LockToggle("Lock Screen widgets", "Show small information widgets below the clock", showWidgets) {
                showWidgets = it
                prefs.edit().putBoolean("lock_widgets_enabled", it).apply()
            }
            LockToggle("Quick shortcuts", "Show shortcut positions at the bottom", showShortcuts) {
                showShortcuts = it
                prefs.edit().putBoolean("lock_shortcuts_enabled", it).apply()
            }
            Text("This is Wippix's in-app lock-screen companion preview. Android retains control of the secure device lock screen.",
                color = Color(0xDDEEF2F8), fontSize = 10.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun LockSectionTitle(label: String) {
    Text(label, color = Color(0xDDEEF2F8), fontSize = 10.sp,
        fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
}

@Composable
private fun LockWidgetChip(label: String) {
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x44FFFFFF))
        .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(12.dp))
        .padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text(label, color = Color.White, fontSize = 10.sp)
    }
}

@Composable
private fun LockShortcut(label: String) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0x44FFFFFF))
        .border(1.dp, Color(0x77FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontSize = 18.sp)
    }
}

@Composable
private fun LockSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 12.sp)
            Text((value * 100).toInt().toString() + "%", color = Color(0xDDEEF2F8), fontSize = 11.sp)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun LockToggle(label: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x33FFFFFF))
        .padding(horizontal = 13.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(description, color = Color(0xDDEEF2F8), fontSize = 10.sp, lineHeight = 14.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
