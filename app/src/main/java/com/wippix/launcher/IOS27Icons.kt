package com.wippix.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal enum class IOS27CoreIcon {
    CLOCK,
    CALENDAR,
    PHONE,
    MESSAGES,
    CAMERA,
    PHOTOS,
    BROWSER,
    SETTINGS,
    CALCULATOR,
    WEATHER,
    COMPASS,
    NOTES,
    MUSIC
}

internal fun matchIOS27CoreIcon(packageName: String, label: String): IOS27CoreIcon? {
    val pkg = packageName.lowercase(Locale.ROOT)
    val lbl = label.lowercase(Locale.ROOT)
    return when {
        pkg.contains("deskclock") || pkg.contains("clock") || lbl == "clock" -> IOS27CoreIcon.CLOCK
        pkg.contains("calendar") || lbl == "calendar" -> IOS27CoreIcon.CALENDAR
        pkg.contains("dialer") || pkg.contains("telecom") || lbl == "phone" -> IOS27CoreIcon.PHONE
        pkg.contains("messaging") || pkg.contains("mms") || lbl == "messages" -> IOS27CoreIcon.MESSAGES
        pkg.contains("camera") || lbl == "camera" -> IOS27CoreIcon.CAMERA
        pkg.contains("gallery") || pkg.contains("photos") || lbl == "photos" || lbl == "gallery" -> IOS27CoreIcon.PHOTOS
        pkg.contains("sbrowser") || pkg.contains("browser") || lbl == "safari" || lbl == "internet" -> IOS27CoreIcon.BROWSER
        pkg == "com.android.settings" || lbl == "settings" -> IOS27CoreIcon.SETTINGS
        pkg.contains("calculator") || lbl == "calculator" -> IOS27CoreIcon.CALCULATOR
        pkg.contains("weather") || lbl == "weather" -> IOS27CoreIcon.WEATHER
        pkg.contains("compass") || lbl == "compass" -> IOS27CoreIcon.COMPASS
        pkg.contains("notes") || pkg.contains("keep") || lbl == "notes" -> IOS27CoreIcon.NOTES
        pkg.contains("music") || lbl == "music" -> IOS27CoreIcon.MUSIC
        else -> null
    }
}

internal fun tintColorForAppearance(appearance: String): Color? = when (appearance) {
    "Tinted · Blue" -> Color(0xFF4BA3FF)
    "Tinted · Violet" -> Color(0xFFA882FF)
    "Tinted · Mint" -> Color(0xFF4BE0B8)
    "Tinted · Rose" -> Color(0xFFFF7FA3)
    "Tinted · Gold" -> Color(0xFFFFC45E)
    else -> null
}

/**
 * Renders an authentic iOS 27 Liquid Glass app icon tile with:
 * - True continuous squircle proportions (22.5% corner radius)
 * - Diagonal specular Liquid Glass rim catchlight (top-left & bottom-right)
 * - Native iOS 27 live artwork for core apps (Clock, Calendar, Camera, Phone, Messages, etc.)
 * - Clear Glass, Dark Glass, and Tinted Glass Liquid Glass modes
 */
