package com.wippix.launcher

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.cos
import kotlin.math.sin

private const val TOTAL_SETUP_STEPS = 6

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Ground-up Fullscreen Setup Wizard for Wippix Launcher 0.9.17.1+.
 * Preserves the exact signature expected by MainActivity.kt while adding:
 * - True fullscreen immersive mode (hides system bars during setup and restores on exit)
 * - Full-screen touch barrier so nothing behind setup can be clicked
 * - Prominent Beta / Work-in-Progress notice
 * - Mandatory Terms, Disclaimer & 100% Privacy agreement step
 * - Discord OAuth2 sign-in with "Wippix Desktop" server role display
 * - Wallpaper, Appearance / 120fps Lite Mode, Icons, and final animated "Hello." finish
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
    val settingsPrefs = remember(context) {
        context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
    }

    // Enter true fullscreen immersive mode while setup is visible
    DisposableEffect(view) {
        val activity = context.findActivity()
        val window = activity?.window
        val controller = if (window != null) {
            WindowCompat.getInsetsController(window, view)
        } else {
            null
        }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    var step by remember { mutableIntStateOf(0) }
    var termsAccepted by remember { mutableStateOf(false) }
    var wallpaperChoice by remember { mutableStateOf("Built-in · Pearl") }
    var iconChoice by remember { mutableStateOf("Wippix iOS-inspired appearance") }
    var themeChoice by remember { mutableStateOf("Light") }
    var islandEnabled by remember { mutableStateOf(true) }
    var performanceLiteMode by remember {
        mutableStateOf(settingsPrefs.getBoolean("lite_performance_mode", false))
    }

    val discordState by DiscordAuthManager.state.collectAsState()

    LaunchedEffect(Unit) {
        DiscordAuthManager.loadCachedProfile(context)
        onChooseBuiltinWallpaper()
    }

    val canAdvance = when (step) {
        1 -> termsAccepted
        else -> true
    }

    // Root fullscreen box with full touch consumption so home/widgets behind cannot be clicked
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050811))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            )
    ) {
        // Lightweight GPU-friendly animated aurora background (no expensive blur layers)
        SetupAmbientBackdrop(step = step)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Brand + Version + Step pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF56CCF2), Color(0xFF2F80ED), Color(0xFF8E54E9))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "W",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Column {
                        Text(
                            text = "WIPPIX LAUNCHER",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp
                        )
                        Text(
                            text = "Beta $version · Work in Progress",
                            color = Color(0xFFFFD166),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.09f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${step + 1} / $TOTAL_SETUP_STEPS",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Animated segmented progress bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(TOTAL_SETUP_STEPS) { index ->
                    val active = index <= step
                    val pillColor by animateColorAsState(
                        targetValue = when {
                            index == step -> Color(0xFF66D1FF)
                            active -> Color.White.copy(alpha = 0.72f)
                            else -> Color.White.copy(alpha = 0.16f)
                        },
                        animationSpec = tween(280),
                        label = "setupProgressColor"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(pillColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Main animated step content
            AnimatedContent(
                targetState = step,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                transitionSpec = {
                    val forward = targetState > initialState
                    val slideIn = slideInHorizontally(
                        animationSpec = WippixSprings.setupPage(),
                        initialOffsetX = { fullWidth -> if (forward) fullWidth / 3 else -fullWidth / 3 }
                    ) + fadeIn(tween(240)) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = WippixSprings.setupPage()
                    )
                    val slideOut = slideOutHorizontally(
                        animationSpec = WippixSprings.setupPage(),
                        targetOffsetX = { fullWidth -> if (forward) -fullWidth / 3 else fullWidth / 3 }
                    ) + fadeOut(tween(180)) + scaleOut(
                        targetScale = 0.96f,
                        animationSpec = tween(180)
                    )
                    (slideIn togetherWith slideOut).using(SizeTransform(clip = false))
                },
                label = "setupStepTransition"
            ) { currentStep ->
                when (currentStep) {
                    0 -> SetupWelcomeBetaPage(version = version)
                    1 -> SetupTermsPrivacyPage(
                        accepted = termsAccepted,
                        onAcceptedChange = {
                            WippixHaptics.tick(view)
                            termsAccepted = it
                        }
                    )
                    2 -> SetupDiscordPage(
                        discordState = discordState,
                        onSignInClick = {
                            WippixHaptics.tap(view)
                            DiscordAuthManager.startSignIn(context)
                        },
                        onSignOutClick = {
                            WippixHaptics.tick(view)
                            DiscordAuthManager.signOut(context)
                        },
                        onRefreshRoleClick = {
                            WippixHaptics.tick(view)
                            DiscordAuthManager.refreshRole(context)
                        }
                    )
                    3 -> SetupWallpaperPage(
                        wallpaperChoice = wallpaperChoice,
                        onWallpaperChoice = {
                            WippixHaptics.tick(view)
                            wallpaperChoice = it
                        },
                        onPickWallpaper = onPickWallpaper,
                        onChooseBuiltinWallpaper = onChooseBuiltinWallpaper,
                        onKeepCurrentWallpaper = onKeepCurrentWallpaper
                    )
                    4 -> SetupPreferencesPage(
                        themeChoice = themeChoice,
                        onThemeChoice = {
                            WippixHaptics.tick(view)
                            themeChoice = it
                        },
                        islandEnabled = islandEnabled,
                        onIslandEnabled = {
                            WippixHaptics.tick(view)
                            islandEnabled = it
                        },
                        performanceLiteMode = performanceLiteMode,
                        onPerformanceLiteMode = { enabled ->
                            WippixHaptics.tick(view)
                            performanceLiteMode = enabled
                            settingsPrefs.edit().putBoolean("lite_performance_mode", enabled).apply()
                        }
                    )
                    else -> SetupIconsAndHelloPage(
                        iconChoice = iconChoice,
                        onIconChoice = {
                            WippixHaptics.tick(view)
                            iconChoice = it
                        },
                        onFinish = {
                            WippixHaptics.confirm(view)
                            settingsPrefs.edit()
                                .putBoolean("terms_accepted", true)
                                .putString("terms_accepted_version", version)
                                .putBoolean("lite_performance_mode", performanceLiteMode)
                                .apply()
                            onFinished(iconChoice, themeChoice, islandEnabled)
                        }
                    )
                }
            }

            // Bottom navigation bar for steps 0..4
            if (step < TOTAL_SETUP_STEPS - 1) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step > 0) {
                        SetupTextAction(label = "Back") {
                            WippixHaptics.tick(view)
                            step -= 1
                        }
                    } else {
                        Spacer(modifier = Modifier.width(64.dp))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (step == 2 && !discordState.isSignedIn) {
                            SetupTextAction(label = "Skip") {
                                WippixHaptics.tick(view)
                                step += 1
                            }
                        }

                        val buttonAlpha = if (canAdvance) 1f else 0.42f
                        Box(
                            modifier = Modifier
                                .alpha(buttonAlpha)
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        if (canAdvance) {
                                            listOf(Color(0xFF4FACFE), Color(0xFF00F2FE))
                                        } else {
                                            listOf(
                                                Color.White.copy(alpha = 0.16f),
                                                Color.White.copy(alpha = 0.12f)
                                            )
                                        }
                                    )
                                )
                                .border(
                                    1.dp,
                                    Color.White.copy(alpha = if (canAdvance) 0.45f else 0.15f),
                                    RoundedCornerShape(22.dp)
                                )
                                .clickable(enabled = canAdvance) {
                                    WippixHaptics.tap(view)
                                    step += 1
                                }
                                .padding(horizontal = 28.dp, vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when (step) {
                                    0 -> "Begin Setup"
                                    1 -> "Accept & Continue"
                                    else -> "Continue"
                                },
                                color = if (canAdvance) Color(0xFF04111D) else Color.White.copy(alpha = 0.65f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupAmbientBackdrop(step: Int) {
    val infinite = rememberInfiniteTransition(label = "setupAurora")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auroraPhase"
    )

    val accentA by animateColorAsState(
        targetValue = when (step) {
            0 -> Color(0xFF1E88E5)
            1 -> Color(0xFF00B894)
            2 -> Color(0xFF5865F2) // Discord Blurple
            3 -> Color(0xFF00C9FF)
            4 -> Color(0xFF8E54E9)
            else -> Color(0xFF4FACFE)
        },
        animationSpec = tween(550),
        label = "auroraAccentA"
    )
    val accentB by animateColorAsState(
        targetValue = when (step) {
            0 -> Color(0xFF7B2CBF)
            1 -> Color(0xFF0984E3)
            2 -> Color(0xFF9B5DE5)
            3 -> Color(0xFF92FE9D)
            4 -> Color(0xFFFF6B9D)
            else -> Color(0xFF00F2FE)
        },
        animationSpec = tween(550),
        label = "auroraAccentB"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFF060A14), Color(0xFF0B1426), Color(0xFF050811))
            )
        )

        val orb1 = Offset(
            x = w * (0.25f + 0.12f * cos(phase)),
            y = h * (0.18f + 0.06f * sin(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentA.copy(alpha = 0.34f), Color.Transparent),
                center = orb1,
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = orb1
        )

        val orb2 = Offset(
            x = w * (0.78f + 0.10f * sin(phase)),
            y = h * (0.82f + 0.06f * cos(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentB.copy(alpha = 0.28f), Color.Transparent),
                center = orb2,
                radius = w * 0.90f
            ),
            radius = w * 0.90f,
            center = orb2
        )
    }
}

