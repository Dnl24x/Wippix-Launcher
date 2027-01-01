package com.wippix.launcher

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/**
 * Checks whether Wippix Launcher is currently set as the device's default Home launcher.
 * Works reliably across Pixel, Samsung One UI, Xiaomi HyperOS/MIUI, Oppo/OnePlus ColorOS/OxygenOS, etc.
 */
internal fun isWippixDefaultLauncher(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val rm = context.getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
            if (rm.isRoleHeld(RoleManager.ROLE_HOME)) return true
        }
    }
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val resolveInfo = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
    }.getOrNull()
    return resolveInfo?.activityInfo?.packageName == context.packageName
}

/**
 * Opens the best Default Home Launcher picker for the user's Android version & OEM skin:
 * 1. Android 10+ RoleManager native Home role dialog (works seamlessly on Pixel, Samsung, Nothing, etc.)
 * 2. Fallback to Settings.ACTION_HOME_SETTINGS (works on ColorOS, OxygenOS, HyperOS, MIUI, Huawei)
 * 3. Fallback to Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS
 */
internal fun openDefaultLauncherSettings(context: Context) {
    val activity = context.findActivity()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && activity != null) {
        val rm = context.getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            val roleLaunched = runCatching {
                val roleIntent = rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
                @Suppress("DEPRECATION")
                activity.startActivityForResult(roleIntent, 9049)
                true
            }.getOrDefault(false)
            if (roleLaunched) return
        }
    }
    val homeOpened = runCatching {
        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
    if (homeOpened) return
    runCatching {
        context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

internal fun openWippixAppInfo(context: Context) {
    runCatching {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

internal fun isWippixNotificationListenerEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
    val expected = ComponentName(context, WippixNotificationListenerService::class.java).flattenToString()
    return enabled.contains(expected, ignoreCase = true) || enabled.contains(context.packageName, ignoreCase = true)
}

internal fun isWippixAccessibilityEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
    return enabled.contains("WippixIslandOverlayService", ignoreCase = true)
}

/**
 * Full-screen Apple-style Default Launcher Prompt shown right after installing/opening Wippix
 * when Wippix is not yet set as the device's default Home app.
 * Automatically dismisses as soon as the user selects Wippix and returns!
 */
@Composable
internal fun SetDefaultLauncherPromptOverlay(
    onResolved: () -> Unit,
    onSkip: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isDefault by remember { mutableStateOf(isWippixDefaultLauncher(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowDefault = isWippixDefaultLauncher(context)
                isDefault = nowDefault
                if (nowDefault) {
                    WippixHaptics.confirm(view)
                    onResolved()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF6F7FB))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.7f))
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF007AFF), Color(0xFF5856D6))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Home, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = "Set Wippix as\nDefault Launcher",
                color = Color(0xFF111318),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.8).sp,
                lineHeight = 35.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Tap the button below and choose Wippix Launcher as your Default Home App so pressing Home always returns to Wippix.",
                color = Color(0xFF646B78),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(26.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White)
                    .border(1.dp, Color(0x14000000), RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(Color(0x18007AFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("1", color = Color(0xFF007AFF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Tap \"Set as Default Launcher\" below",
                        color = Color(0xFF111318),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(Color(0x18007AFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("2", color = Color(0xFF007AFF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Select Wippix Launcher in Home App settings",
                        color = Color(0xFF111318),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(Color(0x1834C759)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Check, null, tint = Color(0xFF34C759), modifier = Modifier.size(15.dp))
                    }
                    Text(
                        "You'll return right back here automatically",
                        color = Color(0xFF111318),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF007AFF))
                    .clickable {
                        WippixHaptics.confirm(view)
                        openDefaultLauncherSettings(context)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Set as Default Launcher",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Not Now",
                color = Color(0xFF646B78),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        WippixHaptics.tap(view)
                        onSkip()
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

/**
 * Guided Setup Wizard Permissions Step:
 * 1. On Android 13+, first shows a clear "Allow Restricted Settings" button with an interactive
 *    3-dots visual preview explaining that Wippix is safe and how to tap ⋮ -> Allow restricted settings.
 * 2. Upon returning from App Info (ON_RESUME), automatically unlocks all permission buttons below!
 * 3. Live-checks Default Launcher, Overlay, Notifications, and Accessibility on every resume.
 */
@Composable
internal fun SetupPermissionsAndRestrictedStep(
    primaryText: Color,
    secondaryText: Color,
    cardBg: Color,
    cardBorder: Color,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }

    val needsRestrictedStep = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var restrictedUnlocked by remember {
        mutableStateOf(!needsRestrictedStep || prefs.getBoolean("setup_restricted_unlocked", false))
    }
    var visitedAppInfo by remember { mutableStateOf(false) }
    var showRestrictedPreview by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    val defaultGranted = remember(refreshTick) { isWippixDefaultLauncher(context) }
    val wallpaperAccessGranted = remember(refreshTick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || android.os.Environment.isExternalStorageManager()
    }
    val overlayGranted = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val notifGranted = remember(refreshTick) { isWippixNotificationListenerEnabled(context) }
    val accessGranted = remember(refreshTick) { isWippixAccessibilityEnabled(context) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
                if (visitedAppInfo) {
                    visitedAppInfo = false
                    showRestrictedPreview = false
                    if (!restrictedUnlocked) {
                        restrictedUnlocked = true
                        prefs.edit().putBoolean("setup_restricted_unlocked", true).apply()
                        WippixHaptics.confirm(view)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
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
                        .background(Color(0xFF007AFF).copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (restrictedUnlocked) Icons.Default.VerifiedUser else Icons.Default.Security,
                        contentDescription = null,
                        tint = if (restrictedUnlocked) Color(0xFF34C759) else Color(0xFF007AFF),
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Permissions & Access",
                    color = primaryText,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.7).sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (!restrictedUnlocked) {
                        "Because this phone runs Android ${Build.VERSION.RELEASE}, allow Restricted Settings first so Android lets you turn on Dynamic Island, Control Centre & Notifications."
                    } else {
                        "Enable these optional permissions for the full Apple-grade Dynamic Island, Lock Screen & Control Centre experience."
                    },
                    color = secondaryText,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))

                // STAGE 1: Restricted Settings Unlock Card (Android 13+)
                if (needsRestrictedStep) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (restrictedUnlocked) Color(0x1634C759) else cardBg)
                            .border(
                                1.2.dp,
                                if (restrictedUnlocked) Color(0x5534C759) else Color(0x55007AFF),
                                RoundedCornerShape(20.dp)
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                if (restrictedUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (restrictedUnlocked) Color(0xFF34C759) else Color(0xFF007AFF),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (restrictedUnlocked) "Restricted Settings Unlocked" else "Step 1: Allow Restricted Settings",
                                color = primaryText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = if (restrictedUnlocked) {
                                "All permission toggles below are now unlocked and ready."
                            } else {
                                "100% safe & private — Android ${Build.VERSION.RELEASE} restricts Accessibility & Notifications for apps installed outside the Play Store. Wippix never tracks you or collects data."
                            },
                            color = secondaryText,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                        if (!restrictedUnlocked) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF007AFF))
                                    .clickable {
                                        WippixHaptics.tap(view)
                                        showRestrictedPreview = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        "Allow Restricted Settings",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                text = "Already allowed? Unlock buttons now",
                                color = Color(0xFF007AFF),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        WippixHaptics.tick(view)
                                        restrictedUnlocked = true
                                        prefs.edit().putBoolean("setup_restricted_unlocked", true).apply()
                                    }
                                    .padding(top = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }

                // STAGE 2: Permission Buttons (Locked until Restricted Settings allowed on Android 13+)
                val permAlpha by animateFloatAsState(
                    targetValue = if (restrictedUnlocked) 1f else 0.45f,
                    animationSpec = tween(260),
                    label = "perm-unlock-alpha"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(permAlpha)
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBg)
                        .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
                ) {
                    SetupPermissionRow(
                        icon = Icons.Default.Home,
                        iconTint = Color(0xFF007AFF),
                        title = "Default Home Launcher",
                        subtitle = "Make Wippix your primary Home Screen",
                        granted = defaultGranted,
                        unlocked = true, // Default launcher doesn't require restricted settings
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onClick = {
                            WippixHaptics.tap(view)
                            openDefaultLauncherSettings(context)
                        }
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.6.dp).background(cardBorder))
                        SetupPermissionRow(
                            icon = Icons.Default.Layers,
                            iconTint = Color(0xFF0EA5E9),
                            title = "Current Wallpaper Liquid Glass",
                            subtitle = "Allows real-time Liquid Glass refraction on your existing wallpaper",
                            granted = wallpaperAccessGranted,
                            unlocked = true,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onClick = {
                                WippixHaptics.tap(view)
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                            Uri.parse("package:${context.packageName}")
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }.onFailure {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            }
                        )
                    }
                    Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.6.dp).background(cardBorder))
                    SetupPermissionRow(
                        icon = Icons.Default.Layers,
                        iconTint = Color(0xFF5856D6),
                        title = "Display Over Other Apps",
                        subtitle = "Required for global overlays & Lock Screen",
                        granted = overlayGranted,
                        unlocked = restrictedUnlocked,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onClick = {
                            WippixHaptics.tap(view)
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )
                    Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.6.dp).background(cardBorder))
                    SetupPermissionRow(
                        icon = Icons.Default.Notifications,
                        iconTint = Color(0xFFFF3B30),
                        title = "Notification & Media Access",
                        subtitle = "Live music, album art & Lock Screen notifications",
                        granted = notifGranted,
                        unlocked = restrictedUnlocked,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onClick = {
                            WippixHaptics.tap(view)
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )
                    Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.6.dp).background(cardBorder))
                    SetupPermissionRow(
                        icon = Icons.Default.AccessibilityNew,
                        iconTint = Color(0xFF34C759),
                        title = "Dynamic Island & Control Centre",
                        subtitle = "Swipe Control Centre & see Dynamic Island in any app",
                        granted = accessGranted,
                        unlocked = restrictedUnlocked,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onClick = {
                            WippixHaptics.tap(view)
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF007AFF))
                    .clickable {
                        WippixHaptics.tap(view)
                        onContinue()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Continue", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
        }

        // Visual Preview Modal BEFORE opening App Info (shows the exact ⋮ 3-dots -> Allow restricted settings steps!)
        AnimatedVisibility(
            visible = showRestrictedPreview,
            enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.94f, animationSpec = tween(220)),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.96f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB8000000))
                    .clickable { showRestrictedPreview = false }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xFF161922))
                        .border(1.dp, Color(0x30FFFFFF), RoundedCornerShape(28.dp))
                        .clickable(enabled = false) {}
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "How to Allow Restricted Settings",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    // Visual miniature preview of Android's App Info screen with ⋮ highlighted!
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF232734))
                            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("App info · Wippix", color = Color(0xCCFFFFFF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF007AFF))
                                    .border(2.dp, Color(0xFF7DD3FC), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "3 Dots", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }
                        // Highlighted popup menu preview
                        Box(
                            modifier = Modifier
                                .align(Alignment.End)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF2E3446))
                                .border(1.4.dp, Color(0xFF38BDF8), RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.LockOpen, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                Text(
                                    "Allow restricted settings",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("1. Tap the ⋮ (3 dots) in the top-right corner of App Info", color = Color(0xE6FFFFFF), fontSize = 13.sp)
                        Text("2. Tap \"Allow restricted settings\" and confirm with PIN/fingerprint", color = Color(0xE6FFFFFF), fontSize = 13.sp)
                        Text("3. Press Back — Wippix will automatically unlock all permissions!", color = Color(0xFF7DD3FC), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF007AFF))
                            .clickable {
                                WippixHaptics.confirm(view)
                                visitedAppInfo = true
                                openWippixAppInfo(context)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Open Wippix App Info", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = "Cancel",
                        color = Color(0xAAFFFFFF),
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable { showRestrictedPreview = false }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupPermissionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    granted: Boolean,
    unlocked: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = unlocked && !granted, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = primaryText, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = secondaryText, fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(4.dp))
        when {
            granted -> Icon(Icons.Default.CheckCircle, contentDescription = "Allowed", tint = Color(0xFF34C759), modifier = Modifier.size(22.dp))
            !unlocked -> Icon(Icons.Default.Lock, contentDescription = "Locked", tint = secondaryText, modifier = Modifier.size(18.dp))
            else -> Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF007AFF))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Allow", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