@Composable
internal fun IOS27AppIconTile(
    bitmap: ImageBitmap,
    packageName: String,
    label: String,
    size: Dp,
    appearance: String,
    hasCustomBitmap: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cornerRadius = size * 0.225f
    val shape = RoundedCornerShape(cornerRadius)
    val tintAccent = tintColorForAppearance(appearance)
    val isClearGlass = appearance == "Clear Glass"
    val isDarkGlass = appearance == "Dark Icons"
    val isTintedGlass = tintAccent != null
    val useIOS27CoreArtwork = !hasCustomBitmap && (
        appearance == "iOS 27 Glass" ||
            appearance == "Wippix iOS-inspired appearance" ||
            appearance == "Dark Icons" ||
            appearance == "Light Icons"
        )
    val coreIcon = if (useIOS27CoreArtwork) matchIOS27CoreIcon(packageName, label) else null

    when {
        isClearGlass -> {
            // Signature iOS 26/27 Clear Liquid Glass icon over live wallpaper
            LiquidGlassPanel(
                modifier = modifier.size(size),
                shape = shape,
                dockStyle = true,
                cornerRadiusDp = cornerRadius.value,
                tintOverride = Color(0xFFF6FAFF),
                tintAlphaOverride = 0.16f,
                frostStrength = 0.72f,
                refractionStrength = 1.15f
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = label,
                        modifier = Modifier.fillMaxSize(0.70f).clip(RoundedCornerShape(cornerRadius * 0.65f)),
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(Color(0xF2FFFFFF))
                    )
                }
            }
        }

        isTintedGlass && tintAccent != null -> {
            // iOS 26/27 Tinted Liquid Glass icon
            LiquidGlassPanel(
                modifier = modifier.size(size),
                shape = shape,
                dockStyle = true,
                cornerRadiusDp = cornerRadius.value,
                tintOverride = Color(0xFF10131A),
                tintAlphaOverride = 0.56f,
                frostStrength = 0.80f,
                refractionStrength = 1.05f
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    tintAccent.copy(alpha = 0.24f),
                                    Color.Transparent,
                                    tintAccent.copy(alpha = 0.14f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val matrix = remember(tintAccent) {
                        val r = tintAccent.red
                        val g = tintAccent.green
                        val b = tintAccent.blue
                        ColorMatrix(
                            floatArrayOf(
                                0.30f * r, 0.59f * r, 0.11f * r, 0f, 18f * r,
                                0.30f * g, 0.59f * g, 0.11f * g, 0f, 18f * g,
                                0.30f * b, 0.59f * b, 0.11f * b, 0f, 18f * b,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    }
                    Image(
                        bitmap = bitmap,
                        contentDescription = label,
                        modifier = Modifier.fillMaxSize(0.74f).clip(RoundedCornerShape(cornerRadius * 0.7f)),
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.colorMatrix(matrix)
                    )
                }
            }
        }

        coreIcon != null -> {
            // Built-in native iOS 27 artwork with Liquid Glass specular bezel
            Box(
                modifier = modifier
                    .size(size)
                    .shadow(8.dp, shape, ambientColor = Color(0x55000000), spotColor = Color(0x70000000))
                    .clip(shape)
                    .ios27GlassBezel(cornerRadius)
            ) {
                IOS27CoreIconArtwork(coreIcon = coreIcon, dark = isDarkGlass, size = size)
            }
        }

        else -> {
            // Standard or Dark Glass wrapped Android app icon with iOS 27 Liquid Glass bezel
            val darkFilter = if (isDarkGlass) {
                remember {
                    ColorFilter.colorMatrix(
                        ColorMatrix(
                            floatArrayOf(
                                0.82f, 0f, 0f, 0f, -18f,
                                0f, 0.82f, 0f, 0f, -18f,
                                0f, 0f, 0.86f, 0f, -14f,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
            } else null

            Box(
                modifier = modifier
                    .size(size)
                    .shadow(8.dp, shape, ambientColor = Color(0x55000000), spotColor = Color(0x70000000))
                    .clip(shape)
                    .background(if (isDarkGlass) Color(0xFF171921) else Color(0x18FFFFFF))
                    .ios27GlassBezel(cornerRadius)
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = label,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val s = if (hasCustomBitmap) 1f else 1.12f
                            scaleX = s
                            scaleY = s
                        },
                    contentScale = ContentScale.Crop,
                    colorFilter = darkFilter
                )
            }
        }
    }
}

/**
 * Adds the signature iOS 27 Liquid Glass icon specular sheen and diagonal rim catchlight.
 */
private fun Modifier.ios27GlassBezel(cornerRadius: Dp): Modifier = this.drawWithContent {
    drawContent()
    val rPx = cornerRadius.toPx()
    // Subtle overhead studio glass sheen
    drawRect(
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.20f),
            0.28f to Color.White.copy(alpha = 0.04f),
            0.78f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.14f)
        )
    )
    // Diagonal iOS 27 Liquid Glass specular border (top-left bright, bottom-right bounce)
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.62f),
            0.32f to Color.White.copy(alpha = 0.12f),
            0.68f to Color.White.copy(alpha = 0.06f),
            1f to Color.White.copy(alpha = 0.36f)
        ),
        cornerRadius = CornerRadius(rPx, rPx),
        style = Stroke(width = 1.dp.toPx())
    )
}