@Composable
private fun SetupWelcomeBetaPage(version: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF56CCF2), Color(0xFF2F80ED), Color(0xFF9B5DE5))
                    )
                )
                .border(1.5.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "W",
                color = Color.White,
                fontSize = 40.sp,
                fontWeight = FontWeight.Black
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "A smoother, cleaner\nway to run your phone.",
            color = Color.White,
            fontSize = 31.sp,
            lineHeight = 37.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Welcome to Wippix Launcher $version. Let's configure your privacy, Discord community badge, wallpaper, and performance settings.",
            color = Color.White.copy(alpha = 0.74f),
            fontSize = 15.sp,
            lineHeight = 22.sp
        )

        Spacer(modifier = Modifier.height(22.dp))

        // Prominent Work-in-Progress / Beta Notice Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFFFFB703).copy(alpha = 0.13f))
                .border(1.dp, Color(0xFFFFD166).copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Beta Notice",
                    tint = Color(0xFFFFD166),
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Work in Progress · Beta Software",
                    color = Color(0xFFFFE599),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Wippix Launcher is still in active beta development. Please expect occasional bugs, visual glitches, or unfinished animations while we polish performance and features. Report issues anytime in the Wippix Desktop Discord server.",
                color = Color.White.copy(alpha = 0.84f),
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun SetupTermsPrivacyPage(
    accepted: Boolean,
    onAcceptedChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Terms & 100% Privacy",
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Please review and accept before continuing.",
                color = Color.White.copy(alpha = 0.70f),
                fontSize = 14.sp
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TermsBlock(
                icon = Icons.Rounded.Gavel,
                tint = Color(0xFF74C0FC),
                title = "Independent Project · Not Affiliated with Apple",
                body = "Wippix Launcher is an independent, fan-made Android launcher built by its creator (Daniel / Dnl24x). It is NOT affiliated with, endorsed by, sponsored by, or connected to Apple Inc. in any way. All product names, designs, and trademarks (including iOS, Apple, and Dynamic Island) belong to their respective owners."
            )
            TermsBlock(
                icon = Icons.Rounded.Security,
                tint = Color(0xFF63E6BE),
                title = "100% Local Privacy Guarantee",
                body = "Your privacy belongs completely to you. Wippix Launcher collects zero telemetry, zero analytics, zero ads, and does not track your apps, usage, or files. Everything stays locally on your device. If you choose to sign in with Discord, it only fetches your Discord username and Wippix Desktop server role when you ask."
            )
            TermsBlock(
                icon = Icons.Rounded.AutoAwesome,
                tint = Color(0xFFD0BFFF),
                title = "Your Device, Your Control (Provided As-Is)",
                body = "The creator only built and published this launcher and has zero control over how you configure, customize, or use it on your device. Use it however you want at your own discretion. Because this is beta software provided \"as-is\" without warranty, you accept full responsibility for using it on your device."
            )
        }

        // Acceptance checkbox row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (accepted) Color(0xFF00B894).copy(alpha = 0.16f)
                    else Color.White.copy(alpha = 0.07f)
                )
                .border(
                    1.dp,
                    if (accepted) Color(0xFF63E6BE).copy(alpha = 0.55f)
                    else Color.White.copy(alpha = 0.16f),
                    RoundedCornerShape(18.dp)
                )
                .clickable { onAcceptedChange(!accepted) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = accepted,
                onCheckedChange = onAcceptedChange,
                colors = CheckboxDefaults.colors(
                    checkedColor = Color(0xFF00D2A0),
                    uncheckedColor = Color.White.copy(alpha = 0.55f),
                    checkmarkColor = Color(0xFF041410)
                )
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "I understand this is an independent beta project, accept the Terms & Privacy Notice, and agree to use Wippix Launcher at my own discretion.",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun TermsBlock(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    body: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = body,
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
    }
}

