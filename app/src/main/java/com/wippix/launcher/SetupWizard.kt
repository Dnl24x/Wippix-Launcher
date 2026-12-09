package com.wippix.launcher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Wippix first-run setup. All choices are local preferences and can be changed
 * later from Settings. The greeting is drawn as an animated vector-like stroke,
 * rather than displayed as a static image.
 */
@Composable
internal fun SetupWizardOverlay(
    onPickWallpaper: () -> Unit,
    onChooseBuiltinWallpaper: () -> Unit,
    onFinished: (String, String, Boolean) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var wallpaperChoice by remember { mutableStateOf("Keep Current Wallpaper") }
    var iconChoice by remember { mutableStateOf("Wippix iOS-inspired appearance") }
    var themeChoice by remember { mutableStateOf("System") }
    var islandEnabled by remember { mutableStateOf(true) }

    Box(
        Modifier.fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF080B12), Color(0xFF14243A), Color(0xFF080A10))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 25.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "WIPPIX",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.2.sp
                )
                Text(
                    "0.3.0  ·  SETUP",
                    color = Color(0xFF9EADC2),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.3.sp
                )
            }

            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInHorizontally(
                        animationSpec = tween(330),
                        initialOffsetX = { it / 12 }
                    )) togetherWith
                        (fadeOut(tween(170)) + slideOutHorizontally(
                            animationSpec = tween(230),
                            targetOffsetX = { -it / 18 }
                        ))
                },
                label = "setup-page-transition"
            ) { page ->
                when (page) {
                    0 -> SetupIntroPage()
                    1 -> SetupWallpaperPage(
                        wallpaperChoice = wallpaperChoice,
                        onWallpaperChoice = { wallpaperChoice = it },
                        onPickWallpaper = onPickWallpaper,
                        onChooseBuiltinWallpaper = onChooseBuiltinWallpaper
                    )
                    2 -> SetupPreferencesPage(
                        themeChoice = themeChoice,
                        onThemeChoice = { themeChoice = it },
                        islandEnabled = islandEnabled,
                        onIslandEnabled = { islandEnabled = it }
                    )
                    3 -> SetupIconsPage(
                        iconChoice = iconChoice,
                        onIconChoice = { iconChoice = it }
                    )
                    else -> SetupHelloPage(
                        onFinish = { onFinished(iconChoice, themeChoice, islandEnabled) }
                    )
                }
            }

            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(17.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(5) { index ->
                        val selected = index <= step
                        Box(
                            Modifier.weight(1f).height(3.dp).clip(CircleShape)
                                .background(
                                    if (selected) Color(0xFFB8D9FF)
                                    else Color(0x30FFFFFF)
                                )
                        )
                    }
                }

                if (step < 4) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (step > 0) {
                            SetupTextAction("Back") { step = (step - 1).coerceAtLeast(0) }
                        } else {
                            Spacer(Modifier.size(48.dp, 1.dp))
                        }
                        Button(
                            onClick = { step = (step + 1).coerceAtMost(4) },
                            modifier = Modifier.height(52.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFF4F7FC),
                                contentColor = Color(0xFF111827)
                            )
                        ) {
                            Text(
                                "Continue",
                                modifier = Modifier.padding(horizontal = 19.dp),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    Text(
                        "Swipe up to enter Wippix",
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xBFFFFFFF),
                        textAlign = TextAlign.Center,
                        fontSize = 12.sp,
                        letterSpacing = 0.4.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupIntroPage() {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 26.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "A fresh way\nto experience\nyour phone.",
            color = Color.White,
            fontSize = 39.sp,
            lineHeight = 45.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-1.4).sp
        )
        Spacer(Modifier.height(18.dp))
        Text(
            "Welcome to Wippix. Let's make your Home Screen feel like yours.",
            color = Color(0xFFB9C6D8),
            fontSize = 15.sp,
            lineHeight = 23.sp
        )
        Spacer(Modifier.height(36.dp))
        Box(
            Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF527BAE), Color(0xFF243C62), Color(0xFF111A2A))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "W",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 94.sp,
                fontWeight = FontWeight.ExtraLight,
                letterSpacing = (-7).sp
            )
        }
    }
}

