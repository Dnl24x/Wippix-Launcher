package com.wippix.launcher

import android.content.Context
import android.os.BatteryManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class LockFontOption(
    val id: String,
    val label: String,
    val family: FontFamily,
    val weight: FontWeight
)

private val LOCK_FONT_OPTIONS = listOf(
    LockFontOption("Classic", "12", FontFamily.SansSerif, FontWeight.SemiBold),
    LockFontOption("Rounded", "12", FontFamily.SansSerif, FontWeight.Medium),
    LockFontOption("Stencil", "12", FontFamily.Monospace, FontWeight.ExtraBold),
    LockFontOption("Serif", "12", FontFamily.Serif, FontWeight.Bold),
    LockFontOption("Condensed", "12", FontFamily.SansSerif, FontWeight.Light)
)

// Clean monochrome/curated iOS 27 palette — zero loud rainbow swatches
private val LOCK_COLOR_SWATCHES = listOf(
    "Frosted" to Color(0xFFF2F5FA),
    "White" to Color(0xFFFFFFFF),
    "Ice" to Color(0xFFB5E3FF),
    "Sky" to Color(0xFF9AC5FF),
    "Slate" to Color(0xFFCBD5E1),
    "Sand" to Color(0xFFF5E6D3),
    "Rose" to Color(0xFFFFC1D6),
    "Mint" to Color(0xFFB8F5D4),
    "Obsidian" to Color(0xFF1F2430)
)

private enum class LockEditorSheetTab { FONT_COLOR, DEPTH, WIDGETS }

/**
 * 1:1 iOS 26 / iOS 27 Lock Screen Studio with:
 * - True 3-layer depth rendering (Background -> Vertical Stretched Clock -> Foreground Subject Cutout)
 * - Height-first vertical clock stretch via minimal fading bottom drag pill & corner handle
 * - Consistent IOSStatusBar, Dynamic Island spacing, and live editable LockScreenWidgetRow
 * - Clean bottom frosted sheet with Font & Color, Depth (Auto/Manual cutout), and Widgets tabs
 */