@Composable
private fun IOS27CoreIconArtwork(coreIcon: IOS27CoreIcon, dark: Boolean, size: Dp) {
    when (coreIcon) {
        IOS27CoreIcon.CLOCK -> IOS27LiveClockIcon(dark)
        IOS27CoreIcon.CALENDAR -> IOS27LiveCalendarIcon(dark, size)
        IOS27CoreIcon.PHONE -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (dark) Brush.linearGradient(listOf(Color(0xFF1B231E), Color(0xFF101512)))
                        else Brush.verticalGradient(listOf(Color(0xFF66EE78), Color(0xFF22C543)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Call,
                    contentDescription = "Phone",
                    tint = if (dark) Color(0xFF4CE368) else Color.White,
                    modifier = Modifier.fillMaxSize(0.56f)
                )
            }
        }
        IOS27CoreIcon.MESSAGES -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (dark) Brush.linearGradient(listOf(Color(0xFF1B231E), Color(0xFF101512)))
                        else Brush.verticalGradient(listOf(Color(0xFF68F07A), Color(0xFF20C241)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.ChatBubble,
                    contentDescription = "Messages",
                    tint = if (dark) Color(0xFF4CE368) else Color.White,
                    modifier = Modifier.fillMaxSize(0.56f)
                )
            }
        }
        IOS27CoreIcon.CAMERA -> IOS27CameraIcon(dark)
        IOS27CoreIcon.PHOTOS -> IOS27PhotosIcon(dark)
        IOS27CoreIcon.BROWSER -> IOS27SafariIcon(dark)
        IOS27CoreIcon.SETTINGS -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (dark) Brush.verticalGradient(listOf(Color(0xFF2A2D35), Color(0xFF181A20)))
                        else Brush.verticalGradient(listOf(Color(0xFFDCE0E8), Color(0xFF8E939E)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = if (dark) Color(0xFFB5BAC6) else Color(0xFF2E3138),
                    modifier = Modifier.fillMaxSize(0.66f)
                )
            }
        }
        IOS27CoreIcon.CALCULATOR -> IOS27CalculatorIcon()
        IOS27CoreIcon.WEATHER -> IOS27WeatherIcon(dark)
        IOS27CoreIcon.COMPASS -> IOS27CompassIcon()
        IOS27CoreIcon.NOTES -> IOS27NotesIcon(dark)
        IOS27CoreIcon.MUSIC -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (dark) Brush.verticalGradient(listOf(Color(0xFF26171B), Color(0xFF150E11)))
                        else Brush.verticalGradient(listOf(Color(0xFFFF6384), Color(0xFFFA233B)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.MusicNote,
                    contentDescription = "Music",
                    tint = if (dark) Color(0xFFFF4D6D) else Color.White,
                    modifier = Modifier.fillMaxSize(0.58f)
                )
            }
        }
    }
}

