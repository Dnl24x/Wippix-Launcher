package com.wippix.launcher

import android.app.WallpaperManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.FileProvider
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LauncherApp(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap
)

data class UpdateUiState(
    val message: String = "Check GitHub for the latest Wippix version.",
    val isBusy: Boolean = false,
    val updateAvailable: Boolean = false,
    val apkUrl: String? = null,
    val downloadedFilePath: String? = null
)

private data class LatestRelease(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String
)

class MainActivity : ComponentActivity() {
    private var wallpaperImage by mutableStateOf<ImageBitmap?>(null)
    private var updateUi by mutableStateOf(UpdateUiState())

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
            WippixLauncher(
                apps = apps,
                wallpaper = wallpaperImage,
                updateState = updateUi,
                appVersion = getInstalledVersionLabel(),
                onCheckUpdates = ::checkForUpdates,
                onDownloadUpdate = ::downloadUpdate,
                onInstallUpdate = ::installUpdate,
                onLaunch = { packageName ->
                    packageManager.getLaunchIntentForPackage(packageName)?.let(::startActivity)
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        refreshWallpaper()
        requestHighRefreshRate()
    }

    @Suppress("DEPRECATION")
    private fun requestHighRefreshRate() {
        runCatching {
            val mode = windowManager.defaultDisplay.supportedModes.maxByOrNull { it.refreshRate }
            val params = window.attributes
            if (mode != null) {
                params.preferredDisplayModeId = mode.modeId
                params.preferredRefreshRate = mode.refreshRate
            } else {
                params.preferredRefreshRate = 120f
            }
            window.attributes = params
        }
    }

    private fun refreshWallpaper() {
        lifecycleScope.launch {
            val image = withContext(Dispatchers.IO) { loadCurrentWallpaper() }
            wallpaperImage = image
        }
    }

    private fun loadCurrentWallpaper(): ImageBitmap? = runCatching {
        val drawable = WallpaperManager.getInstance(this).drawable ?: return null
        val metrics = resources.displayMetrics
        val sourceWidth = metrics.widthPixels.coerceAtLeast(1)
        val sourceHeight = metrics.heightPixels.coerceAtLeast(1)
        val scale = minOf(1f, 2048f / maxOf(sourceWidth, sourceHeight).toFloat())
        val width = (sourceWidth * scale).toInt().coerceAtLeast(1)
        val height = (sourceHeight * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        bitmap.asImageBitmap()
    }.getOrNull()

    private fun loadApps(): List<LauncherApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        return packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .mapNotNull { info ->
                val activityInfo = info.activityInfo ?: return@mapNotNull null
                val drawable = info.loadIcon(packageManager)
                LauncherApp(
                    label = info.loadLabel(packageManager).toString(),
                    packageName = activityInfo.packageName,
                    icon = drawable.toLauncherBitmap()
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledVersionCode(): Long {
        val info = packageManager.getPackageInfo(packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    private fun getInstalledVersionLabel(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "0.1.0"
    }.getOrDefault("0.1.0")

    private fun checkForUpdates() {
        lifecycleScope.launch {
            updateUi = UpdateUiState(message = "Checking GitHub releases…", isBusy = true)
            try {
                val release = withContext(Dispatchers.IO) { fetchLatestRelease() }
                if (release.versionCode > getInstalledVersionCode()) {
                    updateUi = UpdateUiState(
                        message = "Wippix \${release.versionName} is available.",
                        updateAvailable = true,
                        apkUrl = release.apkUrl
                    )
                } else {
                    updateUi = UpdateUiState(message = "You're already on the latest version.")
                }
            } catch (error: Exception) {
                updateUi = UpdateUiState(
                    message = "Couldn't check for updates. Check your internet connection and try again."
                )
            }
        }
    }

    private fun fetchLatestRelease(): LatestRelease {
        val connection = (URL("https://api.github.com/repos/Dnl24x/Wippix-Launcher/releases/latest")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Wippix-Launcher-Android")
        }
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("GitHub returned HTTP \${connection.responseCode}")
            }
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val tag = json.getString("tag_name")
            val buildCode = Regex("-build-(\\d+)$").find(tag)?.groupValues?.get(1)?.toLongOrNull()
                ?: throw IllegalStateException("Release tag has no build number")
            val assets = json.getJSONArray("assets")
            var apkUrl: String? = null
            for (index in 0 until assets.length()) {
                val asset = assets.getJSONObject(index)
                if (asset.optString("name") == "Wippix-Launcher.apk") {
                    apkUrl = asset.getString("browser_download_url")
                    break
                }
            }
            return LatestRelease(
                versionCode = buildCode,
                versionName = tag.removePrefix("v"),
                apkUrl = apkUrl ?: throw IllegalStateException("Release APK is missing")
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadUpdate() {
        val url = updateUi.apkUrl ?: return
        lifecycleScope.launch {
            updateUi = updateUi.copy(message = "Downloading update…", isBusy = true, downloadedFilePath = null)
            try {
                val file = withContext(Dispatchers.IO) { downloadAndVerifyApk(url) }
                updateUi = updateUi.copy(
                    message = "Download complete. Tap Install update to continue.",
                    isBusy = false,
                    downloadedFilePath = file.absolutePath
                )
            } catch (error: Exception) {
                updateUi = updateUi.copy(
                    message = "The update couldn't be downloaded or verified. Please try again.",
                    isBusy = false,
                    downloadedFilePath = null
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun downloadAndVerifyApk(url: String): File {
        val directory = File(cacheDir, "updates").apply { mkdirs() }
        val temporary = File(directory, "Wippix-Launcher.apk.part")
        val target = File(directory, "Wippix-Launcher.apk")
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 30000
            setRequestProperty("User-Agent", "Wippix-Launcher-Android")
        }
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Download failed with HTTP \${connection.responseCode}")
            }
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output -> input.copyTo(output) }
            }
        } finally {
            connection.disconnect()
        }
        if (!temporary.renameTo(target)) {
            temporary.copyTo(target, overwrite = true)
            temporary.delete()
        }

        val archiveInfo = packageManager.getPackageArchiveInfo(target.absolutePath, 0)
            ?: throw IllegalStateException("Downloaded file is not a valid APK")
        if (archiveInfo.packageName != packageName) {
            target.delete()
            throw IllegalStateException("Downloaded APK belongs to a different app")
        }
        val archiveVersion = if (Build.VERSION.SDK_INT >= 28) {
            archiveInfo.longVersionCode
        } else {
            archiveInfo.versionCode.toLong()
        }
        if (archiveVersion <= getInstalledVersionCode()) {
            target.delete()
            throw IllegalStateException("Downloaded APK is not newer than the installed app")
        }
        return target
    }

    private fun installUpdate() {
        val path = updateUi.downloadedFilePath ?: return
        val apk = File(path)
        if (!apk.exists()) {
            updateUi = updateUi.copy(
                message = "The downloaded update is no longer available. Download it again.",
                downloadedFilePath = null
            )
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            updateUi = updateUi.copy(message = "Allow Wippix to install this update, then return here and tap Install update.")
            startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            )
            return
        }

        val apkUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apk)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(installIntent)
    }
}

/*
 * Convert each package icon once while the app list is loaded on Dispatchers.IO.
 * The old painter allocated and recycled a bitmap from onDraw(), causing
 * repeated allocations whenever the grid was redrawn or scrolled.
 */
private fun Drawable.toLauncherBitmap(): ImageBitmap {
    val size = 128
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val previousBounds = android.graphics.Rect(bounds)
    setBounds(0, 0, size, size)
    draw(canvas)
    setBounds(previousBounds)
    return bitmap.asImageBitmap()
}

private val MainText = Color(0xFFF8F8FC)
private val MutedText = Color(0xD8F1F2F8)
private val GlassShape = RoundedCornerShape(26.dp)
private val GlassFill = Brush.linearGradient(
    listOf(Color(0x48FFFFFF), Color(0x1CFFFFFF), Color(0x36FFFFFF))
)
private val GlassStroke = Brush.linearGradient(
    listOf(Color(0xD8FFFFFF), Color(0x42FFFFFF), Color(0xA6FFFFFF))
)

@Composable
private fun WippixLauncher(
    apps: List<LauncherApp>,
    wallpaper: ImageBitmap?,
    updateState: UpdateUiState,
    appVersion: String,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onLaunch: (String) -> Unit
) {
    var showLibrary by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Color(0xFF18202B))) {
        if (wallpaper != null) {
            Image(
                bitmap = wallpaper,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFF17212D), Color(0xFF344457), Color(0xFF111820)))
                )
            )
        }

        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x18000000),
                    0.48f to Color(0x10000000),
                    1f to Color(0x58000000)
                )
            )
        )

        when {
            showSettings -> SettingsScreen(
                appVersion = appVersion,
                updateState = updateState,
                onBack = { showSettings = false },
                onCheckUpdates = onCheckUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onInstallUpdate = onInstallUpdate
            )
            showLibrary -> AppLibrary(apps, onLaunch, onClose = { showLibrary = false })
            else -> HomeScreen(
                apps = apps,
                onLaunch = onLaunch,
                onOpenLibrary = { showLibrary = true },
                onOpenSettings = { showSettings = true }
            )
        }
    }
}