@Composable
private fun SetupDiscordPage(
    discordState: DiscordAuthState,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onRefreshRoleClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Connect Discord",
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Sign in with Discord to sync your profile and display your live role from the Wippix Desktop server. Completely optional.",
                color = Color.White.copy(alpha = 0.74f),
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF5865F2).copy(alpha = 0.14f))
                .border(1.dp, Color(0xFF5865F2).copy(alpha = 0.42f), RoundedCornerShape(24.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF5865F2)),
                    contentAlignment = Alignment.Center
                ) {
                    if (discordState.isSignedIn && discordState.username.isNotBlank()) {
                        Text(
                            text = discordState.username.first().uppercase(),
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = "Discord",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (discordState.isSignedIn) discordState.displayName else "Wippix Desktop Server",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (discordState.isSignedIn) {
                            "@${discordState.username}"
                        } else {
                            "Show your community role badge in Wippix"
                        },
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp
                    )
                }
            }

            if (discordState.isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF99AAB5)
                    )
                    Text(
                        text = "Verifying Wippix Desktop server role...",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp
                    )
                }
            } else if (discordState.isSignedIn) {
                val roleTint = Color(discordState.roleColorArgb)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(roleTint.copy(alpha = 0.16f))
                        .border(1.dp, roleTint.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = roleTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "WIPPIX DESKTOP ROLE",
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = discordState.roleName,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh Role",
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(onClick = onRefreshRoleClick)
                    )
                }

                SetupTextAction(label = "Sign out of Discord", onClick = onSignOutClick)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF5865F2))
                        .clickable(onClick = onSignInClick)
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sign in with Discord",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (discordState.statusMessage.isNotBlank()) {
                Text(
                    text = discordState.statusMessage,
                    color = if (discordState.isError) Color(0xFFFF8A80) else Color(0xFF63E6BE),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun SetupWallpaperPage(
    wallpaperChoice: String,
    onWallpaperChoice: (String) -> Unit,
    onPickWallpaper: () -> Unit,
    onChooseBuiltinWallpaper: () -> Unit,
    onKeepCurrentWallpaper: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Choose your backdrop",
            color = Color.White,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Wippix Liquid Glass adapts its lighting and reflections to your wallpaper.",
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 14.sp
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Live Pearl preview card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp)
                .clip(RoundedCornerShape(22.dp))
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    Brush.linearGradient(
                        listOf(Color(0xFF14284B), Color(0xFF28558A), Color(0xFF56CCF2))
                    )
                )
                val wave = Path().apply {
                    moveTo(0f, size.height * 0.68f)
                    cubicTo(
                        size.width * 0.28f, size.height * 0.35f,
                        size.width * 0.65f, size.height * 0.95f,
                        size.width, size.height * 0.45f
                    )
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(
                    path = wave,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.05f))
                    )
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = wallpaperChoice.uppercase(),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
            }
        }

        SetupOptionCard(
            title = "Wippix Pearl",
            subtitle = "Built-in signature Liquid Glass wallpaper",
            selected = wallpaperChoice == "Built-in · Pearl",
            onClick = {
                onWallpaperChoice("Built-in · Pearl")
                onChooseBuiltinWallpaper()
            }
        )
        SetupOptionCard(
            title = "Keep current wallpaper",
            subtitle = "Stay with your existing Android wallpaper",
            selected = wallpaperChoice == "Keep Current Wallpaper",
            onClick = {
                onWallpaperChoice("Keep Current Wallpaper")
                onKeepCurrentWallpaper()
            }
        )
        SetupOptionCard(
            title = "Choose from Photos",
            subtitle = "Pick any image from your gallery",
            selected = wallpaperChoice == "Gallery Photos",
            onClick = {
                onWallpaperChoice("Gallery Photos")
                onPickWallpaper()
            }
        )
    }
}