@Composable
private fun IOS27LiveClockIcon(dark: Boolean) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val hour = cal.get(Calendar.HOUR)
    val minute = cal.get(Calendar.MINUTE)
    val second = cal.get(Calendar.SECOND)

    Canvas(Modifier.fillMaxSize().background(if (dark) Color(0xFF14151A) else Color(0xFF18191E))) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.42f
        drawCircle(
            color = if (dark) Color(0xFF23252E) else Color.White,
            radius = radius,
            center = center
        )
        // 12 hour ticks
        val tickColor = if (dark) Color(0xFFE5E7EF) else Color(0xFF1C1C1E)
        for (i in 0 until 12) {
            val angleRad = (i * 30.0 - 90.0) * PI / 180.0
            val outer = Offset(
                center.x + (radius * 0.86f) * cos(angleRad).toFloat(),
                center.y + (radius * 0.86f) * sin(angleRad).toFloat()
            )
            val inner = Offset(
                center.x + (radius * if (i % 3 == 0) 0.68f else 0.76f) * cos(angleRad).toFloat(),
                center.y + (radius * if (i % 3 == 0) 0.68f else 0.76f) * sin(angleRad).toFloat()
            )
            drawLine(
                color = tickColor,
                start = inner,
                end = outer,
                strokeWidth = if (i % 3 == 0) size.minDimension * 0.032f else size.minDimension * 0.018f,
                cap = StrokeCap.Round
            )
        }
        // Hour hand
        val hourAngle = ((hour + minute / 60f) * 30f - 90f) * (PI / 180.0)
        drawLine(
            color = tickColor,
            start = center,
            end = Offset(
                center.x + radius * 0.50f * cos(hourAngle).toFloat(),
                center.y + radius * 0.50f * sin(hourAngle).toFloat()
            ),
            strokeWidth = size.minDimension * 0.048f,
            cap = StrokeCap.Round
        )
        // Minute hand
        val minAngle = ((minute + second / 60f) * 6f - 90f) * (PI / 180.0)
        drawLine(
            color = tickColor,
            start = center,
            end = Offset(
                center.x + radius * 0.72f * cos(minAngle).toFloat(),
                center.y + radius * 0.72f * sin(minAngle).toFloat()
            ),
            strokeWidth = size.minDimension * 0.034f,
            cap = StrokeCap.Round
        )
        // Second hand (iconic iOS orange)
        val secAngle = (second * 6f - 90f) * (PI / 180.0)
        drawLine(
            color = Color(0xFFFF9500),
            start = Offset(
                center.x - radius * 0.16f * cos(secAngle).toFloat(),
                center.y - radius * 0.16f * sin(secAngle).toFloat()
            ),
            end = Offset(
                center.x + radius * 0.78f * cos(secAngle).toFloat(),
                center.y + radius * 0.78f * sin(secAngle).toFloat()
            ),
            strokeWidth = size.minDimension * 0.016f,
            cap = StrokeCap.Round
        )
        drawCircle(Color(0xFFFF9500), radius = size.minDimension * 0.036f, center = center)
    }
}

@Composable
private fun IOS27LiveCalendarIcon(dark: Boolean, size: Dp) {
    val today = remember { Calendar.getInstance() }
    val weekday = remember {
        SimpleDateFormat("EEE", Locale.getDefault()).format(Date()).uppercase(Locale.getDefault())
    }
    val day = today.get(Calendar.DAY_OF_MONTH).toString()
    Column(
        Modifier
            .fillMaxSize()
            .background(if (dark) Color(0xFF1C1D24) else Color(0xFFFCFCFE))
            .padding(top = size * 0.12f, bottom = size * 0.08f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = weekday,
            color = Color(0xFFFF3B30),
            fontSize = (size.value * 0.17f).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            lineHeight = (size.value * 0.19f).sp
        )
        Text(
            text = day,
            color = if (dark) Color.White else Color(0xFF111216),
            fontSize = (size.value * 0.48f).sp,
            fontWeight = FontWeight.Light,
            lineHeight = (size.value * 0.50f).sp,
            letterSpacing = (-1).sp
        )
    }
}

@Composable
private fun IOS27CameraIcon(dark: Boolean) {
    Canvas(
        Modifier
            .fillMaxSize()
            .background(
                if (dark) Brush.verticalGradient(listOf(Color(0xFF282B33), Color(0xFF16181E)))
                else Brush.verticalGradient(listOf(Color(0xFFE6E9F0), Color(0xFFAEB4C0)))
            )
    ) {
        val w = size.width
        val h = size.height
        val bodyColor = if (dark) Color(0xFF3E424D) else Color(0xFF2A2C32)
        // Camera body
        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(w * 0.14f, h * 0.28f),
            size = Size(w * 0.72f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
        )
        // Top viewfinder hump
        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(w * 0.34f, h * 0.20f),
            size = Size(w * 0.32f, h * 0.14f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
        // Flash indicator dot
        drawCircle(Color(0xFFFFB800), radius = w * 0.036f, center = Offset(w * 0.74f, h * 0.38f))
        // Outer lens ring
        val lensCenter = Offset(w * 0.50f, h * 0.52f)
        drawCircle(Color(0xFF6A707E), radius = w * 0.18f, center = lensCenter)
        drawCircle(Color(0xFF11131A), radius = w * 0.145f, center = lensCenter)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF3B78D8), Color(0xFF0E1A30)),
                center = Offset(lensCenter.x - w * 0.03f, lensCenter.y - w * 0.03f),
                radius = w * 0.13f
            ),
            radius = w * 0.105f,
            center = lensCenter
        )
        drawCircle(Color.White.copy(alpha = 0.65f), radius = w * 0.03f, center = Offset(lensCenter.x - w * 0.045f, lensCenter.y - w * 0.045f))
    }
}