@Composable
private fun HomeScreen(
    apps: List<LauncherApp>,
    onLaunch: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(Color(0xAFFFFFFF), Color(0x35FFFFFF))))
                        .border(1.dp, Color(0x9AFFFFFF), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("W", color = MainText, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("WIPPIX", color = MainText, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.4.sp)
                    Text("YOUR SPACE", color = MutedText, fontSize = 8.sp, letterSpacing = 2.sp)
                }
            }
            GlassIconButton(Icons.Default.Settings, "Open Settings", onOpenSettings)
        }

        ClockBlock()

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HomeActionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Apps,
                title = "APP LIBRARY",
                subtitle = "Everything in one place",
                onClick = onOpenLibrary
            )
            HomeActionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Search,
                title = "FIND AN APP",
                subtitle = "Search your apps",
                onClick = onOpenLibrary
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("YOUR APPS", color = MainText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
            Text(
                "SEE ALL  ›",
                color = MutedText,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onOpenLibrary).padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }

        if (apps.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Loading your apps…", color = MutedText, fontSize = 13.sp)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 3.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(17.dp)
            ) {
                items(apps.take(8), key = { it.packageName }, contentType = { "app" }) { app ->
                    AppGridItem(app = app, onClick = { onLaunch(app.packageName) })
                }
            }
        }

        Dock(apps, onLaunch, onOpenLibrary)
        SwipeHandle(onSwipeUp = onOpenLibrary)
    }
}