@Composable
internal fun LockScreenCustomizer(
    wallpaper: ImageBitmap?,
    onPickWallpaper: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.toFloat().coerceAtLeast(640f)
    val prefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }

    val initialFace = remember(context) {
        val faces = LockScreenFaceStore.loadFaces(context)
        faces[LockScreenFaceStore.activeIndex(context, faces.size)]
    }

    var fontStyle by remember { mutableStateOf(initialFace.clockStyle) }
    var stretchY by remember { mutableFloatStateOf(initialFace.clockHeight.coerceIn(1.0f, 2.85f)) }
    var widthScale by remember { mutableFloatStateOf(initialFace.clockWidth.coerceIn(0.76f, 1.06f)) }
    var clockOffsetY by remember { mutableFloatStateOf(initialFace.clockOffsetY.coerceIn(-0.06f, 0.24f)) }
    var weightFraction by remember { mutableFloatStateOf(initialFace.clockWeight.coerceIn(0f, 1f)) }
    var opacity by remember { mutableFloatStateOf(initialFace.clockOpacity.coerceIn(0.20f, 1.0f)) }
    var isGlass by remember { mutableStateOf(initialFace.clockGlass) }
    var clockMaterial by remember { mutableStateOf(initialFace.clockMaterial) }
    var colorArgb by remember { mutableIntStateOf(initialFace.clockColorArgb) }
    var depthEnabled by remember { mutableStateOf(initialFace.depthEnabled) }
    var depthManualCutoff by remember { mutableFloatStateOf(initialFace.depthManualCutoff) }
    var depthSensitivity by remember { mutableFloatStateOf(initialFace.depthSensitivity.coerceIn(0.2f, 0.9f)) }
    var lockWidgets by remember { mutableStateOf(initialFace.lockWidgets) }
    var bottomLeftAction by remember { mutableStateOf(initialFace.bottomLeftAction) }
    var bottomRightAction by remember { mutableStateOf(initialFace.bottomRightAction) }

    var activeTab by remember { mutableStateOf(LockEditorSheetTab.FONT_COLOR) }
    var isDraggingHandle by remember { mutableStateOf(false) }
    var showHandleHint by remember { mutableStateOf(true) }

    // Minimal Apple-like selection handle fades softly after release
    LaunchedEffect(isDraggingHandle) {
        if (isDraggingHandle) {
            showHandleHint = true
        } else {
            delay(1500L)
            showHandleHint = false
        }
    }
    val frameAlpha by animateFloatAsState(
        targetValue = when {
            isDraggingHandle -> 0.85f
            showHandleHint -> 0.42f
            else -> 0.16f
        },
        animationSpec = tween(260),
        label = "editor-frame-alpha"
    )
    val handleAlpha by animateFloatAsState(
        targetValue = when {
            isDraggingHandle -> 1.0f
            showHandleHint -> 0.65f
            else -> 0.18f
        },
        animationSpec = tween(280),
        label = "editor-handle-alpha"
    )

    // Compute 3-layer foreground subject cutout asynchronously (zero main-thread jank)
    var depthResult by remember {
        mutableStateOf(DepthCutoutResult(null, 0f, DepthSafetyState.DISABLED))
    }
    LaunchedEffect(wallpaper, depthEnabled, depthManualCutoff, depthSensitivity, clockOffsetY) {
        depthResult = WippixDepthCutoutEngine.extractForegroundCutout(
            context = context,
            wallpaper = wallpaper,
            depthEnabled = depthEnabled,
            manualCutoff = depthManualCutoff,
            sensitivity = depthSensitivity,
            manualMaskPath = initialFace.manualMaskPath,
            clockOffsetY = clockOffsetY
        )
    }

    val now = remember { Date() }
    val dateLine = remember(now) { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now) }
    val is24h = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
    val timeLine = remember(is24h, now) { SimpleDateFormat(if (is24h) "HH:mm" else "h:mm", Locale.getDefault()).format(now) }
    val lockCity = remember(prefs) { prefs.getString("weather_location", "").orEmpty() }
    val lockTemp = remember(prefs) { prefs.getInt("weather_temp", 0) }
    val lockCond = remember(prefs) { prefs.getString("weather_condition", "Clear").orEmpty().ifBlank { "Clear" } }
    val batteryPct = remember(context) {
        runCatching {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        }.getOrDefault(84)
    }

    fun persist() {
        LockScreenFaceStore.updateActiveFace(context) { face ->
            face.copy(
                clockStyle = fontStyle,
                clockHeight = stretchY,
                clockWidth = widthScale,
                clockOffsetY = clockOffsetY,
                clockWeight = weightFraction,
                clockOpacity = opacity,
                clockGlass = clockMaterial != "Classic",
                clockMaterial = clockMaterial,
                clockColorArgb = colorArgb,
                depthEnabled = depthEnabled,
                depthManualCutoff = depthManualCutoff,
                depthSensitivity = depthSensitivity,
                lockWidgets = lockWidgets,
                bottomLeftAction = bottomLeftAction,
                bottomRightAction = bottomRightAction
            )
        }
    }

    val clockOffsetPxY = (clockOffsetY * screenHeightDp).roundToInt()

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0D14))) {
        // LAYER 1: Full-bleed Background Wallpaper
        if (wallpaper != null) {
            Image(
                bitmap = wallpaper,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF28344A), Color(0xFF131926), Color(0xFF0A0D14))
                        )
                    )
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x38000000),
                        0.42f to Color(0x08000000),
                        0.76f to Color(0x22000000),
                        1f to Color(0x64000000)
                    )
                )
        )

        // LAYER 2: Date + Vertical-Stretched Clock (sits cleanly BEHIND Layer 3 subject cutout!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 54.dp, start = 18.dp, end = 18.dp)
                .offset { IntOffset(0, clockOffsetPxY.coerceAtLeast(0).dp.roundToPx()) },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (lockCity.isNotBlank()) "$dateLine · $lockCity" else dateLine,
                color = Color(0xF5FFFFFF),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(shadow = Shadow(Color(0x88000000), Offset(0f, 1.5f), 8f)),
                modifier = Modifier.padding(bottom = 4.dp)
            )
            IOS27LiquidGlassClock(
                timeText = timeLine,
                stretchY = stretchY,
                widthScale = widthScale,
                weightFraction = weightFraction,
                fontStyle = fontStyle,
                tintColor = Color(colorArgb),
                opacity = opacity,
                isGlass = clockMaterial != "Classic",
                clockMaterial = clockMaterial,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // LAYER 3: True Foreground Subject Cutout Mask (rendered directly ABOVE the clock!)
        val subjectCutout = depthResult.foregroundCutout
        if (depthEnabled && subjectCutout != null) {
            val maskAlpha by animateFloatAsState(
                targetValue = when (depthResult.safetyState) {
                    DepthSafetyState.TOO_OCCLUDED -> 0.34f // Graceful legibility safeguard
                    DepthSafetyState.ACTIVE, DepthSafetyState.NO_OVERLAP -> 1.0f
                    DepthSafetyState.DISABLED -> 0f
                },
                animationSpec = tween(220),
                label = "editor-depth-mask-alpha"
            )
            Image(
                bitmap = subjectCutout,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = maskAlpha },
                contentScale = ContentScale.Crop
            )
        }

        // LAYER 4A: Interactive Top Bar + Selection Frame + Editable Widget Row
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimal Apple Top Action Bar: Cancel | Depth + Wallpaper + Done
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x52181A22))
                        .border(0.8.dp, Color(0x3DFFFFFF), CircleShape)
                        .clickable {
                            WippixHaptics.tick(view)
                            onBack()
                        }
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Text("Cancel", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Quick Depth Effect Toggle Pill
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (depthEnabled) Color(0x55FFFFFF) else Color(0x52181A22))
                            .border(0.8.dp, if (depthEnabled) Color(0x99FFFFFF) else Color(0x3DFFFFFF), CircleShape)
                            .clickable {
                                WippixHaptics.tick(view)
                                depthEnabled = !depthEnabled
                                persist()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Layers,
                            contentDescription = "Depth Effect",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0x52181A22))
                            .border(0.8.dp, Color(0x3DFFFFFF), CircleShape)
                            .clickable {
                                WippixHaptics.tick(view)
                                onPickWallpaper()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Wallpaper", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF0A84FF))
                            .border(0.8.dp, Color(0x66FFFFFF), CircleShape)
                            .clickable {
                                WippixHaptics.confirm(view)
                                persist()
                                onBack()
                            }
                            .padding(horizontal = 18.dp, vertical = 7.dp)
                    ) {
                        Text("Done", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Minimal Apple Selection Frame directly aligned over Layer 2 Clock (transparent hit layer)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 28.dp)
                    .offset { IntOffset(0, clockOffsetPxY.coerceAtLeast(0).dp.roundToPx()) }
                    .height((98f * stretchY + 12f).dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.1.dp, Color.White.copy(alpha = frameAlpha), RoundedCornerShape(22.dp))
                    // Vertical drag on clock body repositions clockOffsetY so lower digits can tuck behind subject
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                isDraggingHandle = true
                                activeTab = LockEditorSheetTab.FONT_COLOR
                            },
                            onDragEnd = {
                                isDraggingHandle = false
                                persist()
                            },
                            onDragCancel = { isDraggingHandle = false }
                        ) { change, dragAmount ->
                            change.consume()
                            val deltaFrac = dragAmount.y / (screenHeightDp * density)
                            clockOffsetY = (clockOffsetY + deltaFrac).coerceIn(0f, 0.22f)
                        }
                    }
            ) {
                // Minimal Bottom-Center Vertical Stretch Pill (height-first, fades smoothly on release!)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp)
                        .width(64.dp)
                        .height(22.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { isDraggingHandle = true },
                                onDragEnd = {
                                    isDraggingHandle = false
                                    persist()
                                },
                                onDragCancel = { isDraggingHandle = false }
                            ) { change, dragAmount ->
                                change.consume()
                                val nextH = (stretchY + dragAmount.y / 190f).coerceIn(1.0f, 2.85f)
                                if (kotlin.math.abs(nextH - stretchY) > 0.004f) {
                                    stretchY = nextH
                                }
                            }
                        },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = handleAlpha))
                    )
                }

                // Minimal Bottom-Right Curved Corner Handle (height-first + optional subtle horizontal width)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(40.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { isDraggingHandle = true },
                                onDragEnd = {
                                    isDraggingHandle = false
                                    persist()
                                },
                                onDragCancel = { isDraggingHandle = false }
                            ) { change, dragAmount ->
                                change.consume()
                                stretchY = (stretchY + dragAmount.y / 195f).coerceIn(1.0f, 2.85f)
                                if (kotlin.math.abs(dragAmount.x) > kotlin.math.abs(dragAmount.y) * 0.65f) {
                                    widthScale = (widthScale + dragAmount.x / 460f).coerceIn(0.76f, 1.06f)
                                }
                            }
                        },
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Canvas(modifier = Modifier.size(24.dp).padding(4.dp)) {
                        drawArc(
                            color = Color.White.copy(alpha = handleAlpha),
                            startAngle = 0f,
                            sweepAngle = 90f,
                            useCenter = false,
                            style = Stroke(width = 3.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // Live Editable Lock Screen Widget Row (consistent with live Lock Screen!)
            Spacer(Modifier.height(10.dp))
            LockScreenWidgetRow(
                widgetIds = lockWidgets,
                isGlass = isGlass,
                lockCity = lockCity,
                lockTemp = lockTemp,
                lockCond = lockCond,
                batteryPct = batteryPct,
                isChargingNow = false,
                unreadCount = 0,
                now = now,
                editable = true,
                onRemoveWidget = { id ->
                    if (lockWidgets.size > 1) {
                        WippixHaptics.tick(view)
                        lockWidgets = lockWidgets.filterNot { it == id }
                        persist()
                    }
                },
                onTapRowToEdit = {
                    WippixHaptics.tick(view)
                    activeTab = LockEditorSheetTab.WIDGETS
                },
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }

        // LAYER 4B: Independent Bottom Frosted Studio Sheet (NEVER clipped even at 2.85x clock stretch!)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(34.dp))
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xCC1C1B22),
                        1f to Color(0xE0111016)
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        0f to Color(0x48FFFFFF),
                        0.5f to Color(0x1CFFFFFF),
                        1f to Color(0x2EFFFFFF)
                    ),
                    shape = RoundedCornerShape(34.dp)
                )
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                // Sheet Header: Globe | Tab Title | Depth & Widgets quick icons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = "Font & Color",
                        tint = if (activeTab == LockEditorSheetTab.FONT_COLOR) Color.White else Color(0x88FFFFFF),
                        modifier = Modifier
                            .size(22.dp)
                            .clickable {
                                WippixHaptics.tick(view)
                                activeTab = LockEditorSheetTab.FONT_COLOR
                            }
                    )
                    Text(
                        text = when (activeTab) {
                            LockEditorSheetTab.FONT_COLOR -> "Font & Color"
                            LockEditorSheetTab.DEPTH -> "Depth Effect"
                            LockEditorSheetTab.WIDGETS -> "Add Widgets"
                        },
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = "Depth Settings",
                            tint = if (activeTab == LockEditorSheetTab.DEPTH) Color(0xFF64D2FF) else Color(0xAAFFFFFF),
                            modifier = Modifier
                                .size(21.dp)
                                .clickable {
                                    WippixHaptics.tick(view)
                                    activeTab = if (activeTab == LockEditorSheetTab.DEPTH) LockEditorSheetTab.FONT_COLOR else LockEditorSheetTab.DEPTH
                                }
                        )
                        Icon(
                            imageVector = Icons.Default.Widgets,
                            contentDescription = "Lock Widgets",
                            tint = if (activeTab == LockEditorSheetTab.WIDGETS) Color(0xFF64D2FF) else Color(0xAAFFFFFF),
                            modifier = Modifier
                                .size(21.dp)
                                .clickable {
                                    WippixHaptics.tick(view)
                                    activeTab = if (activeTab == LockEditorSheetTab.WIDGETS) LockEditorSheetTab.FONT_COLOR else LockEditorSheetTab.WIDGETS
                                }
                        )
                    }
                }

                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(140))) },
                    label = "lock-editor-sheet-tab"
                ) { tab ->
                    when (tab) {
                        LockEditorSheetTab.FONT_COLOR -> {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                // Horizontal "12" Font Picker Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LOCK_FONT_OPTIONS.forEach { opt ->
                                        val selected = fontStyle == opt.id
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(50.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (selected) Color(0x2EFFFFFF) else Color(0x10FFFFFF))
                                                .border(
                                                    width = if (selected) 1.4.dp else 0.8.dp,
                                                    color = if (selected) Color(0xE0FFFFFF) else Color(0x26FFFFFF),
                                                    shape = RoundedCornerShape(14.dp)
                                                )
                                                .clickable {
                                                    WippixHaptics.tick(view)
                                                    fontStyle = opt.id
                                                    persist()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = opt.label,
                                                color = Color.White,
                                                fontSize = 23.sp,
                                                fontFamily = opt.family,
                                                fontWeight = opt.weight
                                            )
                                        }
                                    }
                                }

                                // Weight / Thickness Slider
                                IOS27LiquidSlider(
                                    value = weightFraction,
                                    onValueChange = {
                                        weightFraction = it
                                        persist()
                                    },
                                    valueRange = 0f..1f,
                                    accentColor = Color.White,
                                    darkTrack = true
                                )

                                // Monochrome & Curated Color Swatches Row (zero rainbow artifacts)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LOCK_COLOR_SWATCHES.forEachIndexed { idx, (_, swatch) ->
                                        val swatchArgb = swatch.toArgb()
                                        val selected = colorArgb == swatchArgb
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .border(
                                                    width = if (selected) 2.2.dp else 1.dp,
                                                    color = if (selected) Color.White else Color(0x3DFFFFFF),
                                                    shape = CircleShape
                                                )
                                                .padding(3.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (idx == 0) {
                                                        Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFAAB4C4)))
                                                    } else {
                                                        Brush.verticalGradient(listOf(swatch, swatch))
                                                    }
                                                )
                                                .clickable {
                                                    WippixHaptics.tick(view)
                                                    colorArgb = swatchArgb
                                                    persist()
                                                }
                                        )
                                    }
                                }

                                // Opacity / Shade Slider
                                IOS27LiquidSlider(
                                    value = opacity,
                                    onValueChange = {
                                        opacity = it
                                        persist()
                                    },
                                    valueRange = 0.20f..1.0f,
                                    accentColor = Color(colorArgb),
                                    darkTrack = true
                                )

                                // Bottom 3-Way Segmented Pill: [ Liquid Glass | Frosted | Classic ]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x24FFFFFF))
                                        .border(0.8.dp, Color(0x2EFFFFFF), CircleShape)
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf("Liquid Glass", "Frosted", "Classic").forEach { matLabel ->
                                        val active = clockMaterial == matLabel
                                        val bg by animateColorAsState(
                                            targetValue = if (active) Color(0x46FFFFFF) else Color.Transparent,
                                            animationSpec = tween(180),
                                            label = "lock-mode-pill"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .clip(CircleShape)
                                                .background(bg)
                                                .clickable {
                                                    WippixHaptics.tick(view)
                                                    clockMaterial = matLabel
                                                    isGlass = matLabel != "Classic"
                                                    persist()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = matLabel,
                                                color = if (active) Color.White else Color(0x99FFFFFF),
                                                fontSize = 13.sp,
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        LockEditorSheetTab.DEPTH -> {
                            val isManual = depthManualCutoff in 0.14f..0.86f
                            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                                // Auto vs Manual Subject Cutout Mode + On/Off
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf("Off" to 0, "Auto Subject" to 1, "Manual Cutout" to 2).forEach { (label, mode) ->
                                        val active = when (mode) {
                                            0 -> !depthEnabled
                                            1 -> depthEnabled && !isManual
                                            else -> depthEnabled && isManual
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp)
                                                .clip(CircleShape)
                                                .background(if (active) Color(0x42FFFFFF) else Color(0x16FFFFFF))
                                                .border(0.8.dp, if (active) Color(0x88FFFFFF) else Color(0x24FFFFFF), CircleShape)
                                                .clickable {
                                                    WippixHaptics.tick(view)
                                                    when (mode) {
                                                        0 -> depthEnabled = false
                                                        1 -> { depthEnabled = true; depthManualCutoff = -1f }
                                                        2 -> {
                                                            depthEnabled = true
                                                            if (!isManual) depthManualCutoff = 0.42f
                                                        }
                                                    }
                                                    persist()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                                        }
                                    }
                                }

                                if (depthEnabled) {
                                    if (isManual) {
                                        Text("Subject Edge Height", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        IOS27LiquidSlider(
                                            value = depthManualCutoff.coerceIn(0.15f, 0.85f),
                                            onValueChange = {
                                                depthManualCutoff = it
                                                persist()
                                            },
                                            valueRange = 0.15f..0.85f,
                                            accentColor = Color(0xFF64D2FF),
                                            darkTrack = true
                                        )
                                    } else {
                                        Text("Edge Sensitivity", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        IOS27LiquidSlider(
                                            value = depthSensitivity,
                                            onValueChange = {
                                                depthSensitivity = it
                                                persist()
                                            },
                                            valueRange = 0.2f..0.9f,
                                            accentColor = Color(0xFF64D2FF),
                                            darkTrack = true
                                        )
                                    }
                                }

                                // Subtle Horizontal Width & Reset Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Clock Width", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        "Reset Layout",
                                        color = Color(0xFF64D2FF),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            WippixHaptics.tick(view)
                                            stretchY = 1.12f
                                            widthScale = 0.94f
                                            clockOffsetY = 0f
                                            persist()
                                        }
                                    )
                                }
                                IOS27LiquidSlider(
                                    value = widthScale,
                                    onValueChange = {
                                        widthScale = it
                                        persist()
                                    },
                                    valueRange = 0.76f..1.06f,
                                    accentColor = Color.White,
                                    darkTrack = true
                                )
                            }
                        }

                        LockEditorSheetTab.WIDGETS -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    "Tap to add or remove (up to 4 widgets)",
                                    color = Color(0xAAFFFFFF),
                                    fontSize = 12.sp
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LOCK_WIDGET_CATALOG.forEach { item ->
                                        val isAdded = lockWidgets.contains(item.id)
                                        Column(
                                            modifier = Modifier
                                                .width(86.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(if (isAdded) Color(0x33FFFFFF) else Color(0x14FFFFFF))
                                                .border(
                                                    width = if (isAdded) 1.2.dp else 0.8.dp,
                                                    color = if (isAdded) Color(0xBBFFFFFF) else Color(0x26FFFFFF),
                                                    shape = RoundedCornerShape(18.dp)
                                                )
                                                .clickable {
                                                    WippixHaptics.tick(view)
                                                    lockWidgets = if (isAdded) {
                                                        if (lockWidgets.size > 1) lockWidgets.filterNot { it == item.id } else lockWidgets
                                                    } else {
                                                        (lockWidgets + item.id).takeLast(4)
                                                    }
                                                    persist()
                                                }
                                                .padding(horizontal = 8.dp, vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isAdded) Color(0xFF0A84FF) else Color(0x28FFFFFF)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    if (isAdded) Icons.Default.Check else item.icon,
                                                    contentDescription = item.title,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Text(item.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            Text(item.subtitle, color = Color(0x99FFFFFF), fontSize = 10.sp, maxLines = 1)
                                        }
                                    }
                                }
                                // Customizable Bottom-Left & Bottom-Right Lock Screen Corner Buttons (iOS 26/27)
                                Text(
                                    "Bottom Corner Controls (tap to cycle)",
                                    color = Color(0xAAFFFFFF),
                                    fontSize = 11.5.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    listOf(
                                        Triple("Left", bottomLeftAction) { nextId: String -> bottomLeftAction = nextId; persist() },
                                        Triple("Right", bottomRightAction) { nextId: String -> bottomRightAction = nextId; persist() }
                                    ).forEach { (side, currentId, onPick) ->
                                        val sc = findLockCornerShortcut(currentId)
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color(0x22FFFFFF))
                                                .border(0.8.dp, Color(0x44FFFFFF), RoundedCornerShape(14.dp))
                                                .clickable {
                                                    WippixHaptics.tick(view)
                                                    val idx = WIPPIX_LOCK_CORNER_SHORTCUTS.indexOfFirst { it.id == currentId }
                                                    val next = WIPPIX_LOCK_CORNER_SHORTCUTS[(idx + 1) % WIPPIX_LOCK_CORNER_SHORTCUTS.size]
                                                    onPick(next.id)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(sc.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Column {
                                                Text("$side Button", color = Color(0x99FFFFFF), fontSize = 10.sp)
                                                Text(sc.label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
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
}