@Composable
private fun SetupPreferencesPage(
    themeChoice: String,
    onThemeChoice: (String) -> Unit,
    islandEnabled: Boolean,
    onIslandEnabled: (Boolean) -> Unit,
    performanceLiteMode: Boolean,
    onPerformanceLiteMode: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Appearance & Speed",
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Fine-tune glass styling, Dynamic Island, and frame rate.",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 14.sp
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = null,
                    tint = Color(0xFF66D1FF),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "APPEARANCE",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("System", "Light", "Dark").forEach { option ->
                    SetupSegment(
                        label = option,
                        selected = themeChoice == option,
                        modifier = Modifier.weight(1f),
                        onClick = { onThemeChoice(option) }
                    )
                }
            }
        }

        SetupToggleRow(
            title = "Dynamic Island",
            subtitle = "Live pill for media, timers, and notifications",
            checked = islandEnabled,
            onCheckedChange = onIslandEnabled
        )

        SetupToggleRow(
            title = "Ultra-Smooth 120fps Lite Glass",
            subtitle = "Reduces heavy real-time refraction shaders to eliminate lag on mid-range GPUs",
            checked = performanceLiteMode,
            onCheckedChange = onPerformanceLiteMode,
            accentIcon = Icons.Rounded.Speed
        )
    }
}

