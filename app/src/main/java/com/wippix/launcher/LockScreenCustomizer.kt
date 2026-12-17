package com.wippix.launcher

import android.content.Context
import android.os.BatteryManager
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LockNotificationItem(
    val app: String,
    val title: String,
    val text: String,
    val packageName: String
)

private data class MeshColorOption(
    val id: String,
    val label: String,
    val color: Color
)

private val MESH_PALETTE = listOf(
    MeshColorOption("red", "Red", Color(0xFFFF3B30)),
    MeshColorOption("orange", "Orange", Color(0xFFFF9500)),
    MeshColorOption("amber", "Gold", Color(0xFFFFCC00)),
    MeshColorOption("emerald", "Emerald", Color(0xFF34C759)),
    MeshColorOption("teal", "Teal", Color(0xFF00C7BE)),
    MeshColorOption("cyan", "Cyan", Color(0xFF32ADE6)),
    MeshColorOption("blue", "Ocean", Color(0xFF007AFF)),
    MeshColorOption("indigo", "Indigo", Color(0xFF5856D6)),
    MeshColorOption("violet", "Violet", Color(0xFFAF52DE)),
    MeshColorOption("pink", "Magenta", Color(0xFFFF2D55))
)

/**
 * Full-screen interactive iOS 26 / iOS 27 Lock Screen Studio:
 * - Wallpaper Switcher Carousel + "+" Add New Lock Screen card
 * - Custom Multi-Color Mesh Gradient Wallpaper (toggle multiple colors on/off live, deselect red, etc.)
 * - Tap-to-edit Clock Sheet (Font, Glass/Solid, Opacity slider down to 15% translucent glass, Color)
 * - Draggable bottom-right corner handle on the clock to stretch it into the giant iOS 26 tall clock
 * - "Add" -> "Set as Wallpaper Pair" confirmation sheet
 */
