package com.wippix.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * One-time 0.3.0 onboarding. It deliberately uses only capabilities that are
 * available in the current launcher build; choosing Gallery opens the existing
 * Android document picker and does not pretend to install a system icon pack.
 */
@Composable
internal fun SetupWizardOverlay(
    onPickWallpaper: () -> Unit,
    onChooseBuiltinWallpaper: () -> Unit,
    onFinished: (String) -> Unit
) {
    var step by remember { mutableStateOf(0) }
    var wallpaperChoice by remember { mutableStateOf("Keep Current Wallpaper") }
    var customTab by remember { mutableStateOf("Home Screen") }
    var iconChoice by remember { mutableStateOf("Keep Current Icons") }
    var swipeDistance by remember { mutableStateOf(0f) }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFF10131D), Color(0xFF273B59), Color(0xFF080A10))))
            .padding(horizontal = 25.dp, vertical = 34.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                .background(Color(0xB51C2432))
                .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(30.dp))
                .padding(23.dp),
            verticalArrangement = Arrangement.spacedBy(17.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text("WIPPIX  ·  0.3.0", color = Color(0xFFB8D9FF), fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text(
                when (step) {
                    0 -> "Welcome to Wippix"
                    1 -> "Choose your wallpaper"
                    2 -> "Make it yours"
                    3 -> "App icon appearance"
                    4 -> "Hello."
                    else -> "Ready when you are."
                },
                color = Color.White, fontSize = 29.sp, lineHeight = 34.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                when (step) {
                    0 -> "A redesigned Wippix experience. Let's set up your space."
                    1 -> "Keep the wallpaper you already use, or choose a photo from your gallery."
                    2 -> "Choose which part of Wippix you want to customise first. You can change everything later in Settings."
                    3 -> "Choose how Wippix should treat your app icons."
                    4 -> "A fresh start. Your choices are saved on this device."
                    else -> "Swipe to enter your Wippix Home Screen."
                },
                color = Color(0xFFD9E2F0), fontSize = 14.sp, lineHeight = 21.sp
            )

            when (step) {
                1 -> {
                    SetupChoice("Keep Current Wallpaper", wallpaperChoice == "Keep Current Wallpaper") {
                        wallpaperChoice = "Keep Current Wallpaper"
                    }
                    SetupChoice("Built-in · Aurora", wallpaperChoice == "Built-in · Aurora") {
                        wallpaperChoice = "Built-in · Aurora"
                    }
                    if (wallpaperChoice == "Built-in · Aurora") {
                        Box(Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(18.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF8CC8E8), Color(0xFF425F91), Color(0xFF171D35)))),
                            contentAlignment = Alignment.Center) {
                            Text("AURORA  ·  PREVIEW", color = Color.White, fontSize = 11.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        }
                        Button(onClick = onChooseBuiltinWallpaper, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3478D4))) {
                            Text("Apply Wallpaper", color = Color.White)
                        }
                    }
                    SetupChoice("Gallery Photos", wallpaperChoice == "Gallery Photos") {
                        wallpaperChoice = "Gallery Photos"
                        onPickWallpaper()
                    }
                }
                2 -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SetupTab("Home Screen", customTab == "Home Screen") { customTab = "Home Screen" }
                        SetupTab("Lock Screen", customTab == "Lock Screen") { customTab = "Lock Screen" }
                    }
                    Text(
                        if (customTab == "Home Screen")
                            "Home Screen: organise apps, pages, folders, dock and widgets from the launcher."
                        else
                            "Lock Screen: Android keeps control of the secure device lock screen. Wippix can offer a companion experience inside its own interface.",
                        color = Color(0xFFD9E2F0), fontSize = 13.sp, lineHeight = 20.sp
                    )
                }
                3 -> {
                    SetupChoice("Keep Current Icons", iconChoice == "Keep Current Icons") {
                        iconChoice = "Keep Current Icons"
                    }
                    SetupChoice("Wippix iOS-inspired appearance", iconChoice == "Wippix iOS-inspired appearance") {
                        iconChoice = "Wippix iOS-inspired appearance"
                    }
                    Text("This saves your preference. Replacing Android's installed app icons system-wide requires a compatible icon-pack implementation and launcher support.",
                        color = Color(0xFFAAB8CA), fontSize = 11.sp, lineHeight = 16.sp)
                }
                4 -> {
                    Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF6C9DCE), Color(0xFF263E68), Color(0xFF111827)))),
                        contentAlignment = Alignment.Center) {
                        Text("hello", color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Light)
                    }
                }
                5 -> {
                    Box(Modifier.fillMaxWidth().height(58.dp).clip(CircleShape)
                        .background(Color(0x22FFFFFF)).border(1.dp, Color(0x66FFFFFF), CircleShape)
                        .pointerInput(step) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, amount ->
                                    change.consume()
                                    swipeDistance += amount
                                },
                                onDragEnd = {
                                    if (swipeDistance > 85f) onFinished(iconChoice)
                                    swipeDistance = 0f
                                },
                                onDragCancel = { swipeDistance = 0f }
                            )
                        }, contentAlignment = Alignment.Center) {
                        Text("←   Swipe to Start   →", color = Color.White, fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(6) { index ->
                    Box(Modifier.weight(1f).height(3.dp).clip(CircleShape)
                        .background(if (index <= step) Color(0xFF8FC5FF) else Color(0x44FFFFFF)))
                }
            }
            if (step < 5) {
                Button(
                    onClick = { step = (step + 1).coerceAtMost(5) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3478D4))
                ) {
                    Text(if (step == 4) "Continue" else "Continue", color = Color.White,
                        fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text("Swipe right on the panel to finish setup.", color = Color(0xFFAAB8CA), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SetupChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, textAlign = TextAlign.Start, fontSize = 13.sp)
            Text(if (selected) "✓" else "○", color = if (selected) Color(0xFF8FC5FF) else Color(0xFF9BA9BB))
        }
    }
}

@Composable
private fun SetupTab(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) Color(0xFF3478D4) else Color.Transparent,
            contentColor = Color.White
        ),
        modifier = Modifier.fillMaxWidth(0.5f)
    ) { Text(label, fontSize = 12.sp) }
}
