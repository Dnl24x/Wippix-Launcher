package com.wippix.launcher

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.PathMeasure
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.LightMode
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Apple + Wippix Desktop-matched Liquid Glass Setup Assistant for Wippix Launcher:
 * 0. Desktop-style Liquid Glass Welcome stage with animated glass emblem + Santa hat
 * 1. Mandatory Terms of Service, Independent Disclaimer & 100% Local Privacy
 * 2. Christmas Edition (Snowfall, Holiday Glow Lights, Christmas Aurora)
 * 3. Appearance, Dynamic Island & Crisp iOS 27 Icons
 * 4. Wallpaper selection
 * 5. Wippix Connect (Phone <-> Desktop pairing code)
 * 6. Liquid Glass Cursive "hello" Finale (stroke-drawn inside a luminous Liquid Glass capsule!)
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
    var termsAccepted by remember { mutableStateOf(prefs.getBoolean("terms_accepted", false)) }
    var christmasEnabled by remember { mutableStateOf(prefs.getBoolean(WippixChristmasPrefs.KEY_ENABLED, true)) }
    var christmasSnow by remember { mutableStateOf(prefs.getBoolean(WippixChristmasPrefs.KEY_SNOW, true)) }
    var christmasLights by remember { mutableStateOf(prefs.getBoolean(WippixChristmasPrefs.KEY_LIGHTS, true)) }
    var themeChoice by remember { mutableStateOf("Light") }
    var iconChoice by remember { mutableStateOf("Wippix iOS-inspired appearance") }
    var islandEnabled by remember { mutableStateOf(true) }
    var wallpaperChoice by remember { mutableStateOf("Christmas Aurora") }
    val connectCode = remember { WippixConnectManager.getOrCreateCode(context) }
    var finishTriggered by remember { mutableStateOf(false) }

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

    val isGlassStage = step == 0 || step == 6
    val isDarkStep = themeChoice == "Dark" && !isGlassStage
    val bgBrush = when {
        isGlassStage -> Brush.verticalGradient(
            listOf(Color(0xFF071326), Color(0xFF0F294A), Color(0xFF1A4370), Color(0xFF0A1628))
        )
        isDarkStep -> Brush.verticalGradient(listOf(Color(0xFF0B0D14), Color(0xFF121622)))
        else -> Brush.verticalGradient(listOf(Color(0xFFF6F7FB), Color(0xFFEEF2F8)))
    }
    val primaryText = if (isGlassStage || isDarkStep) Color.White else Color(0xFF111318)
    val secondaryText = if (isGlassStage || isDarkStep) Color(0xB8FFFFFF) else Color(0xFF5B616E)
    val cardBg = if (isDarkStep) Color(0xFF1A1F2C) else Color.White
    val cardBorder = if (isDarkStep) Color(0x28FFFFFF) else Color(0x16000000)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
    ) {
        if (christmasEnabled && christmasSnow) {
            WippixChristmasSnowOverlay(enabled = true, flakeCount = 40)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimal Apple top bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (step in 1..5) {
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
                if (step in 1..5) {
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
                label = "wippix-setup-step"
            ) { currentStep ->
                when (currentStep) {
                    0 -> {
                        // Step 0: Wippix Desktop-style Liquid Glass Welcome Stage!
                        val pulseInf = rememberInfiniteTransition(label = "welcome-glass-pulse")
                        val emblemScale by pulseInf.animateFloat(
                            initialValue = 0.97f,
                            targetValue = 1.03f,
                            animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                            label = "emblem-scale"
                        )
                        Column(
                            Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Spacer(Modifier.weight(0.7f))
                            LiquidGlassPanel(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(34.dp),
                                dockStyle = true,
                                cornerRadiusDp = 34f,
                                frostStrength = 0.22f,
                                refractionStrength = 1.38f
                            ) {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 22.dp, vertical = 28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .size(88.dp)
                                            .graphicsLayer { scaleX = emblemScale; scaleY = emblemScale },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            Modifier
                                                .size(78.dp)
                                                .clip(RoundedCornerShape(24.dp))
                                                .background(Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF0F172A))))
                                                .border(1.2.dp, Color(0x70FFFFFF), RoundedCornerShape(24.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Image(
                                                painter = painterResource(R.drawable.wippix_logo),
                                                contentDescription = "Wippix",
                                                modifier = Modifier.size(54.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                        }
                                        if (christmasEnabled) {
                                            WippixChristmasHat(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .offset(x = (-6).dp, y = (-8).dp)
                                                    .size(width = 38.dp, height = 32.dp)
                                                    .graphicsLayer { rotationZ = -18f }
                                            )
                                        }
                                    }
                                    Box(
                                        Modifier
                                            .clip(CircleShape)
                                            .background(Color(0x28FFFFFF))
                                            .border(0.8.dp, Color(0x48FFFFFF), CircleShape)
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            "WIPPIX LAUNCHER $version · CHRISTMAS EDITION",
                                            color = Color(0xFFE0F2FE),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.4.sp
                                        )
                                    }
                                    Text(
                                        "Welcome to Wippix.",
                                        color = Color.White,
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.8).sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        "Your Android phone, reimagined with real-time Liquid Glass, iOS 27 Lock Screen, Christmas Edition, and Wippix Connect.",
                                        color = Color(0xCCFFFFFF),
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                                    ) {
                                        listOf("Liquid Glass", "iOS 27 Lock", "Connect").forEach { chip ->
                                            Box(
                                                Modifier
                                                    .clip(CircleShape)
                                                    .background(Color(0x24FFFFFF))
                                                    .border(0.6.dp, Color(0x3CFFFFFF), CircleShape)
                                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                            ) {
                                                Text("✓ $chip", color = Color(0xFFE8F4FF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.weight(1f))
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
                                Text("Get Started →", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }

                    1 -> {
                        // Step 1: Restored Mandatory Terms of Service & 100% Privacy (in new Apple style!)
                        SetupStepScaffold(
                            icon = Icons.Default.Gavel,
                            iconTint = Color(0xFF007AFF),
                            title = "Terms & Privacy",
                            subtitle = "Zero tracking, zero ads. Review Wippix's Terms of Service and accept to continue.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Agree & Continue",
                            ctaEnabled = termsAccepted,
                            onCta = {
                                WippixHaptics.confirm(view)
                                prefs.edit().putBoolean("terms_accepted", true).apply()
                                step = 2
                            }
                        ) {
                            AppleSetupCard(cardBg, cardBorder) {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                        Icon(Icons.Default.Gavel, null, tint = Color(0xFF007AFF), modifier = Modifier.size(20.dp).padding(top = 2.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("Independent Project · Not Affiliated with Apple", color = primaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "Wippix Launcher is an independent, fan-made Android launcher built by Daniel (Dnl24x). It is NOT affiliated with, endorsed by, sponsored by, or connected to Apple Inc. All trademarks (including iOS, Apple, and Dynamic Island) belong to their respective owners.",
                                                color = secondaryText,
                                                fontSize = 12.sp,
                                                lineHeight = 17.sp
                                            )
                                        }
                                    }
                                    AppleSetupDivider(cardBorder)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                        Icon(Icons.Default.VerifiedUser, null, tint = Color(0xFF34C759), modifier = Modifier.size(20.dp).padding(top = 2.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("100% Local Privacy & No Data Selling", color = primaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "Your apps, wallpapers, notifications, and settings stay strictly on your device. Wippix Connect only sends messages you explicitly type to your chosen pairing room.",
                                                color = secondaryText,
                                                fontSize = 12.sp,
                                                lineHeight = 17.sp
                                            )
                                        }
                                    }
                                    AppleSetupDivider(cardBorder)
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                WippixHaptics.tick(view)
                                                termsAccepted = !termsAccepted
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("I accept the Terms of Service", color = primaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                            Text("Required to continue setup", color = secondaryText, fontSize = 11.sp)
                                        }
                                        Switch(
                                            checked = termsAccepted,
                                            onCheckedChange = {
                                                WippixHaptics.tick(view)
                                                termsAccepted = it
                                            },
                                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF34C759))
                                        )
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        // Step 2: Christmas Edition Add-Ons
                        SetupStepScaffold(
                            icon = Icons.Default.AcUnit,
                            iconTint = Color(0xFF38BDF8),
                            title = "Christmas Edition",
                            subtitle = "Bring winter magic to Wippix Launcher. Turn these on or off anytime in Settings.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Continue",
                            onCta = {
                                WippixHaptics.tap(view)
                                step = 3
                            }
                        ) {
                            AppleSetupCard(cardBg, cardBorder) {
                                AppleSetupToggleRow(
                                    title = "Christmas Mode",
                                    subtitle = "Festive Santa hat logo & winter experience",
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

                    3 -> {
                        // Step 3: Appearance & Dynamic Island
                        SetupStepScaffold(
                            icon = Icons.Default.Palette,
                            iconTint = Color(0xFF007AFF),
                            title = "Appearance",
                            subtitle = "Select Light or Dark Settings and configure Dynamic Island & icons.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Continue",
                            onCta = {
                                WippixHaptics.tap(view)
                                step = 4
                            }
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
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
                                                .height(78.dp)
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

                    4 -> {
                        // Step 4: Wallpaper Choice
                        SetupStepScaffold(
                            icon = Icons.Default.Wallpaper,
                            iconTint = Color(0xFF5856D6),
                            title = "Choose Wallpaper",
                            subtitle = "Every wallpaper supports real-time 120fps Liquid Glass refraction.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Continue",
                            onCta = {
                                WippixHaptics.tap(view)
                                step = 5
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

                    5 -> {
                        // Step 5: Wippix Connect
                        SetupStepScaffold(
                            icon = Icons.Default.Computer,
                            iconTint = Color(0xFF34C759),
                            title = "Wippix Connect",
                            subtitle = "Pair Wippix Launcher with Wippix Desktop on your PC to send live messages & pings.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Finish Setup →",
                            onCta = {
                                WippixHaptics.confirm(view)
                                step = 6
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
                                        "Enter this code in Wippix Desktop → 📱 Connect anytime to chat between phone & PC.",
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
                        // Step 6: Liquid Glass Cursive "hello" Finale (matched to Wippix Desktop!)
                        LiquidGlassHelloFinale(
                            version = version,
                            onEnter = { completeSetup() }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Authentic Apple Liquid Glass "hello" finale with multilingual crossfade & animated glass light-sweep.
 */
@Composable
private fun LiquidGlassHelloFinale(
    version: String,
    onEnter: () -> Unit
) {
    val greetings = remember { listOf("hello", "hola", "bonjour", "ciao", "hallo", "salut") }
    var greetingIndex by remember { mutableIntStateOf(0) }
    val enterScale = remember { Animatable(0.86f) }
    val enterAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        enterAlpha.animateTo(1f, animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        enterScale.animateTo(1f, animationSpec = WippixSprings.sheet())
    }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(2200L)
            greetingIndex = (greetingIndex + 1) % greetings.size
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "hello-shimmer")
    val shimmerProgress by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hello-shimmer-x"
    )

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var drag = 0f
                detectVerticalDragGestures(
                    onVerticalDrag = { _, amount -> drag += amount },
                    onDragEnd = {
                        if (drag < -42.dp.toPx()) onEnter()
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f }
                )
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (enterAlpha.value > 0.45f) onEnter()
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = enterAlpha.value
                    scaleX = enterScale.value
                    scaleY = enterScale.value
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(Modifier.weight(1f))
            LiquidGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp),
                shape = RoundedCornerShape(38.dp),
                dockStyle = true,
                cornerRadiusDp = 38f,
                frostStrength = 0.24f,
                refractionStrength = 1.48f
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    // Animated diagonal Liquid Glass specular light-sweep
                    Canvas(Modifier.fillMaxSize()) {
                        val sweepX = size.width * shimmerProgress
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.22f),
                                    Color(0x389AD8FF),
                                    Color.White.copy(alpha = 0.18f),
                                    Color.Transparent
                                ),
                                start = androidx.compose.ui.geometry.Offset(sweepX - size.width * 0.32f, 0f),
                                end = androidx.compose.ui.geometry.Offset(sweepX + size.width * 0.32f, size.height)
                            )
                        )
                    }
                    AnimatedContent(
                        targetState = greetings[greetingIndex],
                        transitionSpec = {
                            (fadeIn(tween(420, easing = FastOutSlowInEasing)) +
                                androidx.compose.animation.scaleIn(initialScale = 0.92f, animationSpec = tween(420, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    fadeOut(tween(300, easing = FastOutSlowInEasing)) +
                                        androidx.compose.animation.scaleOut(targetScale = 1.05f, animationSpec = tween(300, easing = FastOutSlowInEasing))
                                )
                        },
                        label = "hello-word-cycle"
                    ) { word ->
                        Box(contentAlignment = Alignment.Center) {
                            // Subtle luminous glow behind text
                            Text(
                                text = word,
                                color = Color(0x558BD5FF),
                                fontSize = 66.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = (-1.6).sp,
                                modifier = Modifier.offset(y = 2.dp)
                            )
                            Text(
                                text = word,
                                color = Color.White,
                                fontSize = 66.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = (-1.6).sp
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Wippix $version · Ready",
                color = Color(0xCCFFFFFF),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.weight(1.1f))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF007AFF))
                    .clickable(onClick = onEnter),
                contentAlignment = Alignment.Center
            ) {
                Text("Enter Wippix", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text("Swipe up or tap to begin", color = Color(0x88FFFFFF), fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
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
    ctaEnabled: Boolean = true,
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
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(
                title,
                color = primaryText,
                fontSize = 29.sp,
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
            Spacer(Modifier.height(22.dp))
            body()
            Spacer(Modifier.height(18.dp))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (ctaEnabled) Color(0xFF007AFF) else Color(0xFF007AFF).copy(alpha = 0.35f))
                .clickable(enabled = ctaEnabled, onClick = onCta),
            contentAlignment = Alignment.Center
        ) {
            Text(ctaLabel, color = Color.White.copy(alpha = if (ctaEnabled) 1f else 0.7f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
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
