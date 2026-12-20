package com.wippix.launcher

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Apple iOS-style Setup Assistant for Wippix Launcher (Christmas Edition):
 * 0. Iconic Apple multi-language "hello" screen with swipe-up / tap entry
 * 1. Christmas Edition add-ons (Snowfall, Holiday Glow, Christmas Aurora Wallpaper)
 * 2. Appearance, Dynamic Island & Icon Style
 * 3. Wallpaper selection (Christmas Aurora, Wippix Pearl, Photos, or Keep Current)
 * 4. Wippix Connect (Pair with Wippix Desktop)
 * 5. Apple-style Data & Privacy confirmation -> Enter Wippix
 */
@Composable
internal fun SetupWizardOverlay(
    version: String,
    onPickWallpaper: () -> Unit,
    onChooseBuiltinWallpaper: () -> Unit,
    onKeepCurrentWallpaper: () -> Unit,
    onFinished: (String, String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }

    DisposableEffect(view) {
        val controller = runCatching {
            val window = context.findActivity()?.window
            if (window != null) WindowCompat.getInsetsController(window, view) else null
        }.getOrNull()
        runCatching {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { runCatching { controller?.show(WindowInsetsCompat.Type.systemBars()) } }
    }

    var step by remember { mutableIntStateOf(0) }
    var christmasEnabled by remember { mutableStateOf(prefs.getBoolean(WippixChristmasPrefs.KEY_ENABLED, true)) }
    var christmasSnow by remember { mutableStateOf(prefs.getBoolean(WippixChristmasPrefs.KEY_SNOW, true)) }
    var christmasLights by remember { mutableStateOf(prefs.getBoolean(WippixChristmasPrefs.KEY_LIGHTS, true)) }
    var themeChoice by remember { mutableStateOf("Light") }
    var iconChoice by remember { mutableStateOf("Wippix iOS-inspired appearance") }
    var islandEnabled by remember { mutableStateOf(true) }
    var wallpaperChoice by remember { mutableStateOf("Christmas Aurora") }
    var connectCode by remember { mutableStateOf(WippixConnectManager.getOrCreateCode(context)) }
    var finishTriggered by remember { mutableStateOf(false) }

    val greetings = remember { listOf("hello", "hola", "bonjour", "ciao", "salut", "hallo") }
    var greetingIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(step) {
        if (step == 0) {
            while (true) {
                delay(2100L)
                greetingIndex = (greetingIndex + 1) % greetings.size
            }
        }
    }

    fun applyChristmasWallpaper() {
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = generateChristmasWallpaperBitmap()
                    val file = File(context.filesDir, "wippix-christmas-wallpaper.png")
                    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 96, it) }
                    bmp.recycle()
                    prefs.edit()
                        .putString("custom_wallpaper_path", file.absolutePath)
                        .remove("custom_wallpaper_uri")
                        .apply()
                }
            }
        }
    }

    fun completeSetup() {
        if (finishTriggered) return
        finishTriggered = true
        WippixHaptics.confirm(view)
        prefs.edit()
            .putBoolean("terms_accepted", true)
            .putBoolean(WippixChristmasPrefs.KEY_ENABLED, christmasEnabled)
            .putBoolean(WippixChristmasPrefs.KEY_SNOW, christmasSnow)
            .putBoolean(WippixChristmasPrefs.KEY_LIGHTS, christmasLights)
            .apply()
        if (wallpaperChoice == "Christmas Aurora") {
            applyChristmasWallpaper()
        }
        onFinished(iconChoice, themeChoice, islandEnabled)
    }

    val isDarkStep = themeChoice == "Dark" && step > 0
    val bgBrush = when {
        step == 0 -> Brush.verticalGradient(
            listOf(Color(0xFF0A1628), Color(0xFF132D4F), Color(0xFF1D4E7A), Color(0xFF0D1B2E))
        )
        isDarkStep -> Brush.verticalGradient(listOf(Color(0xFF0B0D14), Color(0xFF121622)))
        else -> Brush.verticalGradient(listOf(Color(0xFFF6F7FB), Color(0xFFEEF2F8)))
    }
    val primaryText = if (step == 0 || isDarkStep) Color.White else Color(0xFF111318)
    val secondaryText = if (step == 0 || isDarkStep) Color(0xB8FFFFFF) else Color(0xFF5B616E)
    val cardBg = if (isDarkStep) Color(0xFF1A1F2C) else Color.White
    val cardBorder = if (isDarkStep) Color(0x28FFFFFF) else Color(0x16000000)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            .then(
                if (step == 0) {
                    Modifier.pointerInput(Unit) {
                        var drag = 0f
                        detectVerticalDragGestures(
                            onVerticalDrag = { _, amount -> drag += amount },
                            onDragEnd = {
                                if (drag < -48.dp.toPx()) {
                                    WippixHaptics.confirm(view)
                                    step = 1
                                }
                                drag = 0f
                            },
                            onDragCancel = { drag = 0f }
                        )
                    }
                } else Modifier
            )
    ) {
        // Gentle falling snow during the Christmas Setup experience
        if (christmasEnabled && christmasSnow) {
            WippixChristmasSnowOverlay(enabled = true, flakeCount = 36)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar (Apple minimal Back button on steps 1+)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (step > 0) {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .clickable {
                                WippixHaptics.tap(view)
                                step = (step - 1).coerceAtLeast(0)
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ChevronLeft, "Back", tint = Color(0xFF007AFF), modifier = Modifier.size(22.dp))
                        Text("Back", color = Color(0xFF007AFF), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                if (step > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in 1..5) {
                            Box(
                                Modifier
                                    .size(if (i == step) 7.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(if (i == step) Color(0xFF007AFF) else secondaryText.copy(alpha = 0.28f))
                            )
                        }
                    }
                }
            }

            // Main animated step content
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val forward = targetState >= initialState
                    (fadeIn(WippixSprings.setupPage()) +
                        slideInHorizontally(WippixSprings.setupPage()) { if (forward) it / 5 else -it / 5 })
                        .togetherWith(
                            fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(180)) { if (forward) -it / 6 else it / 6 }
                        )
                },
                label = "apple-setup-step"
            ) { currentStep ->
                when (currentStep) {
                    0 -> {
                        // Iconic Apple "hello" Welcome Screen
                        Column(
                            Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Spacer(Modifier.weight(1f))
                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x28FFFFFF))
                                    .border(0.8.dp, Color(0x48FFFFFF), CircleShape)
                                    .padding(horizontal = 14.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    "WIPPIX $version · CHRISTMAS EDITION",
                                    color = Color(0xFFE0F2FE),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.6.sp
                                )
                            }
                            Spacer(Modifier.height(22.dp))
                            AnimatedContent(
                                targetState = greetings[greetingIndex],
                                transitionSpec = {
                                    (fadeIn(tween(420)) + scaleIn(initialScale = 0.92f, animationSpec = WippixSprings.setupPage()))
                                        .togetherWith(fadeOut(tween(260)) + scaleOut(targetScale = 1.06f))
                                },
                                label = "apple-hello-word"
                            ) { word ->
                                Text(
                                    text = word,
                                    color = Color.White,
                                    fontSize = 68.sp,
                                    fontWeight = FontWeight.Light,
                                    fontFamily = FontFamily.Serif,
                                    fontStyle = FontStyle.Italic,
                                    letterSpacing = (-1.5).sp
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Liquid Glass · iOS 27 Lock Screen · Wippix Connect",
                                color = Color(0xBBFFFFFF),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.weight(1.2f))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF007AFF))
                                    .clickable {
                                        WippixHaptics.confirm(view)
                                        step = 1
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Get Started", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("Swipe up to open", color = Color(0x88FFFFFF), fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                        }
                    }

                    1 -> {
                        // Step 1: Christmas Edition Add-Ons
                        SetupStepScaffold(
                            icon = Icons.Default.AcUnit,
                            iconTint = Color(0xFF38BDF8),
                            title = "Christmas Edition",
                            subtitle = "Bring winter magic to Wippix Launcher. You can customize or turn these off anytime in Settings.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Continue",
                            onCta = {
                                WippixHaptics.tap(view)
                                step = 2
                            }
                        ) {
                            AppleSetupCard(cardBg, cardBorder) {
                                AppleSetupToggleRow(
                                    title = "Christmas Mode",
                                    subtitle = "Enable festive holiday experience",
                                    checked = christmasEnabled,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onCheckedChange = { christmasEnabled = it }
                                )
                                AppleSetupDivider(cardBorder)
                                AppleSetupToggleRow(
                                    title = "Falling Snowfall",
                                    subtitle = "Smooth 60fps snow on Home & Lock Screen",
                                    checked = christmasSnow,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onCheckedChange = { christmasSnow = it; if (it) christmasEnabled = true }
                                )
                                AppleSetupDivider(cardBorder)
                                AppleSetupToggleRow(
                                    title = "Holiday Glow Lights",
                                    subtitle = "Subtle frosted bokeh lights along top edge",
                                    checked = christmasLights,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onCheckedChange = { christmasLights = it; if (it) christmasEnabled = true }
                                )
                            }
                        }
                    }

                    2 -> {
                        // Step 2: Apple-style Appearance & Dynamic Island
                        SetupStepScaffold(
                            icon = Icons.Default.Palette,
                            iconTint = Color(0xFF007AFF),
                            title = "Appearance",
                            subtitle = "Select a Light or Dark look for Wippix Settings and configure Dynamic Island.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Continue",
                            onCta = {
                                WippixHaptics.tap(view)
                                step = 3
                            }
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                listOf(
                                    Triple("Light", Icons.Default.LightMode, Color(0xFFF3F6FC)),
                                    Triple("Dark", Icons.Default.DarkMode, Color(0xFF151926))
                                ).forEach { (label, icon, previewBg) ->
                                    val selected = themeChoice == label
                                    Column(
                                        Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(cardBg)
                                            .border(if (selected) 2.dp else 1.dp, if (selected) Color(0xFF007AFF) else cardBorder, RoundedCornerShape(20.dp))
                                            .clickable {
                                                WippixHaptics.tick(view)
                                                themeChoice = label
                                            }
                                            .padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .height(82.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(previewBg)
                                                .border(1.dp, Color(0x22000000), RoundedCornerShape(14.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(icon, null, tint = if (label == "Light") Color(0xFFFF9F0A) else Color(0xFF7DD3FC), modifier = Modifier.size(32.dp))
                                        }
                                        Text(label, color = primaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            AppleSetupCard(cardBg, cardBorder) {
                                AppleSetupToggleRow(
                                    title = "Dynamic Island",
                                    subtitle = "Compact music pill & live notifications",
                                    checked = islandEnabled,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onCheckedChange = { islandEnabled = it }
                                )
                                AppleSetupDivider(cardBorder)
                                AppleSetupToggleRow(
                                    title = "Crisp iOS 27 Icons",
                                    subtitle = "Sharp high-res iOS-style system icons",
                                    checked = iconChoice != "Keep Current Icons",
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onCheckedChange = {
                                        iconChoice = if (it) "Wippix iOS-inspired appearance" else "Keep Current Icons"
                                    }
                                )
                            }
                        }
                    }

                    3 -> {
                        // Step 3: Wallpaper Choice
                        SetupStepScaffold(
                            icon = Icons.Default.Wallpaper,
                            iconTint = Color(0xFF5856D6),
                            title = "Choose Wallpaper",
                            subtitle = "Every wallpaper now supports real-time 120fps Liquid Glass refraction.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Continue",
                            onCta = {
                                WippixHaptics.tap(view)
                                step = 4
                            }
                        ) {
                            AppleSetupCard(cardBg, cardBorder) {
                                val options = listOf(
                                    Triple("Christmas Aurora", "Festive midnight aurora & snowy pines", Icons.Default.AcUnit),
                                    Triple("Wippix Pearl", "Built-in luminous glass backdrop", Icons.Default.AutoAwesome),
                                    Triple("Choose Photo", "Pick any image from your gallery", Icons.Default.PhotoLibrary),
                                    Triple("Keep Current Wallpaper", "Use your existing Android wallpaper", Icons.Default.Smartphone)
                                )
                                options.forEachIndexed { idx, (title, sub, icon) ->
                                    val selected = wallpaperChoice == title
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                WippixHaptics.tick(view)
                                                wallpaperChoice = title
                                                when (title) {
                                                    "Christmas Aurora" -> applyChristmasWallpaper()
                                                    "Wippix Pearl" -> onChooseBuiltinWallpaper()
                                                    "Choose Photo" -> onPickWallpaper()
                                                    "Keep Current Wallpaper" -> onKeepCurrentWallpaper()
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(icon, null, tint = Color(0xFF007AFF), modifier = Modifier.size(22.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(title, color = primaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                            Text(sub, color = secondaryText, fontSize = 12.sp)
                                        }
                                        if (selected) {
                                            Icon(Icons.Default.Check, null, tint = Color(0xFF007AFF), modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    if (idx < options.lastIndex) AppleSetupDivider(cardBorder)
                                }
                            }
                        }
                    }

                    4 -> {
                        // Step 4: Wippix Connect (Phone <-> Desktop)
                        SetupStepScaffold(
                            icon = Icons.Default.Computer,
                            iconTint = Color(0xFF34C759),
                            title = "Wippix Connect",
                            subtitle = "Pair Wippix Launcher with Wippix Desktop on your PC to send live messages, links, and pings between devices.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Continue",
                            onCta = {
                                WippixHaptics.tap(view)
                                step = 5
                            }
                        ) {
                            AppleSetupCard(cardBg, cardBorder) {
                                Column(
                                    Modifier.fillMaxWidth().padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("YOUR PAIRING CODE", color = secondaryText, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                                    Text(connectCode, color = Color(0xFF007AFF), fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                    Text(
                                        "Open Wippix Connect in Wippix Desktop and enter this code anytime to start messaging.",
                                        color = secondaryText,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        // Step 5: Apple Data & Privacy -> Finish
                        SetupStepScaffold(
                            icon = Icons.Default.VerifiedUser,
                            iconTint = Color(0xFF007AFF),
                            title = "Data & Privacy",
                            subtitle = "Wippix Launcher runs locally on your device. Your apps, wallpapers, and layout never leave your phone unless you use Wippix Connect.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Welcome to Wippix",
                            onCta = { completeSetup() }
                        ) {
                            AppleSetupCard(cardBg, cardBorder) {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Lock, null, tint = Color(0xFF34C759), modifier = Modifier.size(20.dp))
                                        Text("100% Local Launcher & Settings", color = primaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Link, null, tint = Color(0xFF007AFF), modifier = Modifier.size(20.dp))
                                        Text("Optional Wippix Connect Phone ↔ PC Messaging", color = primaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.AcUnit, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                                        Text("Christmas Edition Ready", color = primaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupStepScaffold(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    primaryText: Color,
    secondaryText: Color,
    ctaLabel: String,
    onCta: () -> Unit,
    body: @Composable () -> Unit
) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text(
                title,
                color = primaryText,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                letterSpacing = (-0.6).sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                subtitle,
                color = secondaryText,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Spacer(Modifier.height(24.dp))
            body()
            Spacer(Modifier.height(20.dp))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF007AFF))
                .clickable(onClick = onCta),
            contentAlignment = Alignment.Center
        ) {
            Text(ctaLabel, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun AppleSetupCard(
    cardBg: Color,
    cardBorder: Color,
    content: @Composable () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
    ) {
        content()
    }
}

@Composable
private fun AppleSetupDivider(color: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.7.dp)
            .background(color)
    )
}

@Composable
private fun AppleSetupToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = primaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = secondaryText, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF34C759)
            )
        )
    }
}
