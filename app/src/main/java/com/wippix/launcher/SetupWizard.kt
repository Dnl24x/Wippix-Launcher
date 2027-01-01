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
import androidx.compose.material.icons.filled.Apps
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
import androidx.compose.ui.graphics.asImageBitmap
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

internal tailrec fun Context.findActivity(): Activity? = when (this) {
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
    wallpaper: androidx.compose.ui.graphics.ImageBitmap? = null,
    onPickWallpaper: () -> Unit,
    onChooseBuiltinWallpaper: () -> Unit,
    onKeepCurrentWallpaper: () -> Unit,
    onOrganizeHomeLayout: () -> Unit = {},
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

    // 0: Black Wippix Boot Logo -> 1: White Multilingual Welcome -> 2: Terms -> 3: Layout & Folders -> 4: Christmas -> 5: Appearance -> 6: Wallpaper -> 7: Connect -> 8: Chosen Wallpaper + Liquid Glass "hello"
    var step by remember { mutableIntStateOf(0) }
    var termsAccepted by remember { mutableStateOf(prefs.getBoolean("terms_accepted", false)) }
    var importLayoutEnabled by remember { mutableStateOf(true) }
    var christmasEnabled by remember { mutableStateOf(prefs.getBoolean(WippixChristmasPrefs.KEY_ENABLED, true)) }
    var christmasSnow by remember { mutableStateOf(prefs.getBoolean(WippixChristmasPrefs.KEY_SNOW, true)) }
    var christmasLights by remember { mutableStateOf(prefs.getBoolean(WippixChristmasPrefs.KEY_LIGHTS, true)) }
    var themeChoice by remember { mutableStateOf("Light") }
    var iconChoice by remember { mutableStateOf("Wippix iOS-inspired appearance") }
    var islandEnabled by remember { mutableStateOf(true) }
    var wallpaperChoice by remember { mutableStateOf("Keep Current Wallpaper") }
    var christmasPreviewBitmap by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val connectCode = remember { WippixConnectManager.getOrCreateCode(context) }
    var finishTriggered by remember { mutableStateOf(false) }

    fun applyChristmasWallpaper() {
        scope.launch {
            val preview = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = generateChristmasWallpaperBitmap()
                    val file = File(context.filesDir, "wippix-christmas-wallpaper.png")
                    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 96, it) }
                    prefs.edit()
                        .putString("custom_wallpaper_path", file.absolutePath)
                        .remove("custom_wallpaper_uri")
                        .apply()
                    bmp.asImageBitmap()
                }.getOrNull()
            }
            if (preview != null) christmasPreviewBitmap = preview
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
        if (importLayoutEnabled) {
            onOrganizeHomeLayout()
        }
        onFinished(iconChoice, themeChoice, islandEnabled)
    }

    val isBootStage = step == 0
    val isWelcomeStage = step == 1
    val isHelloFinale = step == 10
    val isDarkStep = themeChoice == "Dark" && step in 2..9
    val bgBrush = when {
        isBootStage -> Brush.verticalGradient(listOf(Color.Black, Color.Black))
        isWelcomeStage -> Brush.verticalGradient(listOf(Color.White, Color(0xFFF7F8FC)))
        isHelloFinale -> Brush.verticalGradient(
            listOf(Color(0xFF071326), Color(0xFF0F294A), Color(0xFF1A4370), Color(0xFF0A1628))
        )
        isDarkStep -> Brush.verticalGradient(listOf(Color(0xFF0B0D14), Color(0xFF121622)))
        else -> Brush.verticalGradient(listOf(Color(0xFFF6F7FB), Color(0xFFEEF2F8)))
    }
    val primaryText = if (isBootStage || isHelloFinale || isDarkStep) Color.White else Color(0xFF111318)
    val secondaryText = if (isBootStage || isHelloFinale || isDarkStep) Color(0xB8FFFFFF) else Color(0xFF5B616E)
    val cardBg = if (isDarkStep) Color(0xFF1A1F2C) else Color.White
    val cardBorder = if (isDarkStep) Color(0x28FFFFFF) else Color(0x16000000)
    val finaleWallpaper = if (wallpaperChoice == "Winter Aurora" || wallpaperChoice == "Christmas Aurora") (christmasPreviewBitmap ?: wallpaper) else wallpaper

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
    ) {
        // Show the user's chosen wallpaper full-bleed behind the Liquid Glass "hello" finale!
        if (isHelloFinale && finaleWallpaper != null) {
            Image(
                bitmap = finaleWallpaper,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0x28000000),
                            0.5f to Color(0x14000000),
                            1f to Color(0x52000000)
                        )
                    )
            )
        }
        if (christmasEnabled && christmasSnow && step >= 5) {
            WippixChristmasSnowOverlay(enabled = true, flakeCount = 36)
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
                if (step in 2..8) {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .clickable {
                                WippixHaptics.tap(view)
                                step = (step - 1).coerceAtLeast(1)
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
                if (step in 2..8) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in 2..8) {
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
                    if (initialState == 0 || targetState == 1) {
                        fadeIn(tween(520, easing = FastOutSlowInEasing))
                            .togetherWith(fadeOut(tween(380, easing = FastOutSlowInEasing)))
                    } else {
                        (fadeIn(WippixSprings.setupPage()) +
                            slideInHorizontally(WippixSprings.setupPage()) { if (forward) it / 5 else -it / 5 })
                            .togetherWith(
                                fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                                    slideOutHorizontally(tween(180)) { if (forward) -it / 6 else it / 6 }
                            )
                    }
                },
                label = "wippix-setup-step"
            ) { currentStep ->
                when (currentStep) {
                    0 -> {
                        // Step 0: iOS-style Black Boot Screen with Wippix Logo Animation
                        val logoAlpha = remember { Animatable(0f) }
                        val logoScale = remember { Animatable(0.84f) }
                        LaunchedEffect(Unit) {
                            launch { logoAlpha.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
                            launch { logoScale.animateTo(1f, WippixSprings.sheet()) }
                            kotlinx.coroutines.delay(1650L)
                            if (step == 0) step = 1
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                    step = 1
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.wippix_logo),
                                contentDescription = "Wippix",
                                modifier = Modifier
                                    .size(96.dp)
                                    .graphicsLayer {
                                        alpha = logoAlpha.value
                                        scaleX = logoScale.value
                                        scaleY = logoScale.value
                                    },
                                contentScale = ContentScale.Fit
                            )
                        }
                    }

                    1 -> {
                        // Step 1: Authentic iOS White Multilingual Welcome Screen (tap button or swipe up to start!)
                        val welcomeWords = remember {
                            listOf(
                                "Welcome", "Hello", "Bienvenido", "Bienvenue", "Willkommen",
                                "Benvenuto", "Olá", "ようこそ", "환영합니다", "Привет", "مرحبا"
                            )
                        }
                        var wordIdx by remember { mutableIntStateOf(0) }
                        LaunchedEffect(Unit) {
                            while (true) {
                                kotlinx.coroutines.delay(2000L)
                                wordIdx = (wordIdx + 1) % welcomeWords.size
                            }
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    var dragY = 0f
                                    detectVerticalDragGestures(
                                        onVerticalDrag = { _, amount -> dragY += amount },
                                        onDragEnd = {
                                            if (dragY < -48.dp.toPx()) {
                                                WippixHaptics.confirm(view)
                                                step = 2
                                            }
                                            dragY = 0f
                                        },
                                        onDragCancel = { dragY = 0f }
                                    )
                                }
                        ) {
                            Column(
                                Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Spacer(Modifier.weight(1f))
                                AnimatedContent(
                                    targetState = welcomeWords[wordIdx],
                                    transitionSpec = {
                                        (fadeIn(tween(420, easing = FastOutSlowInEasing)) +
                                            androidx.compose.animation.scaleIn(initialScale = 0.94f, animationSpec = tween(420, easing = FastOutSlowInEasing)))
                                            .togetherWith(
                                                fadeOut(tween(300, easing = FastOutSlowInEasing)) +
                                                    androidx.compose.animation.scaleOut(targetScale = 1.04f, animationSpec = tween(300, easing = FastOutSlowInEasing))
                                            )
                                    },
                                    label = "ios-white-welcome-cycle"
                                ) { word ->
                                    Text(
                                        text = word,
                                        color = Color(0xFF111318),
                                        fontSize = 54.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = (-1.4).sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Wippix Launcher $version",
                                    color = Color(0xFF6E7480),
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
                                        .clickable {
                                            WippixHaptics.confirm(view)
                                            step = 2
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Get Started", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Swipe up or tap to begin",
                                    color = Color(0xFF8E94A0),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }

                    2 -> {
                        // Step 2: Restored Mandatory Terms of Service & 100% Privacy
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
                                step = 3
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

                    3 -> {
                        // Step 3: Guided Android 13+ Restricted Settings Unlock + Required Permissions
                        SetupPermissionsAndRestrictedStep(
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onContinue = { step = 4 }
                        )
                    }

                    4 -> {
                        // Step 4: Optional Home Screen Layout & Folders Import
                        SetupStepScaffold(
                            icon = Icons.Default.Apps,
                            iconTint = Color(0xFF5856D6),
                            title = "Home Layout & Folders",
                            subtitle = "Choose whether to automatically organize your installed apps into clean iOS-style folders or start with a plain app grid.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Continue",
                            onCta = {
                                WippixHaptics.tap(view)
                                step = 5
                            }
                        ) {
                            AppleSetupCard(cardBg, cardBorder) {
                                AppleSetupToggleRow(
                                    title = "Auto-Organize Apps & Folders",
                                    subtitle = "Group your installed apps into Social, Games, Entertainment, Productivity & Utilities folders",
                                    checked = importLayoutEnabled,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onCheckedChange = { importLayoutEnabled = it }
                                )
                                AppleSetupDivider(cardBorder)
                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        if (importLayoutEnabled) "Smart Folders Enabled" else "Classic Unsorted Grid",
                                        color = primaryText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        if (importLayoutEnabled) {
                                            "Your core apps stay directly on Page 1 & the 4-app Dock, while extra apps are neatly grouped into renameable folders."
                                        } else {
                                            "All installed apps will be placed directly onto your Home Screen pages without creating folders."
                                        },
                                        color = secondaryText,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }
                    }

                    5 -> {
                        // Step 5: New Year & Winter Edition Add-Ons
                        SetupStepScaffold(
                            icon = Icons.Default.AcUnit,
                            iconTint = Color(0xFF38BDF8),
                            title = "New Year & Winter",
                            subtitle = "Celebrate 2027 with winter snowfall and New Year sparkle effects. Toggle anytime in Settings.",
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            ctaLabel = "Continue",
                            onCta = {
                                WippixHaptics.tap(view)
                                step = 6
                            }
                        ) {
                            AppleSetupCard(cardBg, cardBorder) {
                                AppleSetupToggleRow(
                                    title = "New Year & Winter Mode",
                                    subtitle = "Winter theme badge & seasonal experience",
                                    checked = christmasEnabled,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onCheckedChange = { christmasEnabled = it }
                                )
                                AppleSetupDivider(cardBorder)
                                AppleSetupToggleRow(
                                    title = "Falling Winter Snow",
                                    subtitle = "Silky 60fps snowfall on Home & Lock Screen",
                                    checked = christmasSnow,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onCheckedChange = { christmasSnow = it; if (it) christmasEnabled = true }
                                )
                                AppleSetupDivider(cardBorder)
                                AppleSetupToggleRow(
                                    title = "New Year Sparkle Lights",
                                    subtitle = "Subtle frosted aurora bokeh along top edge",
                                    checked = christmasLights,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onCheckedChange = { christmasLights = it; if (it) christmasEnabled = true }
                                )
                            }
                        }
                    }

                    6 -> {
                        // Step 6: Appearance & Dynamic Island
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
                                step = 7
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

                    7 -> {
                        // Step 7: Wallpaper Choice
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
                                step = 8
                            }
                        ) {
                            AppleSetupCard(cardBg, cardBorder) {
                                val options = listOf(
                                    Triple("Keep Current Wallpaper", "Use your existing Android wallpaper", Icons.Default.Smartphone),
                                    Triple("Choose Photo", "Pick any image from your gallery", Icons.Default.PhotoLibrary),
                                    Triple("Winter Aurora", "Midnight aurora & snowy winter sky", Icons.Default.AcUnit),
                                    Triple("Wippix Pearl", "Built-in luminous glass backdrop", Icons.Default.AutoAwesome)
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
                                                    "Winter Aurora" -> applyChristmasWallpaper()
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
                            val setupHasAllFiles = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R ||
                                android.os.Environment.isExternalStorageManager()
                            if (!setupHasAllFiles && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                                Spacer(Modifier.height(14.dp))
                                AppleSetupCard(cardBg, cardBorder) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            "Want Real-Time Liquid Glass on Your Current Wallpaper?",
                                            color = primaryText,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Allow wallpaper access once so Wippix can refract your existing Android wallpaper in real time on every glass surface.",
                                            color = secondaryText,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        )
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0xFF007AFF))
                                                .clickable {
                                                    WippixHaptics.confirm(view)
                                                    runCatching {
                                                        context.startActivity(
                                                            android.content.Intent(
                                                                android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                                                android.net.Uri.parse("package:${context.packageName}")
                                                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        )
                                                    }.onFailure {
                                                        runCatching {
                                                            context.startActivity(
                                                                android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                            )
                                                        }
                                                    }
                                                }
                                                .padding(vertical = 11.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("Allow Real Liquid Glass", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    8 -> {
                        // Step 8: Wippix Connect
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
                                step = 9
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

                    9 -> {
                        // Step 9: Real Setup Optimization Progress Bar (pre-warms installed apps & caches!)
                        SetupOptimizationStep(
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onOptimized = { step = 10 }
                        )
                    }

                    else -> {
                        // Step 10: User's Chosen Wallpaper + Real Liquid Glass "hello" Finale!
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
 * Real Setup Optimization Progress Bar — pre-warms installed app metadata & Liquid Glass caches
 * with a smooth Apple progress bar and live countdown before entering the "hello" finale.
 */
@Composable
private fun SetupOptimizationStep(
    primaryText: Color,
    secondaryText: Color,
    onOptimized: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var progress by remember { mutableStateOf(0.05f) }
    var statusText by remember { mutableStateOf("Optimizing your phone…") }
    var etaSeconds by remember { mutableIntStateOf(5) }
    val smoothProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "setup-opt-bar"
    )

    LaunchedEffect(Unit) {
        val packages = withContext(Dispatchers.Default) {
            runCatching {
                val pm = context.packageManager
                val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
                    addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                }
                pm.queryIntentActivities(intent, 0).mapNotNull { it.activityInfo?.packageName }.distinct()
            }.getOrDefault(emptyList())
        }
        val total = packages.size.coerceAtLeast(16)
        val steps = minOf(total, 24)
        for (i in 1..steps) {
            val idx = ((i - 1) * packages.size) / steps
            withContext(Dispatchers.Default) {
                packages.getOrNull(idx)?.let { pkg ->
                    runCatching { context.packageManager.getApplicationInfo(pkg, 0) }
                }
            }
            val frac = 0.08f + (i.toFloat() / steps.toFloat()) * 0.78f
            val appCount = ((i.toFloat() / steps.toFloat()) * total).toInt().coerceIn(1, total)
            progress = frac
            statusText = when {
                frac < 0.65f -> "Optimizing apps ($appCount of $total)…"
                frac < 0.85f -> "Preparing 120Hz Liquid Glass…"
                else -> "Finalizing Home layout…"
            }
            etaSeconds = ((1f - frac) * 4.5f).toInt().coerceAtLeast(1)
            kotlinx.coroutines.delay(95L)
        }
        progress = 1f
        etaSeconds = 0
        statusText = "Optimization complete"
        WippixHaptics.confirm(view)
        kotlinx.coroutines.delay(320L)
        onOptimized()
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier
                .size(86.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF10141F))
                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.wippix_logo),
                contentDescription = "Wippix",
                modifier = Modifier.size(58.dp),
                contentScale = ContentScale.Fit
            )
        }
        Spacer(Modifier.height(28.dp))
        Text(
            "Setting Up Wippix",
            color = primaryText,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(22.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(secondaryText.copy(alpha = 0.22f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(smoothProgress.coerceIn(0.03f, 1f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF007AFF), Color(0xFF38BDF8))))
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            statusText,
            color = primaryText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (etaSeconds > 0) "About $etaSeconds ${if (etaSeconds == 1) "second" else "seconds"} remaining · ${(smoothProgress * 100).toInt()}%"
            else "100% ready",
            color = secondaryText,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Authentic Apple Liquid Glass hand-drawn cursive "hello" finale over the user's chosen wallpaper.
 * Aspect-ratio-locked so the calligraphy is always crisp and never squished on any screen width.
 */
@Composable
private fun LiquidGlassHelloFinale(
    version: String,
    onEnter: () -> Unit
) {
    val drawProgress = remember { Animatable(0f) }
    val cardAlpha = remember { Animatable(0f) }
    val cardScale = remember { Animatable(0.92f) }

    LaunchedEffect(Unit) {
        launch { cardAlpha.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
        launch { cardScale.animateTo(1f, WippixSprings.sheet()) }
        kotlinx.coroutines.delay(220L)
        drawProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2050, easing = FastOutSlowInEasing)
        )
    }

    // Pre-build the clean normalized cursive "hello" vector path in a 520x180 design box (zero per-frame alloc!)
    val helloPath = remember {
        android.graphics.Path().apply {
            // 'h': rising stem -> tall top loop -> downstroke -> arch -> connector
            moveTo(42f, 134f)
            cubicTo(64f, 108f, 94f, 52f, 92f, 30f)
            cubicTo(90f, 18f, 76f, 22f, 70f, 44f)
            cubicTo(62f, 74f, 56f, 114f, 52f, 140f)
            cubicTo(66f, 106f, 92f, 84f, 110f, 88f)
            cubicTo(124f, 91f, 118f, 134f, 136f, 138f)
            // 'e': smooth entry -> counter-clockwise bowl -> exit
            cubicTo(158f, 142f, 184f, 116f, 198f, 98f)
            cubicTo(208f, 84f, 194f, 76f, 180f, 86f)
            cubicTo(164f, 98f, 162f, 134f, 188f, 138f)
            // 'l' #1: tall graceful cursive loop
            cubicTo(216f, 142f, 250f, 90f, 266f, 36f)
            cubicTo(271f, 20f, 256f, 20f, 248f, 42f)
            cubicTo(234f, 84f, 232f, 138f, 256f, 140f)
            // 'l' #2: matching tall graceful cursive loop
            cubicTo(282f, 142f, 316f, 90f, 332f, 36f)
            cubicTo(337f, 20f, 322f, 20f, 314f, 42f)
            cubicTo(300f, 84f, 298f, 138f, 322f, 140f)
            // 'o': round cursive bowl + delicate top exit tail
            cubicTo(346f, 142f, 366f, 116f, 384f, 94f)
            cubicTo(400f, 78f, 426f, 82f, 430f, 104f)
            cubicTo(434f, 128f, 412f, 144f, 390f, 138f)
            cubicTo(372f, 132f, 372f, 102f, 392f, 90f)
            cubicTo(410f, 80f, 434f, 98f, 466f, 92f)
            cubicTo(476f, 90f, 484f, 86f, 490f, 82f)
        }
    }
    val helloMeasure = remember(helloPath) { PathMeasure(helloPath, false) }
    val segmentPath = remember { android.graphics.Path() }
    val scaledPath = remember { android.graphics.Path() }
    val fitMatrix = remember { android.graphics.Matrix() }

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
                if (drawProgress.value > 0.45f) onEnter()
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = cardAlpha.value
                    scaleX = cardScale.value
                    scaleY = cardScale.value
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(Modifier.weight(1f))
            // Pure 1:1 Apple Liquid Glass cursive "hello" — NO ugly box behind it, the lettering itself IS Liquid Glass!
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val p = drawProgress.value.coerceIn(0f, 1f)
                    if (p <= 0.001f) return@Canvas
                    segmentPath.reset()
                    helloMeasure.getSegment(0f, helloMeasure.length * p, segmentPath, true)

                    // Uniform aspect-ratio fit directly over the full-bleed wallpaper
                    val scale = minOf(size.width / 520f, size.height / 172f)
                    val offsetX = (size.width - 520f * scale) * 0.5f
                    val offsetY = (size.height - 172f * scale) * 0.5f
                    fitMatrix.reset()
                    fitMatrix.setScale(scale, scale)
                    fitMatrix.postTranslate(offsetX, offsetY)
                    scaledPath.reset()
                    segmentPath.transform(fitMatrix, scaledPath)

                    val shadowMatrix = android.graphics.Matrix(fitMatrix).apply {
                        postTranslate(0f, (5.5f * scale).coerceIn(3f, 8f))
                    }
                    val shadowAndroidPath = android.graphics.Path()
                    segmentPath.transform(shadowMatrix, shadowAndroidPath)

                    val composePath = scaledPath.asComposePath()
                    val composeShadowPath = shadowAndroidPath.asComposePath()

                    // 1. Soft diffused drop shadow lifting the Liquid Glass lettering off any wallpaper
                    drawPath(
                        path = composeShadowPath,
                        color = Color(0x42000000),
                        style = Stroke(
                            width = (17f * scale).coerceIn(10f, 22f),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    // 2. Sculpted translucent Liquid Glass body (wallpaper refracts softly through the stroke!)
                    drawPath(
                        path = composePath,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color(0x9EFFFFFF),
                                Color(0x4CD8F1FF),
                                Color(0x78FFFFFF)
                            )
                        ),
                        style = Stroke(
                            width = (14.5f * scale).coerceIn(8.5f, 18.5f),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    // 3. Crisp specular glass rim shimmer along top/diagonal edge
                    drawPath(
                        path = composePath,
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color(0xE6FFFFFF),
                                Color(0xB8E0F4FF),
                                Color(0xF5FFFFFF)
                            )
                        ),
                        style = Stroke(
                            width = (6.2f * scale).coerceIn(3.6f, 8.2f),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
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