@Composable
private fun SetupIconsAndHelloPage(
    iconChoice: String,
    onIconChoice: (String) -> Unit,
    onFinish: () -> Unit
) {
    val density = LocalDensity.current
    var dragDistance by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { dragDistance = 0f },
                    onDragCancel = { dragDistance = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragDistance += dragAmount
                        val thresholdPx = with(density) { -48.dp.toPx() }
                        if (dragDistance < thresholdPx) {
                            dragDistance = 0f
                            onFinish()
                        }
                    }
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "App Icons",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            SetupOptionCard(
                title = "Wippix iOS-inspired appearance",
                subtitle = "Unified squircle glass icon set",
                selected = iconChoice == "Wippix iOS-inspired appearance",
                onClick = { onIconChoice("Wippix iOS-inspired appearance") }
            )
            SetupOptionCard(
                title = "Keep current app icons",
                subtitle = "Use your standard Android app icons",
                selected = iconChoice == "Keep Current Icons",
                onClick = { onIconChoice("Keep Current Icons") }
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DrawnHello(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
            )
            Text(
                text = "Welcome to Wippix.",
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF4FACFE), Color(0xFF00F2FE))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
                    .clickable(onClick = onFinish)
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Get Started",
                    color = Color(0xFF04111D),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.52f),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Swipe up or tap to enter Home",
                    color = Color.White.copy(alpha = 0.52f),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun DrawnHello(modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing)
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val fullPath = Path().apply {
            // Smooth cursive "hello" vector ribbon
            moveTo(w * 0.14f, h * 0.72f)
            cubicTo(w * 0.18f, h * 0.25f, w * 0.23f, h * 0.18f, w * 0.22f, h * 0.72f)
            cubicTo(w * 0.24f, h * 0.45f, w * 0.30f, h * 0.45f, w * 0.31f, h * 0.72f)
            // e
            cubicTo(w * 0.35f, h * 0.72f, w * 0.42f, h * 0.48f, w * 0.38f, h * 0.48f)
            cubicTo(w * 0.34f, h * 0.48f, w * 0.35f, h * 0.74f, w * 0.44f, h * 0.72f)
            // l
            cubicTo(w * 0.49f, h * 0.68f, w * 0.54f, h * 0.20f, w * 0.51f, h * 0.20f)
            cubicTo(w * 0.48f, h * 0.20f, w * 0.49f, h * 0.74f, w * 0.57f, h * 0.72f)
            // l
            cubicTo(w * 0.62f, h * 0.68f, w * 0.67f, h * 0.20f, w * 0.64f, h * 0.20f)
            cubicTo(w * 0.61f, h * 0.20f, w * 0.62f, h * 0.74f, w * 0.70f, h * 0.72f)
            // o
            cubicTo(w * 0.76f, h * 0.72f, w * 0.84f, h * 0.50f, w * 0.78f, h * 0.48f)
            cubicTo(w * 0.72f, h * 0.46f, w * 0.73f, h * 0.74f, w * 0.86f, h * 0.66f)
        }

        val measure = PathMeasure()
        measure.setPath(fullPath, false)
        val segment = Path()
        measure.getSegment(0f, measure.length * progress.value, segment, true)

        // Soft outer glow
        drawPath(
            path = segment,
            brush = Brush.horizontalGradient(
                listOf(Color(0xFF4FACFE).copy(alpha = 0.35f), Color(0xFF00F2FE).copy(alpha = 0.35f))
            ),
            style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Crisp foreground ink
        drawPath(
            path = segment,
            brush = Brush.horizontalGradient(listOf(Color.White, Color(0xFFB8F2FF))),
            style = Stroke(width = 6.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun SetupOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) Color(0xFF66D1FF) else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(220),
        label = "optionBorder"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) Color(0xFF4FACFE).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f),
        animationSpec = tween(220),
        label = "optionBg"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .border(1.2.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) Color(0xFF4FACFE) else Color.Transparent)
                .border(
                    1.5.dp,
                    if (selected) Color(0xFF4FACFE) else Color.White.copy(alpha = 0.35f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color(0xFF04111D),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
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
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun SetupToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentIcon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (accentIcon != null) {
                Icon(
                    imageVector = accentIcon,
                    contentDescription = null,
                    tint = Color(0xFF63E6BE),
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF34C759),
                uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.2f)
            )
        )
    }
}

@Composable
private fun SetupTextAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White.copy(alpha = 0.78f),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}
