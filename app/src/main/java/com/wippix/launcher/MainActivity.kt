package com.wippix.launcher

import android.app.WallpaperManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.graphics.drawable.Drawable
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LauncherApp(val label: String, val packageName: String, val icon: android.graphics.drawable.Drawable)

class MainActivity : ComponentActivity() {
    private var wallpaperImage by mutableStateOf<ImageBitmap?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestHighRefreshRate()
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        refreshWallpaper()

        setContent {
            var apps by remember { mutableStateOf(emptyList<LauncherApp>()) }
            LaunchedEffect(Unit) {
                apps = withContext(Dispatchers.IO) { loadApps() }
            }
            WippixHome(
                apps = apps,
                wallpaper = wallpaperImage,
                onLaunch = { packageName ->
                    packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        refreshWallpaper()
        requestHighRefreshRate()
    }

    private fun requestHighRefreshRate() {
        runCatching {
            @Suppress("DEPRECATION")
            val bestMode = windowManager.defaultDisplay.supportedModes.maxByOrNull { it.refreshRate }
            if (bestMode != null) {
                val params = window.attributes
                params.preferredDisplayModeId = bestMode.modeId
                params.preferredRefreshRate = bestMode.refreshRate
                window.attributes = params
            } else {
                val params = window.attributes
                params.preferredRefreshRate = 120f
                window.attributes = params
            }
        }
    }

    private fun refreshWallpaper() {
        lifecycleScope.launch {
            val image = withContext(Dispatchers.IO) { loadCurrentWallpaper() }
            wallpaperImage = image
        }
    }

    private fun loadCurrentWallpaper(): ImageBitmap? {
        return runCatching {
            val drawable: Drawable = WallpaperManager.getInstance(this).drawable ?: return null
            val metrics = resources.displayMetrics
            val sourceWidth = metrics.widthPixels.coerceAtLeast(1)
            val sourceHeight = metrics.heightPixels.coerceAtLeast(1)
            // Keep the system wallpaper, but avoid allocating an unnecessarily huge bitmap.
            val scale = minOf(1f, 2048f / maxOf(sourceWidth, sourceHeight).toFloat())
            val width = (sourceWidth * scale).toInt().coerceAtLeast(1)
            val height = (sourceHeight * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, width, height)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }

    private fun loadApps(): List<LauncherApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        return packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .mapNotNull { info ->
                val activityInfo = info.activityInfo ?: return@mapNotNull null
                LauncherApp(
                    label = info.loadLabel(packageManager).toString(),
                    packageName = activityInfo.packageName,
                    icon = info.loadIcon(packageManager)
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
    }
}

private val PrimaryText = Color(0xFFF8F8FC)
private val SecondaryText = Color(0xD8F1F2F8)
private val GlassFill = Brush.linearGradient(
    listOf(Color(0x66FFFFFF), Color(0x26FFFFFF), Color(0x3DFFFFFF))
)
private val GlassEdge = Brush.linearGradient(
    listOf(Color(0xCFFFFFFF), Color(0x38FFFFFF), Color(0x85FFFFFF))
)

@Composable
private fun WippixHome(
    apps: List<LauncherApp>,
    wallpaper: ImageBitmap?,
    onLaunch: (String) -> Unit
) {
    var showAllApps by remember { mutableStateOf(false) }
    var currentDate by remember { mutableStateOf(Date()) }

    LaunchedEffect(Unit) {
        while (true) {
            currentDate = Date()
            delay(1_000)
        }
    }

    val time = remember(currentDate) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(currentDate)
    }
    val date = remember(currentDate) {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(currentDate)
    }

    var dragTotal by remember { mutableStateOf(0f) }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF18202B)).pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (dragTotal < -72f) showAllApps = true
                    if (dragTotal > 72f) showAllApps = false
                    dragTotal = 0f
                },
                onHorizontalDrag = { change, amount ->
                    dragTotal += amount
                    change.consume()
                }
            )
        }
    ) {
        if (wallpaper != null) {
            Image(
                bitmap = wallpaper,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFF18202B), Color(0xFF354154), Color(0xFF111820)))
                )
            )
        }

        // A restrained scrim keeps labels readable without replacing the user's wallpaper.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x26000000),
                    0.42f to Color(0x08000000),
                    1f to Color(0x65000000)
                )
            )
        )

        Column(
            Modifier.fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (!showAllApps) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "WIPPIX",
                        color = SecondaryText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 3.2.sp
                    )
                    Box(
                        Modifier.clip(CircleShape)
                            .background(Color(0x26FFFFFF))
                            .border(1.dp, Color(0x55FFFFFF), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("HOME", color = SecondaryText, fontSize = 9.sp, letterSpacing = 1.5.sp)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(0.dp), modifier = Modifier.padding(top = 2.dp)) {
                    Text(time, color = PrimaryText, fontSize = 62.sp, lineHeight = 66.sp, fontWeight = FontWeight.Light, letterSpacing = (-2.5).sp)
                    Text(date.replaceFirstChar { it.uppercase() }, color = SecondaryText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoWidget(Modifier.weight(1f), Icons.Default.Cloud, "WEATHER", "Your weather", "Local conditions at a glance")
                    InfoWidget(Modifier.weight(1f), Icons.Default.Explore, "DISCOVER", "Explore", "A little space for your day")
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(top = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("WIPPIX", color = SecondaryText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.8.sp)
                        Text("App Library", color = PrimaryText, fontSize = 32.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.8).sp)
                    }
                    GlassIconButton(Icons.Default.Close, "Home") { showAllApps = false }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = if (showAllApps) 2.dp else 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (showAllApps) "ALL APPS" else "YOUR APPS",
                    color = PrimaryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp
                )
                Text(
                    if (showAllApps) "Home  ‹" else "Swipe to explore  ›",
                    color = SecondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.clip(CircleShape).clickable { showAllApps = !showAllApps }.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }

            val visibleApps = if (showAllApps) apps else apps.take(8)
            if (apps.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Loading your apps…", color = SecondaryText, fontSize = 13.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = 5.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    items(visibleApps, key = { it.packageName }) { app ->
                        AppIcon(app = app, onClick = { onLaunch(app.packageName) })
                    }
                }
            }

            if (!showAllApps) {
                Row(
                    Modifier.fillMaxWidth()
                        .shadow(18.dp, RoundedCornerShape(30.dp), clip = false)
                        .clip(RoundedCornerShape(30.dp))
                        .background(GlassFill)
                        .border(1.dp, GlassEdge, RoundedCornerShape(30.dp))
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockButton(Icons.Default.Phone, "Phone") { launchByName(apps, "phone", onLaunch) }
                    DockButton(Icons.Default.Message, "Messages") { launchByName(apps, "message", onLaunch) }
                    DockButton(Icons.Default.Language, "Browser") { launchByName(apps, "browser", onLaunch) }
                    DockButton(Icons.Default.CameraAlt, "Camera") { launchByName(apps, "camera", onLaunch) }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(2) { index ->
                    Box(
                        Modifier.padding(horizontal = 4.dp)
                            .size(if ((showAllApps && index == 1) || (!showAllApps && index == 0)) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if ((showAllApps && index == 1) || (!showAllApps && index == 0)) PrimaryText else Color(0x77FFFFFF))
                    )
                }
            }
        }
    }
}