@Composable
internal fun LockScreenCustomizer(
    wallpaper: ImageBitmap?,
    onPickWallpaper: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val prefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }

    // Persisted lock screen state
    var clockStyle by remember { mutableStateOf(prefs.getString("lock_clock_style", "Classic") ?: "Classic") }
    var clockColorName by remember { mutableStateOf(prefs.getString("lock_clock_color", "White") ?: "White") }
    var glassClock by remember { mutableStateOf(prefs.getBoolean("lock_clock_glass", true)) }
    var clockOpacity by remember { mutableFloatStateOf(prefs.getFloat("lock_clock_opacity", 0.22f).coerceIn(0.10f, 1f)) }
    var clockStretch by remember { mutableFloatStateOf(prefs.getFloat("lock_clock_height", 1.0f).coerceIn(0.85f, 2.35f)) }
    var clockSize by remember { mutableFloatStateOf(prefs.getFloat("lock_clock_size", 1.0f).coerceIn(0.85f, 1.30f)) }

    var useCustomMesh by remember { mutableStateOf(prefs.getBoolean("lock_use_custom_color", true)) }
    var selectedMeshIds by remember {
        val saved = prefs.getString("lock_custom_colors", "cyan,blue,indigo,violet")
            .orEmpty().split(",").filter { it.isNotBlank() }.toSet()
        mutableStateOf(if (saved.isEmpty()) setOf("cyan", "blue", "indigo", "violet") else saved)
    }

    var showWidgets by remember { mutableStateOf(prefs.getBoolean("lock_widgets_enabled", true)) }
    var selectedWidgets by remember {
        mutableStateOf(
            prefs.getStringSet("lock_widgets_selected", setOf("Weather", "Calendar"))?.toSet()
                ?: setOf("Weather", "Calendar")
        )
    }
    var leftShortcut by remember { mutableStateOf(prefs.getString("lock_left_shortcut", "Flashlight") ?: "Flashlight") }
    var rightShortcut by remember { mutableStateOf(prefs.getString("lock_right_shortcut", "Camera") ?: "Camera") }

    // Editor UI modes: false = Live Fullscreen Editor, true = Switcher Carousel with "+" card
    var inSwitcherMode by remember { mutableStateOf(false) }
    // Active bottom sheet: null | "clock" | "colors" | "widgets" | "apply"
    var activeSheet by remember { mutableStateOf<String?>(null) }

    var currentTime by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    var currentDate by remember { mutableStateOf(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())) }
    var batteryPercent by remember { mutableStateOf(86) }

    LaunchedEffect(Unit) {
        while (true) {
            val now = Date()
            currentTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            currentDate = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now)
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            batteryPercent = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 86
            delay(5000)
        }
    }

    val clockColor = when (clockColorName) {
        "Ice" -> Color(0xFFD7EEFF)
        "Violet" -> Color(0xFFE3D8FF)
        "Mint" -> Color(0xFFD2F8E8)
        "Amber" -> Color(0xFFFFE8C2)
        "Rose" -> Color(0xFFFFD1E3)
        "Cyan" -> Color(0xFFB8F2FF)
        else -> Color.White
    }

    val activeMeshColors = remember(selectedMeshIds) {
        val picked = MESH_PALETTE.filter { it.id in selectedMeshIds }.map { it.color }
        if (picked.isEmpty()) listOf(Color(0xFF007AFF), Color(0xFF5856D6)) else picked
    }

    fun saveAllSettings(applyPair: Boolean) {
        prefs.edit()
            .putString("lock_clock_style", clockStyle)
            .putString("lock_clock_color", clockColorName)
            .putBoolean("lock_clock_glass", glassClock)
            .putFloat("lock_clock_opacity", clockOpacity)
            .putFloat("lock_clock_height", clockStretch)
            .putFloat("lock_clock_size", clockSize)
            .putBoolean("lock_use_custom_color", useCustomMesh)
            .putString("lock_custom_colors", selectedMeshIds.joinToString(","))
            .putBoolean("lock_widgets_enabled", showWidgets)
            .putStringSet("lock_widgets_selected", selectedWidgets)
            .putString("lock_left_shortcut", leftShortcut)
            .putString("lock_right_shortcut", rightShortcut)
            .putBoolean("lock_wallpaper_pair_applied", applyPair)
            .apply()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF05070E))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { activeSheet = null }
            )
    ) {
        AnimatedContent(
            targetState = inSwitcherMode,
            transitionSpec = {
                (fadeIn(tween(240)) + scaleIn(initialScale = 0.94f, animationSpec = WippixSprings.sheet())) togetherWith
                    (fadeOut(tween(180)) + scaleOut(targetScale = 0.94f))
            },
            label = "lock-switcher-transition"
        ) { switcher ->
            if (switcher) {
                // iOS Lock Screen Switcher Carousel with "+" Add New Card
                LockScreenSwitcherGallery(
                    wallpaper = wallpaper,
                    time = currentTime,
                    date = currentDate,
                    activeMeshColors = activeMeshColors,
                    useCustomMesh = useCustomMesh,
                    clockStyle = clockStyle,
                    clockColor = clockColor,
                    clockOpacity = clockOpacity,
                    clockStretch = clockStretch,
                    onSelectPreset = { colors, stretch, opacity, useMesh ->
                        WippixHaptics.tap(view)
                        useCustomMesh = useMesh
                        if (colors.isNotEmpty()) selectedMeshIds = colors
                        clockStretch = stretch
                        clockOpacity = opacity
                        inSwitcherMode = false
                    },
                    onAddNew = {
                        WippixHaptics.confirm(view)
                        useCustomMesh = true
                        selectedMeshIds = setOf("cyan", "blue", "indigo", "violet")
                        clockOpacity = 0.15f
                        clockStretch = 1.65f
                        inSwitcherMode = false
                        activeSheet = "colors"
                    },
                    onClose = { inSwitcherMode = false }
                )
            } else {
                // Live Full-Screen Lock Screen Editor
                Box(Modifier.fillMaxSize()) {
                    // 1. Live Wallpaper / Custom Multi-Color Mesh Backdrop
                    LockWallpaperBackdrop(
                        wallpaper = wallpaper,
                        useCustomMesh = useCustomMesh,
                        meshColors = activeMeshColors
                    )

                    // 2. Top Bar: Cancel | Gallery Switcher | Add
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassActionPill(text = "Cancel") {
                            WippixHaptics.tick(view)
                            onBack()
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.34f))
                                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                    .clickable {
                                        WippixHaptics.tap(view)
                                        activeSheet = null
                                        inSwitcherMode = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.ViewCarousel,
                                    contentDescription = "Lock Screen Gallery",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF0A84FF))
                                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                    .clickable {
                                        WippixHaptics.confirm(view)
                                        activeSheet = "apply"
                                    }
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Add", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 3. Center-Top Interactive Lock Screen Clock + Drag-to-Stretch Corner Handle
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(top = 64.dp, start = 22.dp, end = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = currentDate,
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        // Interactive Clock Bounding Box with Bottom-Right Corner Stretch Handle
                        val animatedStretch by animateFloatAsState(
                            targetValue = clockStretch,
                            animationSpec = WippixSprings.sheet(),
                            label = "clock-stretch"
                        )
                        val boxHeightDp = (104f * animatedStretch).dp

                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .height(boxHeightDp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    if (activeSheet == "clock") Color.White.copy(alpha = 0.09f)
                                    else Color.White.copy(alpha = 0.04f)
                                )
                                .border(
                                    width = if (activeSheet == "clock") 1.8.dp else 1.1.dp,
                                    color = Color.White.copy(alpha = if (activeSheet == "clock") 0.85f else 0.45f),
                                    shape = RoundedCornerShape(24.dp)
                                )
                                .clickable {
                                    WippixHaptics.tap(view)
                                    activeSheet = if (activeSheet == "clock") null else "clock"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            LockClockDisplay(
                                time = currentTime,
                                style = clockStyle,
                                color = clockColor,
                                glass = glassClock,
                                opacity = clockOpacity,
                                sizeScale = clockSize,
                                stretchY = animatedStretch
                            )

                            // Signature iOS 26 Draggable Bottom-Right Corner Handle (drag down to stretch!)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(44.dp)
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { WippixHaptics.tick(view) },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                val delta = dragAmount.y / with(density) { 120.dp.toPx() }
                                                clockStretch = (clockStretch + delta).coerceIn(0.85f, 2.35f)
                                            },
                                            onDragEnd = {
                                                WippixHaptics.tap(view)
                                                prefs.edit().putFloat("lock_clock_height", clockStretch).apply()
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.BottomEnd
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(22.dp)
                                ) {
                                    drawArc(
                                        color = Color.White,
                                        startAngle = 0f,
                                        sweepAngle = 90f,
                                        useCenter = false,
                                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Tap clock for font & opacity · Drag corner down to stretch (${(clockOpacity * 100).toInt()}%)",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 6.dp)
                        )

                        // Lock Screen Widgets Row
                        if (showWidgets && selectedWidgets.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                                    .clickable {
                                        WippixHaptics.tap(view)
                                        activeSheet = if (activeSheet == "widgets") null else "widgets"
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                selectedWidgets.forEach { w ->
                                    LockMiniWidgetBadge(label = w, battery = batteryPercent)
                                }
                            }
                        }
                    }

                    // 4. Bottom Shortcuts + Floating Customization Dock (hidden while a sheet is open)
                    if (activeSheet == null) {
                        Column(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            // Bottom Left & Right Shortcut Circles (tap to cycle)
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                LockShortcutCircle(label = leftShortcut) {
                                    WippixHaptics.tick(view)
                                    leftShortcut = nextLockShortcut(leftShortcut)
                                }
                                LockShortcutCircle(label = rightShortcut) {
                                    WippixHaptics.tick(view)
                                    rightShortcut = nextLockShortcut(rightShortcut)
                                }
                            }

                            // Bottom iOS Studio Tool Bar
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(26.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StudioToolChip(
                                    icon = Icons.Rounded.ColorLens,
                                    label = "Custom Color",
                                    active = useCustomMesh
                                ) {
                                    WippixHaptics.tap(view)
                                    useCustomMesh = true
                                    activeSheet = "colors"
                                }
                                StudioToolChip(
                                    icon = Icons.Rounded.Image,
                                    label = "Photo",
                                    active = !useCustomMesh
                                ) {
                                    WippixHaptics.tap(view)
                                    useCustomMesh = false
                                    onPickWallpaper()
                                }
                                StudioToolChip(
                                    icon = Icons.Rounded.Schedule,
                                    label = "Clock",
                                    active = false
                                ) {
                                    WippixHaptics.tap(view)
                                    activeSheet = "clock"
                                }
                                StudioToolChip(
                                    icon = Icons.Rounded.Widgets,
                                    label = "Widgets",
                                    active = showWidgets
                                ) {
                                    WippixHaptics.tap(view)
                                    activeSheet = "widgets"
                                }
                            }
                        }
                    }

                    // 5. Animated Bottom Sheets (Clock Font/Opacity, Multi-Color Mesh Picker, Widgets, Apply Pair)
                    AnimatedVisibility(
                        visible = activeSheet != null,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        enter = slideInVertically(WippixSprings.sheet()) { it } + fadeIn(tween(180)),
                        exit = slideOutVertically(WippixSprings.sheet()) { it } + fadeOut(tween(150))
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                                .background(Color(0xE8121622))
                                .border(
                                    1.dp,
                                    Color.White.copy(alpha = 0.18f),
                                    RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
                                )
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 18.dp)
                        ) {
                            when (activeSheet) {
                                "clock" -> ClockEditorSheet(
                                    clockStyle = clockStyle,
                                    onStyleChange = { WippixHaptics.tick(view); clockStyle = it },
                                    glassClock = glassClock,
                                    onGlassChange = { WippixHaptics.tick(view); glassClock = it },
                                    opacity = clockOpacity,
                                    onOpacityChange = { clockOpacity = it },
                                    stretch = clockStretch,
                                    onStretchChange = { clockStretch = it },
                                    colorName = clockColorName,
                                    onColorChange = { WippixHaptics.tick(view); clockColorName = it },
                                    onClose = { activeSheet = null }
                                )

                                "colors" -> CustomColorMeshSheet(
                                    selectedIds = selectedMeshIds,
                                    onToggleColor = { id ->
                                        WippixHaptics.tick(view)
                                        selectedMeshIds = if (id in selectedMeshIds) {
                                            if (selectedMeshIds.size > 1) selectedMeshIds - id else selectedMeshIds
                                        } else {
                                            selectedMeshIds + id
                                        }
                                    },
                                    onClose = { activeSheet = null }
                                )

                                "widgets" -> LockWidgetsSheet(
                                    showWidgets = showWidgets,
                                    onShowWidgetsChange = { WippixHaptics.tick(view); showWidgets = it },
                                    selectedWidgets = selectedWidgets,
                                    onToggleWidget = { w ->
                                        WippixHaptics.tick(view)
                                        selectedWidgets = if (w in selectedWidgets) selectedWidgets - w else selectedWidgets + w
                                    },
                                    onClose = { activeSheet = null }
                                )

                                "apply" -> ApplyWallpaperPairSheet(
                                    onSetPair = {
                                        WippixHaptics.confirm(view)
                                        saveAllSettings(applyPair = true)
                                        Toast.makeText(context, "Set as Wallpaper Pair ✓", Toast.LENGTH_SHORT).show()
                                        activeSheet = null
                                        onBack()
                                    },
                                    onLockOnly = {
                                        WippixHaptics.tap(view)
                                        saveAllSettings(applyPair = false)
                                        Toast.makeText(context, "Lock Screen saved ✓", Toast.LENGTH_SHORT).show()
                                        activeSheet = null
                                        onBack()
                                    },
                                    onCancel = { activeSheet = null }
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
private fun LockWallpaperBackdrop(
    wallpaper: ImageBitmap?,
    useCustomMesh: Boolean,
    meshColors: List<Color>
) {
    if (!useCustomMesh && wallpaper != null) {
        Image(
            bitmap = wallpaper,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x28000000), Color(0x0E000000), Color(0x52000000))
                    )
                )
        )
    } else {
        // Multi-color glowing mesh gradient (blends any combination of selected swatches seamlessly)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(Color(0xFF070A14))

            val anchors = listOf(
                Offset(w * 0.18f, h * 0.18f),
                Offset(w * 0.84f, h * 0.24f),
                Offset(w * 0.24f, h * 0.62f),
                Offset(w * 0.80f, h * 0.78f),
                Offset(w * 0.50f, h * 0.45f),
                Offset(w * 0.50f, h * 0.88f)
            )
            meshColors.forEachIndexed { idx, color ->
                val center = anchors[idx % anchors.size]
                val radius = w * (0.95f - (idx % 3) * 0.10f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = 0.86f), color.copy(alpha = 0.30f), Color.Transparent),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }
            // Subtle bottom contrast vignette
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0x14000000), Color.Transparent, Color(0x45000000))
                )
            )
        }
    }
}