@Composable
private fun IOS27PhotosIcon(dark: Boolean) {
    val petalColors = listOf(
        Color(0xFFFF9F0A),
        Color(0xFFFFCC00),
        Color(0xFF34C759),
        Color(0xFF32ADE6),
        Color(0xFF007AFF),
        Color(0xFFAF52DE),
        Color(0xFFFF2D55),
        Color(0xFFFF3B30)
    )
    Canvas(Modifier.fillMaxSize().background(if (dark) Color(0xFF1C1E26) else Color.White)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val petalW = size.width * 0.19f
        val petalH = size.height * 0.32f
        petalColors.forEachIndexed { i, color ->
            rotate(degrees = i * 45f, pivot = center) {
                drawRoundRect(
                    color = color.copy(alpha = 0.82f),
                    topLeft = Offset(center.x - petalW / 2f, center.y - petalH - size.height * 0.03f),
                    size = Size(petalW, petalH),
                    cornerRadius = CornerRadius(petalW / 2f, petalW / 2f)
                )
            }
        }
    }
}

@Composable
private fun IOS27SafariIcon(dark: Boolean) {
    Canvas(Modifier.fillMaxSize().background(if (dark) Color(0xFF1A1D24) else Color.White)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.42f
        drawCircle(
            brush = Brush.verticalGradient(listOf(Color(0xFF34B5FF), Color(0xFF007AFF))),
            radius = radius,
            center = center
        )
        // Compass ticks
        for (i in 0 until 24) {
            val angle = i * 15.0 * PI / 180.0
            val innerR = if (i % 2 == 0) radius * 0.78f else radius * 0.86f
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(center.x + innerR * cos(angle).toFloat(), center.y + innerR * sin(angle).toFloat()),
                end = Offset(center.x + radius * 0.94f * cos(angle).toFloat(), center.y + radius * 0.94f * sin(angle).toFloat()),
                strokeWidth = size.minDimension * 0.015f,
                cap = StrokeCap.Round
            )
        }
        // Needle (45° NE red, SW white)
        rotate(45f, pivot = center) {
            val topTip = Path().apply {
                moveTo(center.x, center.y - radius * 0.74f)
                lineTo(center.x + radius * 0.15f, center.y)
                lineTo(center.x - radius * 0.15f, center.y)
                close()
            }
            val bottomTip = Path().apply {
                moveTo(center.x, center.y + radius * 0.74f)
                lineTo(center.x + radius * 0.15f, center.y)
                lineTo(center.x - radius * 0.15f, center.y)
                close()
            }
            drawPath(topTip, Color(0xFFFF3B30))
            drawPath(bottomTip, Color.White)
        }
    }
}