@Composable
private fun AppIcon(app: LauncherApp, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 2.dp)
    ) {
        androidx.compose.foundation.Image(
            painter = rememberDrawablePainter(app.icon),
            contentDescription = app.label,
            modifier = Modifier.size(54.dp).clip(RoundedCornerShape(15.dp))
        )
        Spacer(Modifier.height(7.dp))
        Text(
            app.label,
            color = PrimaryText,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

private fun launchByName(apps: List<LauncherApp>, term: String, launch: (String) -> Unit) {
    apps.firstOrNull { it.label.contains(term, ignoreCase = true) }?.let { launch(it.packageName) }
}

@Composable
private fun InfoWidget(modifier: Modifier, icon: ImageVector, title: String, main: String, detail: String) {
    Column(
        modifier.shadow(12.dp, RoundedCornerShape(25.dp), clip = false)
            .clip(RoundedCornerShape(25.dp))
            .background(GlassFill)
            .border(1.dp, GlassEdge, RoundedCornerShape(25.dp))
            .padding(15.dp)
            .heightIn(min = 116.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(icon, null, tint = PrimaryText, modifier = Modifier.size(16.dp))
            Text(title, color = SecondaryText, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(main, color = PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = SecondaryText, fontSize = 10.sp, lineHeight = 13.sp)
        }
    }
}

@Composable
private fun DockButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 7.dp)) {
        Box(
            Modifier.size(47.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Color(0x62FFFFFF), Color(0x20FFFFFF))))
                .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = PrimaryText, modifier = Modifier.size(23.dp))
        }
    }
}

@Composable
private fun GlassIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape)
            .background(Color(0x35FFFFFF))
            .border(1.dp, Color(0x66FFFFFF), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = PrimaryText, modifier = Modifier.size(19.dp))
    }
}