@Composable
private fun LockClockDisplay(
    time: String,
    style: String,
    color: Color,
    glass: Boolean,
    opacity: Float,
    sizeScale: Float,
    stretchY: Float
) {
    val fontFamily = when (style) {
        "Serif" -> FontFamily.Serif
        "Rounded", "Thin" -> FontFamily.SansSerif
        else -> FontFamily.Default
    }
    val fontWeight = when (style) {
        "Thin" -> FontWeight.Thin
        "Bold", "Tall" -> FontWeight.Black
        "Rounded" -> FontWeight.ExtraBold
        else -> FontWeight.Bold
    }

    val effectiveAlpha = if (glass) opacity.coerceIn(0.10f, 0.95f) else 1f

    Box(contentAlignment = Alignment.Center) {
        // Soft glass rim glow behind translucent numbers
        if (glass) {
            Text(
                text = time,
                color = Color.White.copy(alpha = (opacity * 0.45f).coerceIn(0.08f, 0.40f)),
                fontSize = (78f * sizeScale).sp,
                fontFamily = fontFamily,
                fontWeight = fontWeight,
                letterSpacing = (-2.5).sp,
                modifier = Modifier.graphicsLayer {
                    scaleY = stretchY
                    transformOrigin = TransformOrigin.Center
                }
            )
        }
        Text(
            text = time,
            color = color.copy(alpha = effectiveAlpha),
            fontSize = (78f * sizeScale).sp,
            fontFamily = fontFamily,
            fontWeight = fontWeight,
            letterSpacing = (-2.5).sp,
            modifier = Modifier.graphicsLayer {
                scaleY = stretchY
                transformOrigin = TransformOrigin.Center
            }
        )
    }
}