@Composable
private fun SettingsScreen(
    appVersion: String,
    updateState: UpdateUiState,
    onBack: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit
) {
    val iosBlue = Color(0xFF0A84FF)
    val iosGreen = Color(0xFF30D158)
    val actionLabel = when {
        updateState.isBusy -> "Checking…"
        updateState.downloadedFilePath != null -> "Install Update"
        updateState.updateAvailable -> "Download Update"
        else -> "Check for Updates"
    }
    val action = when {
        updateState.downloadedFilePath != null -> onInstallUpdate
        updateState.updateAvailable -> onDownloadUpdate
        else -> onCheckUpdates
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(38.dp).clip(CircleShape)
                    .background(Color(0x35FFFFFF))
                    .border(1.dp, Color(0x55FFFFFF), CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Back", tint = MainText, modifier = Modifier.size(25.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text("Settings", color = MainText, fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.1).sp)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("GENERAL", color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.1.sp)
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 13.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsIcon(Icons.Default.SystemUpdate, Color(0xFF3478F6))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Software Update", color = MainText, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("Installed version  $appVersion", color = MutedText, fontSize = 11.sp)
                    }
                    if (!updateState.updateAvailable && updateState.downloadedFilePath == null && !updateState.isBusy) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(iosGreen))
                    }
                }
                Spacer(Modifier.height(13.dp))
                Box(
                    Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (updateState.isBusy) Color(0x445B6470) else iosBlue)
                        .clickable(enabled = !updateState.isBusy, onClick = action),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        actionLabel,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (updateState.message != "Check GitHub for the latest Wippix version.") {
                    Text(
                        updateState.message,
                        Modifier.fillMaxWidth().padding(top = 10.dp),
                        color = if (updateState.message.startsWith("Couldn't")) Color(0xFFFFB4AB) else MutedText,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
                if (updateState.updateAvailable || updateState.downloadedFilePath != null) {
                    Text(
                        "Updates are delivered securely from Wippix on GitHub. Android will ask you to confirm before installing.",
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        color = MutedText,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ABOUT", color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.1.sp)
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsIcon(Icons.Default.Apps, Color(0xFF8E8E93))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Wippix Launcher", color = MainText, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("Made by Dnl24x", color = MutedText, fontSize = 11.sp)
                    }
                    Text(appVersion, color = MutedText, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun SettingsIcon(icon: ImageVector, tint: Color) {
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(tint),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun ClockBlock() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }
    val current = remember(now) { Date(now) }
    val time = remember(now) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(current) }
    val date = remember(now) {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault())
            .format(current)
            .replaceFirstChar { it.uppercase(Locale.getDefault()) }
    }
    val greeting = remember(now) {
        when (current.hours) {
            in 0..11 -> "GOOD MORNING"
            in 12..17 -> "GOOD AFTERNOON"
            else -> "GOOD EVENING"
        }
    }

    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(greeting, color = MutedText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.4.sp)
        Text(time, color = MainText, fontSize = 76.sp, lineHeight = 82.sp, fontWeight = FontWeight.Light, letterSpacing = (-4).sp)
        Text(date, color = MutedText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun HomeActionCard(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    GlassPanel(
        modifier = modifier.height(91.dp).clickable(onClick = onClick),
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 12.dp)
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(icon, contentDescription = null, tint = MainText, modifier = Modifier.size(19.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = MainText, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                Text(subtitle, color = MutedText, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun AppLibrary(
    apps: List<LauncherApp>,
    onLaunch: (String) -> Unit,
    onClose: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filteredApps = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("WIPPIX", color = MutedText, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.5.sp)
                Text("App Library", color = MainText, fontSize = 31.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp)
            }
            GlassIconButton(Icons.Default.Close, "Close App Library", onClose)
        }

        GlassPanel(modifier = Modifier.fillMaxWidth().height(52.dp), contentPadding = PaddingValues(horizontal = 15.dp)) {
            Row(
                Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = MutedText, modifier = Modifier.size(19.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = TextStyle(color = MainText, fontSize = 14.sp),
                    cursorBrush = SolidColor(MainText),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("Search apps", color = MutedText, fontSize = 14.sp)
                        inner()
                    }
                )
                if (query.isNotEmpty()) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search", tint = MutedText, modifier = Modifier.size(18.dp).clickable { query = "" })
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("ALL APPLICATIONS", color = MainText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.8.sp)
            Text("\${filteredApps.size}", color = MutedText, fontSize = 11.sp)
        }

        if (filteredApps.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(if (apps.isEmpty()) "Loading apps…" else "No apps found", color = MutedText, fontSize = 14.sp)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 8.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                items(filteredApps, key = { it.packageName }, contentType = { "app" }) { app ->
                    AppGridItem(app = app, onClick = { onLaunch(app.packageName) })
                }
            }
        }
        SwipeHandle(onSwipeUp = {}, onSwipeDown = onClose)
    }
}

@Composable
private fun AppGridItem(app: LauncherApp, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp)
    ) {
        Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.size(53.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        Spacer(Modifier.height(7.dp))
        Text(app.label, color = MainText, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Dock(apps: List<LauncherApp>, onLaunch: (String) -> Unit, onOpenLibrary: () -> Unit) {
    val phone = apps.firstOrNull { it.label.contains("phone", true) || it.label.contains("dialer", true) }
    val messages = apps.firstOrNull { it.label.contains("message", true) || it.label.contains("sms", true) }
    val browser = apps.firstOrNull { it.label.contains("chrome", true) || it.label.contains("browser", true) || it.label.contains("internet", true) }
    val camera = apps.firstOrNull { it.label.contains("camera", true) }

    GlassPanel(modifier = Modifier.fillMaxWidth().height(76.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp)) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            DockApp(phone, Icons.Default.Call, "Phone", onLaunch)
            DockApp(messages, Icons.Default.Sms, "Messages", onLaunch)
            DockApp(browser, Icons.Default.Language, "Browser", onLaunch)
            DockApp(camera, Icons.Default.PhotoCamera, "Camera", onLaunch)
            Box(
                Modifier.size(49.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x25FFFFFF)).clickable(onClick = onOpenLibrary),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Apps, contentDescription = "App Library", tint = MainText, modifier = Modifier.size(23.dp))
            }
        }
    }
}

@Composable
private fun DockApp(app: LauncherApp?, fallback: ImageVector, label: String, onLaunch: (String) -> Unit) {
    Box(
        Modifier.size(49.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x25FFFFFF))
            .clickable(enabled = app != null) { app?.let { onLaunch(it.packageName) } },
        contentAlignment = Alignment.Center
    ) {
        if (app != null) Image(bitmap = app.icon, contentDescription = label, modifier = Modifier.size(34.dp))
        else Icon(fallback, contentDescription = label, tint = MainText, modifier = Modifier.size(23.dp))
    }
}

@Composable
private fun GlassPanel(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier.clip(GlassShape).background(GlassFill).border(1.dp, GlassStroke, GlassShape).padding(contentPadding),
        content = content
    )
}

@Composable
private fun GlassIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0x55FFFFFF), Color(0x20FFFFFF))))
            .border(1.dp, Color(0x8AFFFFFF), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = MainText, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun SwipeHandle(onSwipeUp: () -> Unit, onSwipeDown: () -> Unit = {}) {
    var dragDistance = 0f
    Box(
        Modifier.fillMaxWidth().height(22.dp).pointerInput(onSwipeUp, onSwipeDown) {
            detectVerticalDragGestures(
                onVerticalDrag = { change, amount ->
                    dragDistance += amount
                    change.consume()
                },
                onDragEnd = {
                    if (dragDistance < -28f) onSwipeUp()
                    if (dragDistance > 28f) onSwipeDown()
                    dragDistance = 0f
                }
            )
        },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(Color(0xBFFFFFFF)))
    }
}