@Composable
private fun IOS27CalculatorIcon() {
    Canvas(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF353740), Color(0xFF191A1F))))
    ) {
        val w = size.width
        val h = size.height
        val r = w * 0.165f
        val centers = listOf(
            Offset(w * 0.31f, h * 0.31f) to Color(0xFF565963),
            Offset(w * 0.69f, h * 0.31f) to Color(0xFF565963),
            Offset(w * 0.31f, h * 0.69f) to Color(0xFF565963),
            Offset(w * 0.69f, h * 0.69f) to Color(0xFFFF9F0A)
        )
        centers.forEach { (c, bg) -> drawCircle(bg, radius = r, center = c) }
        val stroke = w * 0.042f
        val sym = r * 0.48f
        // +
        val p1 = centers[0].first
        drawLine(Color.White, Offset(p1.x - sym, p1.y), Offset(p1.x + sym, p1.y), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(p1.x, p1.y - sym), Offset(p1.x, p1.y + sym), stroke, StrokeCap.Round)
        // -
        val p2 = centers[1].first
        drawLine(Color.White, Offset(p2.x - sym, p2.y), Offset(p2.x + sym, p2.y), stroke, StrokeCap.Round)
        // x
        val p3 = centers[2].first
        val d = sym * 0.72f
        drawLine(Color.White, Offset(p3.x - d, p3.y - d), Offset(p3.x + d, p3.y + d), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(p3.x + d, p3.y - d), Offset(p3.x - d, p3.y + d), stroke, StrokeCap.Round)
        // =
        val p4 = centers[3].first
        drawLine(Color.White, Offset(p4.x - sym, p4.y - sym * 0.38f), Offset(p4.x + sym, p4.y - sym * 0.38f), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(p4.x - sym, p4.y + sym * 0.38f), Offset(p4.x + sym, p4.y + sym * 0.38f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun IOS27WeatherIcon(dark: Boolean) {
    Canvas(
        Modifier
            .fillMaxSize()
            .background(
                if (dark) Brush.verticalGradient(listOf(Color(0xFF1A2842), Color(0xFF101929)))
                else Brush.verticalGradient(listOf(Color(0xFF1D74F5), Color(0xFF66C6FF)))
            )
    ) {
        val w = size.width
        val h = size.height
        // Glowing sun
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFFFE55C), Color(0xFFFFB800)),
                center = Offset(w * 0.62f, h * 0.38f),
                radius = w * 0.22f
            ),
            radius = w * 0.19f,
            center = Offset(w * 0.62f, h * 0.38f)
        )
        // Frosted white cloud
        val cloudColor = Color.White.copy(alpha = 0.94f)
        drawCircle(cloudColor, radius = w * 0.17f, center = Offset(w * 0.37f, h * 0.57f))
        drawCircle(cloudColor, radius = w * 0.21f, center = Offset(w * 0.53f, h * 0.54f))
        drawCircle(cloudColor, radius = w * 0.15f, center = Offset(w * 0.69f, h * 0.60f))
        drawRoundRect(
            color = cloudColor,
            topLeft = Offset(w * 0.22f, h * 0.56f),
            size = Size(w * 0.58f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
        )
    }
}

@Composable
private fun IOS27CompassIcon() {
    Canvas(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF22242A), Color(0xFF0E0F12))))
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.39f
        drawCircle(Color.White.copy(alpha = 0.22f), radius = radius, center = center, style = Stroke(width = size.minDimension * 0.025f))
        rotate(35f, pivot = center) {
            val north = Path().apply {
                moveTo(center.x, center.y - radius * 0.72f)
                lineTo(center.x + radius * 0.14f, center.y)
                lineTo(center.x - radius * 0.14f, center.y)
                close()
            }
            val south = Path().apply {
                moveTo(center.x, center.y + radius * 0.72f)
                lineTo(center.x + radius * 0.14f, center.y)
                lineTo(center.x - radius * 0.14f, center.y)
                close()
            }
            drawPath(north, Color(0xFFFF3B30))
            drawPath(south, Color.White)
        }
        drawCircle(Color.White, radius = size.minDimension * 0.04f, center = center)
    }
}

@Composable
private fun IOS27NotesIcon(dark: Boolean) {
    Canvas(Modifier.fillMaxSize().background(if (dark) Color(0xFF1F2026) else Color(0xFFFCFCFE))) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFFD60A), Color(0xFFFFB800))),
            topLeft = Offset.Zero,
            size = Size(w, h * 0.28f)
        )
        val lineColor = if (dark) Color(0x33FFFFFF) else Color(0x26000000)
        for (i in 1..3) {
            val y = h * (0.34f + i * 0.16f)
            drawLine(lineColor, Offset(w * 0.14f, y), Offset(w * 0.86f, y), strokeWidth = h * 0.022f, cap = StrokeCap.Round)
        }
    }
}