@Composable
private fun ClockEditorSheet(
    clockStyle: String,
    onStyleChange: (String) -> Unit,
    glassClock: Boolean,
    onGlassChange: (Boolean) -> Unit,
    opacity: Float,
    onOpacityChange: (Float) -> Unit,
    stretch: Float,
    onStretchChange: (Float) -> Unit,
    colorName: String,
    onColorChange: (String) -> Unit,
    onClose: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SheetHeader(title = "Font & Color", onClose = onClose)

        // Font selector row
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Classic", "Rounded", "Serif", "Thin", "Bold", "Tall").forEach { style ->
                val selected = clockStyle == style
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) Color(0xFF0A84FF) else Color.White.copy(alpha = 0.09f))
                        .border(
                            1.dp,
                            if (selected) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onStyleChange(style) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(style, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Glass vs Solid toggle + Quick 15% preset
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("Glass" to true, "Solid" to false).forEach { (label, isGlass) ->
                val active = glassClock == isGlass
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.07f))
                        .clickable { onGlassChange(isGlass) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF32ADE6).copy(alpha = 0.24f))
                    .border(1.dp, Color(0xFF66D1FF).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .clickable {
                        onGlassChange(true)
                        onOpacityChange(0.15f)
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text("15% Glass", color = Color(0xFF9BE7FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Opacity Slider (10% - 100%)
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Glass Opacity", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("${(opacity * 100).toInt()}%", color = Color(0xFF66D1FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            IOS27LiquidSlider(
                value = opacity,
                onValueChange = { onGlassChange(true); onOpacityChange(it) },
                valueRange = 0.10f..1.0f,
                accentColor = Color(0xFF0A84FF),
                darkTrack = true
            )
        }

        // Clock Stretch Height Slider (mirrors corner drag handle)
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Tall Clock Stretch", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("${String.format(Locale.US, "%.2f", stretch)}x", color = Color(0xFF66D1FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            IOS27LiquidSlider(
                value = stretch,
                onValueChange = onStretchChange,
                valueRange = 0.85f..2.35f,
                accentColor = Color(0xFF0A84FF),
                darkTrack = true
            )
        }

        // Clock Color Swatches
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                "White" to Color.White,
                "Ice" to Color(0xFFD7EEFF),
                "Cyan" to Color(0xFFB8F2FF),
                "Violet" to Color(0xFFE3D8FF),
                "Mint" to Color(0xFFD2F8E8),
                "Amber" to Color(0xFFFFE8C2),
                "Rose" to Color(0xFFFFD1E3)
            ).forEach { (name, swatch) ->
                val selected = colorName == name
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) Color(0xFF0A84FF) else Color.White.copy(alpha = 0.35f),
                            shape = CircleShape
                        )
                        .clickable { onColorChange(name) }
                )
            }
        }
    }
}

