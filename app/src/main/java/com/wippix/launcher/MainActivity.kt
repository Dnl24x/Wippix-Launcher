package com.wippix.launcher

import android.app.WallpaperManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.graphics.drawable.Drawable
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LauncherApp(val label: String, val packageName: String, val icon: android.graphics.drawable.Drawable)

class MainActivity : ComponentActivity() {
    private var wallpaperImage by mutableStateOf<ImageBitmap?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        wallpaperImage = loadCurrentWallpaper()

        setContent {
            WippixHome(
                apps = remember { loadApps() },
                wallpaper = wallpaperImage,
                onLaunch = { packageName ->
                    packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        wallpaperImage = loadCurrentWallpaper()
    }

    private fun loadCurrentWallpaper(): ImageBitmap? {
        return runCatching {
            val drawable: Drawable = WallpaperManager.getInstance(this).drawable ?: return null
            val metrics = resources.displayMetrics
            val width = metrics.widthPixels.coerceAtLeast(1)
            val height = metrics.heightPixels.coerceAtLeast(1)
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

private val Ink = Color(0xFFF5F5F7)
private val Muted = Color(0xFFB8BAC4)
private val Glass = Color(0x26FFFFFF)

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
            delay(60_000)
        }
    }

    val date = remember(currentDate) {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(currentDate)
    }

    var dragTotal by remember { mutableStateOf(0f) }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF17202B)).pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (dragTotal < -80f) showAllApps = true
                    if (dragTotal > 80f) showAllApps = false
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
                    Brush.linearGradient(listOf(Color(0xFF17202B), Color(0xFF30394A), Color(0xFF111820)))
                )
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color(0x44000000), Color(0x18000000), Color(0x66000000))
                )
            )
        )

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (!showAllApps) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 20.dp)) {
                    Text(date.replaceFirstChar { it.uppercase() }, color = Color(0xDDECEEF5), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("Wippix", color = Ink, fontSize = 38.sp, fontWeight = FontWeight.Light, letterSpacing = (-1.2).sp)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoWidget(Modifier.weight(1f), Icons.Default.Cloud, "Weather", "Your weather", "Add a weather provider")
                    InfoWidget(Modifier.weight(1f), Icons.Default.Map, "Maps", "Explore", "Your places, at a glance")
                }
            } else {
                Text("App Library", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Light,
                    modifier = Modifier.padding(top = 14.dp))
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (showAllApps) "All applications" else "Favourites", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Text(if (showAllApps) "Home  ›" else "Swipe for apps  ›", color = Muted, fontSize = 13.sp,
                    modifier = Modifier.clickable { showAllApps = !showAllApps }.padding(6.dp))
            }

            val visibleApps = if (showAllApps) apps else apps.take(8)
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(visibleApps, key = { it.packageName }) { app ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onLaunch(app.packageName) }.padding(vertical = 3.dp)
                    ) {
                        val iconShape = RoundedCornerShape(17.dp)
                        Box(
                            Modifier.size(58.dp)
                                .shadow(12.dp, iconShape, clip = false)
                                .clip(iconShape)
                                .background(Brush.linearGradient(listOf(Color(0x42FFFFFF), Color(0x16FFFFFF))))
                                .border(1.dp, Brush.linearGradient(listOf(Color(0x88FFFFFF), Color(0x22FFFFFF))), iconShape)
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.foundation.Image(
                                painter = rememberDrawablePainter(app.icon),
                                contentDescription = app.label,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(13.dp))
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(app.label, color = Ink, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth()
                    .shadow(22.dp, RoundedCornerShape(30.dp), clip = false)
                    .clip(RoundedCornerShape(30.dp))
                    .background(Brush.linearGradient(listOf(Color(0x48FFFFFF), Color(0x1EFFFFFF), Color(0x30FFFFFF))))
                    .border(1.dp, Brush.linearGradient(listOf(Color(0xA6FFFFFF), Color(0x32FFFFFF), Color(0x66FFFFFF))), RoundedCornerShape(30.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockButton(Icons.Default.Phone, "Phone") { launchByName(apps, "phone", onLaunch) }
                DockButton(Icons.Default.Message, "Messages") { launchByName(apps, "message", onLaunch) }
                DockButton(Icons.Default.Language, "Browser") { launchByName(apps, "browser", onLaunch) }
                DockButton(Icons.Default.CameraAlt, "Camera") { launchByName(apps, "camera", onLaunch) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                repeat(2) { index ->
                    Box(
                        Modifier.padding(horizontal = 4.dp).size(if ((showAllApps && index == 1) || (!showAllApps && index == 0)) 7.dp else 6.dp)
                            .clip(RoundedCornerShape(50)).background(if ((showAllApps && index == 1) || (!showAllApps && index == 0)) Ink else Color(0x77FFFFFF))
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
        }
    }
}

private fun launchByName(apps: List<LauncherApp>, term: String, launch: (String) -> Unit) {
    apps.firstOrNull { it.label.contains(term, ignoreCase = true) }?.let { launch(it.packageName) }
}

@Composable
private fun InfoWidget(modifier: Modifier, icon: ImageVector, title: String, main: String, detail: String) {
    Column(
        modifier.shadow(18.dp, RoundedCornerShape(26.dp), clip = false)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0x4AFFFFFF), Color(0x18FFFFFF), Color(0x2AFFFFFF))))
            .border(1.dp, Brush.linearGradient(listOf(Color(0x88FFFFFF), Color(0x20FFFFFF), Color(0x55FFFFFF))), RoundedCornerShape(26.dp))
            .padding(16.dp)
            .heightIn(min = 124.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = Ink, modifier = Modifier.size(17.dp))
            Text(title, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(main, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Muted, fontSize = 10.sp, lineHeight = 13.sp)
        }
    }
}

@Composable
private fun DockButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.size(48.dp).shadow(10.dp, RoundedCornerShape(16.dp), clip = false)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Color(0x55FFFFFF), Color(0x20FFFFFF))))
                .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = label, tint = Ink, modifier = Modifier.size(24.dp)) }
    }
}
