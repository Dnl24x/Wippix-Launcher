package com.wippix.launcher

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Ground-Up Fullscreen Immersive Wippix OS Onboarding & Setup Experience:
 * - True edge-to-edge fullscreen presentation
 * - Public Beta / Work-In-Progress transparency notice
 * - Required Terms, Independent Project / Apple Non-Affiliation Disclaimer & 100% Local Privacy Pledge
 * - Real Discord OAuth2 Add-On syncing the user's role in the "Wippix Desktop" server
 * - Visual Wallpaper, Icon Style, Theme & Dynamic Island customization
 * - Quick Permissions hub before launching into Wippix OS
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
    val prefs = remember { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
    val isExistingUser = remember {
        prefs.getString("setup_completed_version", "").orEmpty().isNotBlank() ||
            !prefs.getString("custom_wallpaper_path", null).isNullOrBlank()
    }

    var step by remember { mutableIntStateOf(0) }
    var termsAccepted by remember { mutableStateOf(prefs.getBoolean("wippix_terms_v1_accepted", false)) }
    var wallpaperChoice by remember {
        mutableStateOf(if (isExistingUser) "Keep Current" else "Wippix Pearl")
    }
    var iconChoice by remember {
        mutableStateOf(prefs.getString("icon_appearance", "iOS 27 Glass").orEmpty().ifBlank { "iOS 27 Glass" })
    }
    var themeChoice by remember {
        mutableStateOf(prefs.getString("settings_theme", "System").orEmpty().ifBlank { "System" })
    }
    var islandEnabled by remember {
        mutableStateOf(prefs.getBoolean("dynamic_island_enabled", true))
    }

    LaunchedEffect(Unit) {
        if (!isExistingUser) {
            onChooseBuiltinWallpaper()
        }
    }

    val totalSteps = 6
    val canProceed = step != 1 || termsAccepted

    // Fullscreen edge-to-edge spatial aurora canvas (absorbs all touches cleanly)
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF050811), Color(0xFF0C162C), Color(0xFF070A14))
                )
            )
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) { }
    ) {
        // Subtle ambient spatial glow orbs (0.02ms static Canvas draw)
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x2E2563EB), Color.Transparent),
                    center = Offset(size.width * 0.2f, size.height * 0.16f),
                    radius = size.minDimension * 0.65f
                ),
                radius = size.minDimension * 0.65f,
                center = Offset(size.width * 0.2f, size.height * 0.16f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x247C3AED), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.78f),
                    radius = size.minDimension * 0.6f
                ),
                radius = size.minDimension * 0.6f,
                center = Offset(size.width * 0.85f, size.height * 0.78f)
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Fullscreen Status Pill Header
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0x28FFFFFF))
                            .border(0.8.dp, Color(0x44FFFFFF), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.wippix_logo),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text(
                        "WIPPIX OS",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.4.sp
                    )
                }
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color(0x2EFF9F0A))
                        .border(0.8.dp, Color(0x66FF9F0A), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        "v$version · BETA",
                        color = Color(0xFFFFB340),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
            }

            // Main Animated Step Content
            AnimatedContent(
                targetState = step,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                transitionSpec = {
                    val forward = targetState > initialState
                    if (forward) {
                        (fadeIn(tween(220)) + slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 5 }) togetherWith
                            (fadeOut(tween(150)) + slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 6 })
                    } else {
                        (fadeIn(tween(220)) + slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 5 }) togetherWith
                            (fadeOut(tween(150)) + slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 6 })
                    }
                },
                label = "wippix-fullscreen-setup"
            ) { page ->
                when (page) {
                    0 -> SetupWelcomeBetaStep(version = version)
                    1 -> SetupTermsAndPrivacyStep(
                        accepted = termsAccepted,
                        onAcceptedChange = { accepted ->
                            termsAccepted = accepted
                            prefs.edit().putBoolean("wippix_terms_v1_accepted", accepted).apply()
                        }
                    )
                    2 -> SetupDiscordServerStep()
                    3 -> SetupWallpaperStep(
                        wallpaperChoice = wallpaperChoice,
                        isExistingUser = isExistingUser,
                        onChoice = { choice ->
                            wallpaperChoice = choice
                            when (choice) {
                                "Wippix Pearl" -> onChooseBuiltinWallpaper()
                                "Choose Photo" -> onPickWallpaper()
                                "System Wallpaper" -> onKeepCurrentWallpaper()
                            }
                        }
                    )
                    4 -> SetupAppearanceAndIconsStep(
                        iconChoice = iconChoice,
                        onIconChoice = { iconChoice = it },
                        themeChoice = themeChoice,
                        onThemeChoice = { themeChoice = it },
                        islandEnabled = islandEnabled,
                        onIslandChange = { islandEnabled = it }
                    )
                    else -> SetupReadyLaunchStep(version = version)
                }
            }

            // Bottom Progress Bar + Back / Continue Navigation
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(totalSteps) { idx ->
                        val active = idx <= step
                        Box(
                            Modifier
                                .weight(1f)
                                .height(3.5.dp)
                                .clip(CircleShape)
                                .background(if (active) Color(0xFF4DA3FF) else Color(0x26FFFFFF))
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (step > 0) {
                        Box(
                            Modifier
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(Color(0x1FFFFFFF))
                                .border(0.8.dp, Color(0x33FFFFFF), CircleShape)
                                .clickable { step = (step - 1).coerceAtLeast(0) }
                                .padding(horizontal = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Back", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    } else {
                        Spacer(Modifier.width(12.dp))
                    }

                    val isLast = step == totalSteps - 1
                    val buttonLabel = when {
                        isLast -> "Enter Wippix OS"
                        step == 1 && !termsAccepted -> "Accept Terms to Continue"
                        step == 2 -> "Continue"
                        else -> "Continue"
                    }

                    Box(
                        Modifier
                            .height(50.dp)
                            .clip(CircleShape)
                            .background(
                                if (!canProceed) Brush.horizontalGradient(listOf(Color(0x443B475E), Color(0x443B475E)))
                                else if (isLast) Brush.horizontalGradient(listOf(Color(0xFF007AFF), Color(0xFF6D5DFB)))
                                else Brush.horizontalGradient(listOf(Color(0xFF007AFF), Color(0xFF38BDF8)))
                            )
                            .border(
                                1.dp,
                                if (canProceed) Color(0x66FFFFFF) else Color(0x22FFFFFF),
                                CircleShape
                            )
                            .clickable(enabled = canProceed) {
                                if (isLast) {
                                    prefs.edit().putBoolean("wippix_terms_v1_accepted", true).apply()
                                    onFinished(iconChoice, themeChoice, islandEnabled)
                                } else {
                                    step = (step + 1).coerceAtMost(totalSteps - 1)
                                }
                            }
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                buttonLabel,
                                color = if (canProceed) Color.White else Color(0x88FFFFFF),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (canProceed) {
                                Icon(
                                    if (isLast) Icons.Default.Check else Icons.Default.ArrowForward,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupWelcomeBetaStep(version: String) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        DrawnHello(
            Modifier
                .fillMaxWidth()
                .height(140.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Welcome to Wippix OS",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.8).sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "A fluid Liquid Glass home experience crafted for speed, depth, and total personalization.",
            color = Color(0xFFC5D2E8),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))

        // Explicit Work-in-Progress / Public Beta Notice Card
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0x331E293B))
                .border(1.dp, Color(0x66FF9F0A), RoundedCornerShape(22.dp))
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0x2EFF9F0A)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Science, contentDescription = null, tint = Color(0xFFFFB340), modifier = Modifier.size(21.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Work in Progress · Public Beta ($version)",
                        color = Color(0xFFFFCA7A),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Wippix Launcher is still actively in beta development before v1.0. Please expect occasional visual or system bugs while we ship frequent updates and refinements!",
                        color = Color(0xFFD5DFEE),
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupTermsAndPrivacyStep(
    accepted: Boolean,
    onAcceptedChange: (Boolean) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Terms & 100% Privacy",
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp
        )
        Text(
            "Please review and accept before using Wippix Launcher:",
            color = Color(0xFFB8C6DC),
            fontSize = 13.sp
        )

        SetupInfoGlassCard(
            icon = Icons.Default.Lock,
            iconTint = Color(0xFF34C759),
            title = "100% Your Privacy · Zero Remote Control",
            body = "You have 100% privacy while using Wippix Launcher. The creator (Dnl24x) only built and published this software and does NOT monitor, collect, store, or control your phone, your apps, your notifications, or your personal data. Everything runs locally on your device — use it freely however you choose."
        )

        SetupInfoGlassCard(
            icon = Icons.Default.Gavel,
            iconTint = Color(0xFF38BDF8),
            title = "Independent Project · Non-Affiliation Notice",
            body = "Wippix Launcher is an independent custom Android launcher project. It is NOT affiliated with, endorsed by, sponsored by, or associated with Apple Inc. Any references to iOS, iPhone, Dynamic Island, Siri, or related names are strictly for descriptive UI comparison; all trademarks belong to their respective owners."
        )

        SetupInfoGlassCard(
            icon = Icons.Default.Shield,
            iconTint = Color(0xFFA882FF),
            title = "As-Is Beta Software Terms",
            body = "This beta build is provided 'as-is' without warranties of any kind. Optional permissions (Notifications, Accessibility, Camera, Location) are used strictly on-device for the features you enable and can be revoked at any time."
        )

        // Interactive Accept Checkbox Card
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(if (accepted) Color(0x2E34C759) else Color(0x28FFFFFF))
                .border(
                    1.2.dp,
                    if (accepted) Color(0xFF34C759) else Color(0x44FFFFFF),
                    RoundedCornerShape(18.dp)
                )
                .clickable { onAcceptedChange(!accepted) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (accepted) Color(0xFF34C759) else Color(0x66FFFFFF),
                modifier = Modifier.size(24.dp)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "I Agree to the Terms, Disclaimer & Privacy Notice",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Required once to continue into Wippix OS",
                    color = Color(0xFFB8C6DC),
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun SetupDiscordServerStep() {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Wippix Desktop Add-On",
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp
        )
        Text(
            "Optional: Sign in with Discord to link your account with the Wippix Desktop community server and display your verified server role inside Wippix Settings.",
            color = Color(0xFFC0CEE4),
            fontSize = 13.sp,
            lineHeight = 19.sp
        )

        WippixDiscordAddonCard(darkSurface = true)

        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0x1FFFFFFF))
                .border(0.7.dp, Color(0x2EFFFFFF), RoundedCornerShape(18.dp))
                .padding(14.dp)
        ) {
            Text(
                "100% Optional · Your Discord token stays only on your phone to read your Wippix Desktop server membership & role badge. You can skip this step and connect anytime in Settings.",
                color = Color(0xFFB5C3D9),
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun SetupWallpaperStep(
    wallpaperChoice: String,
    isExistingUser: Boolean,
    onChoice: (String) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Choose Your Backdrop",
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Pick a Wippix wallpaper for full Liquid Glass refraction and 3D tilt parallax, or keep your current wallpaper.",
            color = Color(0xFFC0CEE4),
            fontSize = 13.sp,
            lineHeight = 19.sp
        )

        if (isExistingUser) {
            SetupChoiceCard(
                icon = Icons.Default.CheckCircle,
                tint = Color(0xFF34C759),
                title = "Keep My Current Wallpaper",
                subtitle = "Preserve your existing Home & Lock Screen setup",
                selected = wallpaperChoice == "Keep Current",
                onClick = { onChoice("Keep Current") }
            )
        }
        SetupChoiceCard(
            icon = Icons.Default.AutoAwesome,
            tint = Color(0xFFD8B898),
            title = "Wippix Pearl Liquid Glass",
            subtitle = "Warm flowing glass gradient built for iOS 27 refraction",
            selected = wallpaperChoice == "Wippix Pearl",
            onClick = { onChoice("Wippix Pearl") }
        )
        SetupChoiceCard(
            icon = Icons.Default.Wallpaper,
            tint = Color(0xFF7C5CFF),
            title = "Choose Photo From Device",
            subtitle = "Select any image from your gallery with full glass optics",
            selected = wallpaperChoice == "Choose Photo",
            onClick = { onChoice("Choose Photo") }
        )
        SetupChoiceCard(
            icon = Icons.Default.Home,
            tint = Color(0xFF38BDF8),
            title = "Use Android System Wallpaper",
            subtitle = "Follow whatever wallpaper is set in Android",
            selected = wallpaperChoice == "System Wallpaper",
            onClick = { onChoice("System Wallpaper") }
        )
    }
}

@Composable
private fun SetupAppearanceAndIconsStep(
    iconChoice: String,
    onIconChoice: (String) -> Unit,
    themeChoice: String,
    onThemeChoice: (String) -> Unit,
    islandEnabled: Boolean,
    onIslandChange: (Boolean) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Style & Dynamic Island",
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )

        Text("SYSTEM THEME", color = Color(0xFF93A6C4), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("System", "Light", "Dark").forEach { mode ->
                val sel = themeChoice == mode
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (sel) Color(0xFF007AFF) else Color(0x22FFFFFF))
                        .border(0.8.dp, if (sel) Color(0x88FFFFFF) else Color(0x30FFFFFF), RoundedCornerShape(13.dp))
                        .clickable { onThemeChoice(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(mode, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Text("ICON FINISH", color = Color(0xFF93A6C4), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        listOf(
            "iOS 27 Glass" to "Full-color Figma iOS 26/27 icons + live Calendar & Clock",
            "Dark Icons" to "Deep obsidian glass tiles with high-contrast dark finish",
            "Clear Glass" to "Translucent etched crystal Liquid Glass icons",
            "Tinted · Blue" to "Sapphire duotone glass finish across all icons"
        ).forEach { (style, desc) ->
            SetupChoiceCard(
                icon = Icons.Default.Palette,
                tint = Color(0xFF007AFF),
                title = style,
                subtitle = desc,
                selected = iconChoice == style,
                onClick = { onIconChoice(style) }
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0x24FFFFFF))
                .border(0.8.dp, Color(0x36FFFFFF), RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Dynamic Island", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Live music, timers & Wippix AI capsule at the top", color = Color(0xFFB8C6DC), fontSize = 11.sp)
            }
            IOSSettingsSwitch(checked = islandEnabled, onCheckedChange = onIslandChange)
        }
    }
}

@Composable
private fun SetupReadyLaunchStep(version: String) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Quick System Setup",
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Enable any of these optional system integrations now, or tap Enter Wippix OS below to jump right in:",
            color = Color(0xFFC0CEE4),
            fontSize = 13.sp,
            lineHeight = 19.sp
        )

        SetupChoiceCard(
            icon = Icons.Default.Home,
            tint = Color(0xFF007AFF),
            title = "Set Wippix as Default Home App",
            subtitle = "Use Wippix every time you swipe home",
            selected = false,
            onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) } }
        )
        SetupChoiceCard(
            icon = Icons.Default.NotificationsActive,
            tint = Color(0xFFFF3B30),
            title = "Notification Badges & Media",
            subtitle = "Powers red unread badges, Lock Screen cards & Now Playing",
            selected = false,
            onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }
        )
        SetupChoiceCard(
            icon = Icons.Default.Layers,
            tint = Color(0xFF34C759),
            title = "Dynamic Island & Control Centre in Apps",
            subtitle = "Enable Wippix Accessibility Overlay for system-wide swipe",
            selected = false,
            onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
        )

        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(Color(0x28007AFF), Color(0x287C3AED))))
                .border(1.dp, Color(0x448AB4FF), RoundedCornerShape(20.dp))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Wippix OS $version Beta is ready. Tap Enter Wippix OS below!",
                color = Color(0xFFE2EEFF),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SetupInfoGlassCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    body: String
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0x24FFFFFF))
            .border(0.8.dp, Color(0x36FFFFFF), RoundedCornerShape(20.dp))
            .padding(15.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconTint.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(body, color = Color(0xFFC8D4E8), fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun SetupChoiceCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) Color(0x33007AFF) else Color(0x1FFFFFFF))
            .border(
                width = if (selected) 1.4.dp else 0.8.dp,
                color = if (selected) Color(0xFF4DA3FF) else Color(0x30FFFFFF),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color(0xFFB5C4DB), fontSize = 11.sp, lineHeight = 15.sp)
        }
        if (selected) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF4DA3FF), modifier = Modifier.size(21.dp))
        }
    }
}

@Composable
internal fun DrawnHello(modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.snapTo(0f)
        progress.animateTo(
            1f,
            animationSpec = tween(durationMillis = 2400, easing = LinearEasing)
        )
    }
    Canvas(modifier) {
        val designWidth = 400f
        val designHeight = 150f
        val scale = minOf(size.width / designWidth, size.height / designHeight)
        val left = (size.width - designWidth * scale) / 2f
        val top = (size.height - designHeight * scale) / 2f
        val path = Path().apply {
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
        withTransform({
            translate(left, top)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            drawPath(
                partial,
                brush = Brush.linearGradient(
                    listOf(Color(0xFFFFFFFF), Color(0xFF93C5FD), Color(0xFFC4B5FD)),
                    start = Offset(15f, 10f),
                    end = Offset(330f, 120f)
                ),
                style = Stroke(
                    width = 5.6f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}