@Composable
private fun CustomColorMeshSheet(
    selectedIds: Set<String>,
    onToggleColor: (String) -> Unit,
    onClose: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SheetHeader(title = "Custom Color Wallpaper", onClose = onClose)
        Text(
            text = "Tap multiple colors to blend your custom mesh wallpaper (tap a selected color to remove it).",
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MESH_PALETTE.forEach { option ->
                val selected = option.id in selectedIds
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.clickable { onToggleColor(option.id) }
                ) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(option.color)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Text(
                        text = option.label,
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
private fun LockWidgetsSheet(
    showWidgets: Boolean,
    onShowWidgetsChange: (Boolean) -> Unit,
    selectedWidgets: Set<String>,
    onToggleWidget: (String) -> Unit,
    onClose: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SheetHeader(title = "Lock Screen Widgets", onClose = onClose)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Show Widgets Row", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (showWidgets) Color(0xFF34C759) else Color.White.copy(alpha = 0.16f))
                    .clickable { onShowWidgetsChange(!showWidgets) }
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(if (showWidgets) "ON" else "OFF", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Weather", "Calendar", "Battery", "Activity").forEach { widget ->
                val active = widget in selectedWidgets
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) Color(0xFF0A84FF) else Color.White.copy(alpha = 0.08f))
                        .clickable { onToggleWidget(widget) }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(widget, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ApplyWallpaperPairSheet(
    onSetPair: () -> Unit,
    onLockOnly: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "Set as Wallpaper Pair",
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Apply your customized clock, glass opacity, and wallpaper to your Lock Screen and Home Screen.",
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0A84FF))
                .clickable(onClick = onSetPair)
                .padding(vertical = 15.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Set as Wallpaper Pair", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.11f))
                .clickable(onClick = onLockOnly)
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Customize Lock Screen Only", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            "Cancel",
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 14.sp,
            modifier = Modifier
                .clickable(onClick = onCancel)
                .padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun LockScreenSwitcherGallery(
    wallpaper: ImageBitmap?,
    time: String,
    date: String,
    activeMeshColors: List<Color>,
    useCustomMesh: Boolean,
    clockStyle: String,
    clockColor: Color,
    clockOpacity: Float,
    clockStretch: Float,
    onSelectPreset: (Set<String>, Float, Float, Boolean) -> Unit,
    onAddNew: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Lock Screens", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            GlassActionPill(text = "Done", onClick = onClose)
        }

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Card 1: Current Lock Screen
            SwitcherPreviewCard(
                title = "Current",
                wallpaper = wallpaper,
                useCustomMesh = useCustomMesh,
                meshColors = activeMeshColors,
                time = time,
                date = date,
                clockStyle = clockStyle,
                clockColor = clockColor,
                clockOpacity = clockOpacity,
                clockStretch = clockStretch,
                onClick = onClose
            )

            // Card 2: iOS 26 Viral 15% Tall Glass Preset (Cyan/Blue/Indigo/Violet, no red!)
            SwitcherPreviewCard(
                title = "Liquid Glass Tall",
                wallpaper = null,
                useCustomMesh = true,
                meshColors = listOf(Color(0xFF32ADE6), Color(0xFF007AFF), Color(0xFF5856D6), Color(0xFFAF52DE)),
                time = time,
                date = date,
                clockStyle = "Bold",
                clockColor = Color.White,
                clockOpacity = 0.15f,
                clockStretch = 1.85f,
                onClick = { onSelectPreset(setOf("cyan", "blue", "indigo", "violet"), 1.85f, 0.15f, true) }
            )

            // Card 3: Emerald Aurora Preset
            SwitcherPreviewCard(
                title = "Aurora Mint",
                wallpaper = null,
                useCustomMesh = true,
                meshColors = listOf(Color(0xFF34C759), Color(0xFF00C7BE), Color(0xFF007AFF)),
                time = time,
                date = date,
                clockStyle = "Rounded",
                clockColor = Color(0xFFD2F8E8),
                clockOpacity = 0.25f,
                clockStretch = 1.45f,
                onClick = { onSelectPreset(setOf("emerald", "teal", "blue"), 1.45f, 0.25f, true) }
            )

            // Card 4: "+" Add New Lock Screen Card
            Box(
                Modifier
                    .width(220.dp)
                    .height(430.dp)
                    .clip(RoundedCornerShape(34.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(34.dp))
                    .clickable(onClick = onAddNew),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0A84FF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Add New",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Text("Add New", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Text(
            "Swipe to switch presets or tap + to design a new Lock Screen",
            color = Color.White.copy(alpha = 0.62f),
            fontSize = 12.sp
        )
    }
}

@Composable
private fun SwitcherPreviewCard(
    title: String,
    wallpaper: ImageBitmap?,
    useCustomMesh: Boolean,
    meshColors: List<Color>,
    time: String,
    date: String,
    clockStyle: String,
    clockColor: Color,
    clockOpacity: Float,
    clockStretch: Float,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier
                .width(220.dp)
                .height(430.dp)
                .clip(RoundedCornerShape(34.dp))
                .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(34.dp))
                .clickable(onClick = onClick)
        ) {
            LockWallpaperBackdrop(wallpaper = wallpaper, useCustomMesh = useCustomMesh, meshColors = meshColors)
            Column(
                Modifier.fillMaxSize().padding(top = 42.dp, start = 14.dp, end = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(date, color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                LockClockDisplay(
                    time = time,
                    style = clockStyle,
                    color = clockColor,
                    glass = true,
                    opacity = clockOpacity,
                    sizeScale = 0.58f,
                    stretchY = clockStretch
                )
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text("Customize", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(title, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SheetHeader(title: String, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun GlassActionPill(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.36f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StudioToolChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) Color(0xFF66D1FF) else Color.White,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = if (active) Color(0xFF66D1FF) else Color.White.copy(alpha = 0.85f),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun LockMiniWidgetBadge(label: String, battery: Int) {
    val icon = when (label) {
        "Weather" -> Icons.Rounded.WbSunny
        "Calendar" -> Icons.Rounded.CalendarToday
        "Battery" -> Icons.Rounded.BatteryChargingFull
        else -> Icons.Rounded.AutoAwesome
    }
    val text = when (label) {
        "Weather" -> "22°"
        "Battery" -> "$battery%"
        "Calendar" -> "Today"
        else -> "Active"
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.28f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LockShortcutCircle(label: String, onClick: () -> Unit) {
    val icon = when (label) {
        "Camera" -> Icons.Rounded.CameraAlt
        "Wippix AI" -> Icons.Rounded.AutoAwesome
        else -> Icons.Rounded.FlashlightOn
    }
    Box(
        Modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.36f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

private fun nextLockShortcut(current: String): String {
    val options = listOf("Flashlight", "Camera", "Wippix AI")
    val idx = options.indexOf(current)
    return options[(idx + 1) % options.size]
}
