package com.wippix.launcher

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LauncherApp(val label: String, val packageName: String, val icon: android.graphics.drawable.Drawable)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        setContent {
            WippixHome(
                apps = remember { loadApps() },
                onLaunch = { packageName ->
                    packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
                }
            )
        }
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
private val GlassEdge = Color(0x55FFFFFF)

@Composable
private fun WippixHome(apps: List<LauncherApp>, onLaunch: (String) -> Unit) {
    var showAllApps by remember { mutableStateOf(false) }
    val time = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
    val date = remember { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()) }

    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFF17202B), Color(0xFF30394A), Color(0xFF111820)))
        )
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(time, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("●  ◉  ▰", color = Ink, fontSize = 13.sp)
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(date.replaceFirstChar { it.uppercase() }, color = Muted, fontSize = 13.sp)
                Text("Wippix", color = Ink, fontSize = 32.sp, fontWeight = FontWeight.Light)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InfoWidget(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Cloud,
                    title = "Weather",
                    main = "Your weather",
                    detail = "Add a weather provider"
                )
                InfoWidget(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Map,
                    title = "Maps",
                    main = "Explore",
                    detail = "Your places, at a glance"
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (showAllApps) "All apps" else "Applications", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Text(if (showAllApps) "Done" else "See all", color = Muted, fontSize = 13.sp,
                    modifier = Modifier.clickable { showAllApps = !showAllApps }.padding(6.dp))
            }

            val visibleApps = if (showAllApps) apps else apps.take(12)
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
                        modifier = Modifier.clickable { onLaunch(app.packageName) }.padding(vertical = 2.dp)
                    ) {
                        androidx.compose.foundation.Image(
                            painter = rememberDrawablePainter(app.icon),
                            contentDescription = app.label,
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(15.dp))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(app.label, color = Ink, fontSize = 10.sp, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                    .background(Glass)
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockButton(Icons.Default.Phone, "Phone") { launchByName(apps, "phone", onLaunch) }
                DockButton(Icons.Default.Message, "Messages") { launchByName(apps, "message", onLaunch) }
                DockButton(Icons.Default.Language, "Browser") { launchByName(apps, "browser", onLaunch) }
                DockButton(Icons.Default.CameraAlt, "Camera") { launchByName(apps, "camera", onLaunch) }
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
        modifier.clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0x35FFFFFF), Color(0x12FFFFFF))))
            .padding(15.dp)
            .heightIn(min = 116.dp),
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
            Modifier.size(46.dp).clip(RoundedCornerShape(15.dp))
                .background(Color(0x2EFFFFFF)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = label, tint = Ink, modifier = Modifier.size(24.dp)) }
    }
}