@Composable
private fun SetupWallpaperPage(
    wallpaperChoice: String,
    onWallpaperChoice: (String) -> Unit,
    onPickWallpaper: () -> Unit,
    onChooseBuiltinWallpaper: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 22.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "Set the scene.",
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-1).sp
        )
        Spacer(Modifier.height(9.dp))
        Text(
            "Choose the wallpaper that welcomes you home.",
            color = Color(0xFFB9C6D8),
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(25.dp))
        SetupOption("Keep current wallpaper", wallpaperChoice == "Keep Current Wallpaper") {
            onWallpaperChoice("Keep Current Wallpaper")
        }
        Spacer(Modifier.height(9.dp))
        SetupOption("Wippix Aurora", wallpaperChoice == "Built-in · Aurora") {
            onWallpaperChoice("Built-in · Aurora")
            onChooseBuiltinWallpaper()
        }
        Spacer(Modifier.height(9.dp))
        SetupOption("Choose from Photos", wallpaperChoice == "Gallery Photos") {
            onWallpaperChoice("Gallery Photos")
            onPickWallpaper()
        }
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF9ACBE8), Color(0xFF496D9D), Color(0xFF171F3A))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "A U R O R A",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp
            )
        }
    }
}

@Composable
private fun SetupPreferencesPage(
    themeChoice: String,
    onThemeChoice: (String) -> Unit,
    islandEnabled: Boolean,
    onIslandEnabled: (Boolean) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 22.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "Make it yours.",
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-1).sp
        )
        Spacer(Modifier.height(9.dp))
        Text(
            "A couple of preferences to get Wippix started the way you like.",
            color = Color(0xFFB9C6D8),
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(26.dp))
        Text(
            "APPEARANCE",
            color = Color(0xFF9EADC2),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.8.sp
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("System", "Light", "Dark").forEach { option ->
                SetupSegment(
                    label = option,
                    selected = themeChoice == option,
                    modifier = Modifier.weight(1f)
                ) { onThemeChoice(option) }
            }
        }
        Spacer(Modifier.height(25.dp))
        SetupToggleRow(
            title = "Dynamic Island",
            subtitle = "Show live activities and quick information at the top.",
            checked = islandEnabled,
            onCheckedChange = onIslandEnabled
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "You can change these preferences any time in Wippix Settings.",
            color = Color(0xFF8F9DB1),
            fontSize = 11.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun SetupIconsPage(
    iconChoice: String,
    onIconChoice: (String) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 22.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "Your icons. Your style.",
            color = Color.White,
            fontSize = 33.sp,
            lineHeight = 39.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-1.1).sp
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Choose the look Wippix uses for app icons on your Home Screen.",
            color = Color(0xFFB9C6D8),
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(25.dp))
        SetupOption(
            "Keep current app icons",
            iconChoice == "Keep Current Icons"
        ) { onIconChoice("Keep Current Icons") }
        Spacer(Modifier.height(10.dp))
        SetupOption(
            "Wippix iOS-inspired appearance",
            iconChoice == "Wippix iOS-inspired appearance"
        ) { onIconChoice("Wippix iOS-inspired appearance") }
        Spacer(Modifier.height(17.dp))
        Text(
            "You can customise individual icons later.",
            color = Color(0xFF8F9DB1),
            fontSize = 11.sp
        )
    }
}

@Composable
private fun SetupHelloPage(onFinish: () -> Unit) {
    var dragDistance by remember { mutableStateOf(0f) }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        DrawnHello(
            Modifier.fillMaxWidth().height(174.dp)
        )
        Spacer(Modifier.height(22.dp))
        Text(
            "Hello.",
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp
        )
        Text(
            "Welcome to your new Wippix.",
            color = Color(0xFF9EADC2),
            fontSize = 12.sp
        )
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth().height(68.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0x16FFFFFF))
                .border(1.dp, Color(0x35FFFFFF), RoundedCornerShape(22.dp))
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            dragDistance += amount
                        },
                        onDragEnd = {
                            if (dragDistance < -45.dp.toPx()) onFinish()
                            dragDistance = 0f
                        },
                        onDragCancel = { dragDistance = 0f }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                "↑   Swipe up to get started",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun DrawnHello(modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.snapTo(0f)
        progress.animateTo(
            1f,
            animationSpec = tween(durationMillis = 2900, easing = LinearEasing)
        )
    }
    Canvas(modifier) {
        val designWidth = 400f
        val designHeight = 150f
        val scale = minOf(size.width / designWidth, size.height / designHeight)
        val left = (size.width - designWidth * scale) / 2f
        val top = (size.height - designHeight * scale) / 2f
        val path = Path().apply {
            // A single flowing, hand-drawn script path: h-e-l-l-o.
            moveTo(28f, 119f)
            cubicTo(37f, 76f, 45f, 23f, 55f, 13f)
            cubicTo(66f, 1f, 67f, 26f, 60f, 53f)
            cubicTo(54f, 78f, 48f, 106f, 53f, 112f)
            cubicTo(60f, 121f, 77f, 78f, 91f, 72f)
            cubicTo(103f, 67f, 101f, 88f, 87f, 91f)
            cubicTo(73f, 95f, 76f, 76f, 92f, 73f)
            cubicTo(109f, 70f, 119f, 79f, 132f, 80f)
            cubicTo(143f, 81f, 153f, 72f, 159f, 68f)
            cubicTo(151f, 89f, 145f, 112f, 154f, 115f)
            cubicTo(163f, 119f, 177f, 99f, 184f, 84f)
            cubicTo(194f, 59f, 202f, 15f, 213f, 12f)
            cubicTo(225f, 9f, 213f, 53f, 204f, 82f)
            cubicTo(198f, 104f, 198f, 117f, 207f, 115f)
            cubicTo(216f, 113f, 227f, 94f, 236f, 82f)
            cubicTo(246f, 68f, 263f, 64f, 272f, 75f)
            cubicTo(283f, 89f, 268f, 108f, 253f, 105f)
            cubicTo(238f, 102f, 241f, 81f, 256f, 73f)
            cubicTo(274f, 63f, 289f, 78f, 286f, 94f)
            cubicTo(283f, 108f, 299f, 105f, 313f, 87f)
        }
        val measure = PathMeasure()
        measure.setPath(path, false)
        val partial = Path()
        measure.getSegment(
            0f,
            measure.length * progress.value.coerceIn(0f, 1f),
            partial,
            true
        )
        drawContext.transform.translate(left, top)
        drawContext.transform.scale(scale, scale, pivot = Offset.Zero)
        drawPath(
            partial,
            brush = Brush.linearGradient(
                listOf(Color(0xFFFFFFFF), Color(0xFFB8D9FF), Color(0xFFE7D9FF)),
                start = Offset(15f, 10f),
                end = Offset(330f, 120f)
            ),
            style = Stroke(
                width = 5.4f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun SetupOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(17.dp))
            .background(if (selected) Color(0x2B9CCBFF) else Color(0x12FFFFFF))
            .border(
                1.dp,
                if (selected) Color(0xAA9CCBFF) else Color(0x25FFFFFF),
                RoundedCornerShape(17.dp)
            )
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .pointerInput(selected) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.pressed }) {
                            // Click handling is supplied by the outer clickable modifier below.
                        }
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        androidx.compose.foundation.clickable(onClick = onClick)
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(
            if (selected) "✓" else "○",
            color = if (selected) Color(0xFFB8D9FF) else Color(0xFF718096),
            fontSize = 17.sp
        )
    }
}

@Composable
private fun SetupSegment(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier.height(43.dp)
            .clip(CircleShape)
            .background(if (selected) Color(0xFFEAF3FF) else Color(0x16FFFFFF))
            .border(
                1.dp,
                if (selected) Color.White else Color(0x30FFFFFF),
                CircleShape
            )
            .pointerInput(selected) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.pressed }) onClick()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Color(0xFF142033) else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SetupToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(19.dp))
            .background(Color(0x16FFFFFF))
            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(19.dp))
            .padding(15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color(0xFF9EADC2), fontSize = 11.sp, lineHeight = 16.sp)
        }
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun SetupTextAction(label: String, onClick: () -> Unit) {
    Box(
        Modifier.height(48.dp).clip(CircleShape)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.pressed }) onClick()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color(0xFFB8D9FF), fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
