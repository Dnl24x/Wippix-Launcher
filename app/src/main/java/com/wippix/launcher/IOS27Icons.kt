package com.wippix.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Videocam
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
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
    MUSIC,
    MAIL,
    MAPS,
    APP_STORE,
    WALLET,
    HEALTH,
    GAMES,
    FACETIME,
    PODCASTS,
    TV,
    NEWS,
    REMINDERS,
    STOCKS,
    FIND_MY,
    HOME,
    BOOKS,
    FITNESS,
    WATCH,
    FILES,
    PREVIEW,
    CONTACTS,
    ITUNES_STORE,
    TRANSLATE,
    FREEFORM,
    JOURNAL,
    TIPS,
    VISION,
    VOICE_MEMOS,
    MEASURE,
    MAGNIFIER,
    SHORTCUTS,
    PASSWORDS
}

internal val LocalWippixCoreIconAssignments = androidx.compose.runtime.compositionLocalOf<Map<String, IOS27CoreIcon>> { emptyMap() }

/**
 * Third-party social/video/media apps that must NEVER be overridden with a generic iOS core icon
 * (for example, TikTok's package name `com.zhiliaoapp.musically` contains "music"!).
 */
private val EXCLUDED_THIRD_PARTY_PREFIXES = listOf(
    "com.zhiliaoapp.musically", // TikTok
    "com.ss.android.ugc.",      // TikTok / CapCut / ByteDance
    "com.instagram.",
    "com.facebook.",
    "com.whatsapp",
    "org.telegram.",
    "com.discord",
    "com.snapchat.",
    "com.netflix.",
    "tv.twitch.",
    "com.reddit.",
    "com.twitter.",
    "com.x.",
    "com.spotify.",
    "com.soundcloud.",
    "com.google.android.youtube", // Keep YouTube's own icon (except YouTube Music handled explicitly below)
    "com.vanced.",
    "app.revanced.",
    "com.pinterest",
    "com.linkedin.",
    "com.amazon.",
    "com.disney.",
    "com.hulu.",
    "com.roblox.",
    "com.mojang.",
    "com.supercell.",
    "com.epicgames.",
    "com.activision.",
    "com.tencent.",
    "com.ea.",
    "com.ubisoft.",
    "com.valve.",
    "com.openai.",
    "com.anthropic.",
    "com.notion.",
    "com.evernote",
    "com.microsoft.office",
    "com.microsoft.teams",
    "com.Slack",
    "us.zoom.",
    "com.canva.",
    "com.adobe."
)

private val SYSTEM_VENDOR_PREFIXES = listOf(
    "com.google.android.",
    "com.android.",
    "com.samsung.android.",
    "com.sec.android.",
    "com.oneplus.",
    "com.oplus.",
    "com.coloros.",
    "com.oppo.",
    "com.heytap.",
    "com.miui.",
    "com.xiaomi.",
    "com.huawei.",
    "com.honor.",
    "com.motorola.",
    "com.sonyericsson.",
    "com.asus.",
    "com.nothing."
)

private fun isSystemOrOemPackage(pkg: String): Boolean =
    SYSTEM_VENDOR_PREFIXES.any { pkg.startsWith(it) }

internal fun matchIOS27CoreIcon(packageName: String, label: String): IOS27CoreIcon? {
    val pkg = packageName.lowercase(Locale.ROOT)
    val lbl = label.lowercase(Locale.ROOT).trim()

    // Explicit allowlist for YouTube Music before general third-party exclusions
    if (pkg == "com.google.android.apps.youtube.music" || lbl == "yt music" || lbl == "youtube music") {
        return IOS27CoreIcon.MUSIC
    }
    // Never hijack recognizable third-party apps (TikTok, Instagram, YouTube, Spotify, etc.)
    if (EXCLUDED_THIRD_PARTY_PREFIXES.any { pkg.startsWith(it) } ||
        lbl == "tiktok" || lbl == "youtube" || lbl == "instagram" || lbl == "snapchat" ||
        lbl == "whatsapp" || lbl == "discord" || lbl == "spotify" || lbl == "netflix" ||
        lbl == "twitch" || lbl == "reddit" || lbl == "telegram" || lbl == "facebook"
    ) {
        return null
    }

    val isSystem = isSystemOrOemPackage(pkg)
    return when {
        pkg.contains("deskclock") || pkg.contains("alarmclock") || (isSystem && pkg.contains("clock")) || lbl == "clock" -> IOS27CoreIcon.CLOCK
        pkg == "com.google.android.calendar" || (isSystem && pkg.contains("calendar")) || lbl == "calendar" -> IOS27CoreIcon.CALENDAR
        pkg == "com.google.android.dialer" || pkg.contains(".dialer") || pkg.contains("telecom") || pkg.contains("incallui") || lbl == "phone" -> IOS27CoreIcon.PHONE
        pkg == "com.google.android.apps.messaging" || (isSystem && (pkg.contains("messaging") || pkg.contains(".mms"))) || lbl == "messages" -> IOS27CoreIcon.MESSAGES
        (isSystem && pkg.contains("camera")) || lbl == "camera" -> IOS27CoreIcon.CAMERA
        pkg == "com.google.android.apps.photos" || (isSystem && (pkg.contains("gallery") || pkg.contains("photos"))) || lbl == "photos" || lbl == "gallery" -> IOS27CoreIcon.PHOTOS
        pkg == "com.android.chrome" || pkg == "com.sec.android.app.sbrowser" || pkg.contains("heytap.browser") ||
            (isSystem && pkg.contains("browser")) || lbl == "safari" || lbl == "chrome" || lbl == "internet" -> IOS27CoreIcon.BROWSER
        pkg == "com.android.settings" || lbl == "settings" -> IOS27CoreIcon.SETTINGS
        pkg == "com.google.android.calculator" || (isSystem && pkg.contains("calculator")) || lbl == "calculator" -> IOS27CoreIcon.CALCULATOR
        (isSystem && pkg.contains("weather")) || lbl == "weather" -> IOS27CoreIcon.WEATHER
        (isSystem && pkg.contains("compass")) || lbl == "compass" -> IOS27CoreIcon.COMPASS
        pkg == "com.google.android.keep" || (isSystem && (pkg.contains("notes") || pkg.contains("notepaper"))) || lbl == "notes" || lbl == "keep notes" -> IOS27CoreIcon.NOTES
        pkg == "com.apple.android.music" || (isSystem && pkg.contains("music")) || lbl == "music" || lbl == "apple music" -> IOS27CoreIcon.MUSIC
        pkg == "com.google.android.gm" || (isSystem && pkg.contains("email")) || lbl == "mail" || lbl == "gmail" -> IOS27CoreIcon.MAIL
        pkg == "com.google.android.apps.maps" || lbl == "maps" -> IOS27CoreIcon.MAPS
        pkg == "com.android.vending" || pkg.contains("heytap.market") || pkg.contains("oppo.market") ||
            pkg.contains("appmarket") || pkg.contains("samsungapps") ||
            lbl == "app store" || lbl == "play store" || lbl == "app market" -> IOS27CoreIcon.APP_STORE
        pkg == "com.google.android.apps.walletnfcrel" || pkg.contains("tapandpay") || (isSystem && pkg.contains("wallet")) || lbl == "wallet" || lbl == "google wallet" -> IOS27CoreIcon.WALLET
        pkg.contains("wellbeing") || pkg.contains("shealth") || (isSystem && pkg.contains("health")) || lbl == "health" || lbl == "samsung health" -> IOS27CoreIcon.HEALTH
        pkg == "com.google.android.play.games" || pkg.contains("gamespace") || pkg.contains("gamecenter") || lbl == "play games" || lbl == "games" -> IOS27CoreIcon.GAMES
        pkg == "com.google.android.apps.tachyon" || pkg == "com.google.android.apps.meetings" || lbl == "facetime" || lbl == "meet" -> IOS27CoreIcon.FACETIME
        pkg == "com.google.android.apps.podcasts" || lbl == "podcasts" -> IOS27CoreIcon.PODCASTS
        pkg == "com.google.android.videos" || pkg == "com.apple.atve.androidtv.appletv" || lbl == "google tv" || lbl == "apple tv" -> IOS27CoreIcon.TV
        pkg == "com.google.android.apps.magazines" || lbl == "google news" || lbl == "news" -> IOS27CoreIcon.NEWS
        pkg == "com.google.android.apps.tasks" || (isSystem && pkg.contains("reminder")) || lbl == "reminders" || lbl == "tasks" -> IOS27CoreIcon.REMINDERS
        lbl == "stocks" -> IOS27CoreIcon.STOCKS
        pkg == "com.google.android.apps.adm" || pkg.contains("findmy") || pkg.contains("finddevice") || lbl == "find my" || lbl == "find hub" -> IOS27CoreIcon.FIND_MY
        pkg == "com.google.android.apps.chromecast.app" || pkg.contains("oneconnect") || lbl == "home" || lbl == "google home" -> IOS27CoreIcon.HOME
        pkg == "com.google.android.apps.books" || lbl == "books" || lbl == "play books" -> IOS27CoreIcon.BOOKS
        pkg == "com.google.android.apps.fitness" || lbl == "fitness" || lbl == "google fit" -> IOS27CoreIcon.FITNESS
        pkg.contains("samsung.android.app.watchmanager") || pkg.contains("wearable") || lbl == "watch" || lbl == "galaxy wearable" -> IOS27CoreIcon.WATCH
        pkg == "com.google.android.apps.nbu.files" || pkg == "com.android.documentsui" ||
            (isSystem && (pkg.contains("filemanager") || pkg.contains("myfiles"))) ||
            lbl == "files" || lbl == "my files" || lbl == "file manager" -> IOS27CoreIcon.FILES
        pkg == "com.google.ar.lens" || lbl == "preview" -> IOS27CoreIcon.PREVIEW
        pkg == "com.google.android.contacts" || (isSystem && pkg.contains("contacts")) || lbl == "contacts" -> IOS27CoreIcon.CONTACTS
        pkg.contains("themestore") || lbl == "itunes store" -> IOS27CoreIcon.ITUNES_STORE
        pkg == "com.google.android.apps.translate" || lbl == "translate" -> IOS27CoreIcon.TRANSLATE
        lbl == "freeform" -> IOS27CoreIcon.FREEFORM
        lbl == "journal" -> IOS27CoreIcon.JOURNAL
        (isSystem && pkg.contains("tips")) || lbl == "tips" -> IOS27CoreIcon.TIPS
        (isSystem && (pkg.contains("soundrecorder") || pkg.contains("recorder"))) || lbl == "voice memos" || lbl == "recorder" -> IOS27CoreIcon.VOICE_MEMOS
        (isSystem && pkg.contains("measure")) || lbl == "measure" -> IOS27CoreIcon.MEASURE
        (isSystem && pkg.contains("magnifier")) || lbl == "magnifier" -> IOS27CoreIcon.MAGNIFIER
        (isSystem && (pkg.contains("clonephone") || pkg.contains("backuprestore"))) || lbl == "shortcuts" -> IOS27CoreIcon.SHORTCUTS
        pkg == "com.google.android.apps.authenticator2" || lbl == "passwords" -> IOS27CoreIcon.PASSWORDS
        else -> null
    }
}

/**
 * Assigns each IOS27CoreIcon to AT MOST ONE installed app so users never see duplicate
 * Safari/Photos/Music/Clock icons when they have multiple browsers, galleries, or players installed.
 */
internal fun assignUniqueIOS27CoreIcons(apps: List<LauncherApp>): Map<String, IOS27CoreIcon> {
    val bestByIcon = HashMap<IOS27CoreIcon, Pair<LauncherApp, Int>>()
    for (app in apps) {
        val core = matchIOS27CoreIcon(app.packageName, app.label) ?: continue
        val pkg = app.packageName.lowercase(Locale.ROOT)
        val lbl = app.label.lowercase(Locale.ROOT).trim()
        // Higher score wins the single slot for this core icon
        var score = 0
        if (pkg.startsWith("com.google.android.") || pkg == "com.android.chrome" || pkg == "com.android.settings" || pkg == "com.android.vending") score += 40
        else if (isSystemOrOemPackage(pkg)) score += 30
        if (lbl == core.name.lowercase(Locale.ROOT).replace('_', ' ')) score += 20
        if (pkg == "com.android.chrome" || pkg == "com.google.android.apps.photos" ||
            pkg == "com.google.android.gm" || pkg == "com.google.android.apps.maps" ||
            pkg == "com.google.android.dialer" || pkg == "com.google.android.apps.messaging" ||
            pkg == "com.android.vending" || pkg == "com.android.settings"
        ) score += 25
        val existing = bestByIcon[core]
        if (existing == null || score > existing.second) {
            bestByIcon[core] = app to score
        }
    }
    return bestByIcon.entries.associate { (icon, pair) -> pair.first.packageName to icon }
}

/**
 * Exact iOS 27 Home Screen Page 1 & Page 2 ordering matching the user's reference screenshots (01.jpg & 07.jpg).
 * Returns lower numbers for core iOS 27 Page 1 apps so Page 1 looks like iOS 27 out of the box.
 */
internal fun ios27HomeSortPriority(packageName: String, label: String): Int = when (matchIOS27CoreIcon(packageName, label)) {
    IOS27CoreIcon.FACETIME -> 1
    IOS27CoreIcon.CALENDAR -> 2
    IOS27CoreIcon.PHOTOS -> 3
    IOS27CoreIcon.CAMERA -> 4
    IOS27CoreIcon.MAIL -> 5
    IOS27CoreIcon.NOTES -> 6
    IOS27CoreIcon.CLOCK -> 7
    IOS27CoreIcon.MAPS -> 8
    IOS27CoreIcon.TV -> 9
    IOS27CoreIcon.APP_STORE -> 10
    IOS27CoreIcon.GAMES -> 11
    IOS27CoreIcon.HEALTH -> 12
    IOS27CoreIcon.WALLET -> 13
    IOS27CoreIcon.SETTINGS -> 14
    IOS27CoreIcon.WEATHER -> 15
    IOS27CoreIcon.FILES -> 16
    IOS27CoreIcon.STOCKS -> 17
    IOS27CoreIcon.FIND_MY -> 18
    IOS27CoreIcon.HOME -> 19
    IOS27CoreIcon.PODCASTS -> 20
    IOS27CoreIcon.BOOKS -> 21
    IOS27CoreIcon.FITNESS -> 22
    IOS27CoreIcon.WATCH -> 23
    IOS27CoreIcon.REMINDERS -> 24
    IOS27CoreIcon.CONTACTS -> 25
    IOS27CoreIcon.TRANSLATE -> 26
    IOS27CoreIcon.TIPS -> 27
    IOS27CoreIcon.CALCULATOR -> 28
    IOS27CoreIcon.COMPASS -> 29
    IOS27CoreIcon.VOICE_MEMOS -> 30
    IOS27CoreIcon.SHORTCUTS -> 31
    IOS27CoreIcon.PASSWORDS -> 32
    else -> 100
}

internal fun tintColorForAppearance(appearance: String): Color? = when (appearance) {
    "Tinted · Blue" -> Color(0xFF4BA3FF)
    "Tinted · Violet" -> Color(0xFFA882FF)
    "Tinted · Mint" -> Color(0xFF4BE0B8)
    "Tinted · Rose" -> Color(0xFFFF7FA3)
    "Tinted · Gold" -> Color(0xFFFFC45E)
    else -> null
}

internal fun figmaIOS26DrawableRes(coreIcon: IOS27CoreIcon): Int? = when (coreIcon) {
    // Exact 1:1 iOS 27 icons extracted directly from the user's reference screenshots!
    IOS27CoreIcon.FACETIME -> R.drawable.ios27_facetime
    // CALENDAR intentionally uses live dynamic IOS27LiveCalendarIcon so weekday & day stay real-time!
    IOS27CoreIcon.PHOTOS -> R.drawable.ios27_photos
    IOS27CoreIcon.CAMERA -> R.drawable.ios27_camera
    IOS27CoreIcon.MAIL -> R.drawable.ios27_mail
    IOS27CoreIcon.NOTES -> R.drawable.ios27_notes
    IOS27CoreIcon.CLOCK -> R.drawable.ios27_clock_dial
    IOS27CoreIcon.MAPS -> R.drawable.ios27_maps
    IOS27CoreIcon.TV -> R.drawable.ios27_tv
    IOS27CoreIcon.APP_STORE -> R.drawable.ios27_app_store
    IOS27CoreIcon.GAMES -> R.drawable.ios27_games
    IOS27CoreIcon.HEALTH -> R.drawable.ios27_health
    IOS27CoreIcon.WALLET -> R.drawable.ios27_wallet
    IOS27CoreIcon.SETTINGS -> R.drawable.ios27_settings
    IOS27CoreIcon.PHONE -> R.drawable.ios27_phone
    IOS27CoreIcon.BROWSER -> R.drawable.ios27_safari
    IOS27CoreIcon.MESSAGES -> R.drawable.ios27_messages
    IOS27CoreIcon.MUSIC -> R.drawable.ios27_music
    IOS27CoreIcon.WEATHER -> R.drawable.ios27_weather
    IOS27CoreIcon.STOCKS -> R.drawable.ios27_stocks
    IOS27CoreIcon.FIND_MY -> R.drawable.ios27_find_my
    IOS27CoreIcon.HOME -> R.drawable.ios27_home
    IOS27CoreIcon.PODCASTS -> R.drawable.ios27_podcasts
    IOS27CoreIcon.BOOKS -> R.drawable.ios27_books
    IOS27CoreIcon.FITNESS -> R.drawable.ios27_fitness
    IOS27CoreIcon.WATCH -> R.drawable.ios27_watch
    IOS27CoreIcon.REMINDERS -> R.drawable.ios27_reminders
    IOS27CoreIcon.FILES -> R.drawable.ios27_files
    IOS27CoreIcon.PREVIEW -> R.drawable.ios27_preview
    IOS27CoreIcon.CONTACTS -> R.drawable.ios27_contacts
    IOS27CoreIcon.ITUNES_STORE -> R.drawable.ios27_itunes_store
    IOS27CoreIcon.TRANSLATE -> R.drawable.ios27_translate
    IOS27CoreIcon.FREEFORM -> R.drawable.ios27_freeform
    IOS27CoreIcon.JOURNAL -> R.drawable.ios27_journal
    IOS27CoreIcon.TIPS -> R.drawable.ios27_tips
    IOS27CoreIcon.VISION -> R.drawable.ios27_vision
    IOS27CoreIcon.VOICE_MEMOS -> R.drawable.ios27_voice_memos
    IOS27CoreIcon.COMPASS -> R.drawable.ios27_compass
    IOS27CoreIcon.MEASURE -> R.drawable.ios27_measure
    IOS27CoreIcon.MAGNIFIER -> R.drawable.ios27_magnifier
    IOS27CoreIcon.CALCULATOR -> R.drawable.ios27_calculator
    IOS27CoreIcon.SHORTCUTS -> R.drawable.ios27_shortcuts
    IOS27CoreIcon.PASSWORDS -> R.drawable.ios27_passwords
    IOS27CoreIcon.NEWS -> R.drawable.ios26_news
    else -> null
}

/**
 * Renders an authentic iOS 27 Liquid Glass app icon tile matching Apple's official iOS 27 design kit:
 * - True continuous squircle proportions (22.5% corner radius)
 * - Diagonal specular Liquid Glass rim catchlight (top-left & bottom-right)
 * - Official iOS 27 artwork for Camera (sapphire lens), Messages (organic bubble), Clock, Calendar,
 *   Photos, Safari, Settings (spoked metallic gear), Maps, Mail, Music, App Store, Wallet, Health, etc.
 */
@Composable
private fun RenderIOS27SourceIcon(
    bundledRes: Int?,
    coreIcon: IOS27CoreIcon?,
    bitmap: ImageBitmap,
    label: String,
    isDarkGlass: Boolean,
    size: Dp,
    imgModifier: Modifier,
    colorFilter: ColorFilter? = null,
    alpha: Float = 1f
) {
    when {
        bundledRes != null -> {
            val resBitmap = androidx.compose.ui.graphics.ImageBitmap.imageResource(id = bundledRes)
            Image(
                bitmap = resBitmap,
                contentDescription = label,
                modifier = imgModifier,
                contentScale = ContentScale.Crop,
                colorFilter = colorFilter,
                alpha = alpha,
                filterQuality = FilterQuality.High
            )
        }
        coreIcon != null && colorFilter == null -> IOS27CoreIconArtwork(
            coreIcon = coreIcon,
            dark = isDarkGlass,
            size = size
        )
        else -> Image(
            bitmap = bitmap,
            contentDescription = label,
            modifier = imgModifier,
            contentScale = ContentScale.Crop,
            colorFilter = colorFilter,
            alpha = alpha,
            filterQuality = FilterQuality.High
        )
    }
}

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
    val useIOS27CoreArtwork = !hasCustomBitmap && appearance != "Keep Current Icons"
    val coreAssignments = LocalWippixCoreIconAssignments.current
    val coreIcon = if (useIOS27CoreArtwork) {
        if (coreAssignments.isNotEmpty()) coreAssignments[packageName]
        else matchIOS27CoreIcon(packageName, label)
    } else null
    val bundledRes = coreIcon?.let { figmaIOS26DrawableRes(it) }
    val badgeCount = LocalWippixNotificationBadges.current[packageName] ?: 0
    val packBitmap = if (!hasCustomBitmap) LocalWippixIconPackBitmaps.current[packageName] else null

    Box(modifier = modifier.size(size)) {
    when {
        packBitmap != null -> {
            Image(
                bitmap = packBitmap,
                contentDescription = label,
                modifier = Modifier.fillMaxSize().clip(shape),
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High
            )
        }
        !hasCustomBitmap && !isClearGlass && !isTintedGlass && isWippixLiveClockApp(packageName, label) -> {
            WippixLiveClockIcon(size = size, modifier = Modifier.fillMaxSize())
        }
        !hasCustomBitmap && !isClearGlass && !isTintedGlass && isWippixLiveCalendarApp(packageName, label) -> {
            WippixLiveCalendarIcon(size = size, modifier = Modifier.fillMaxSize())
        }
        isClearGlass -> {
            // True iOS 26 ClearLight Liquid Glass: etched translucent crystal artwork (NEVER solid white!)
            val clearMatrix = remember {
                ColorFilter.colorMatrix(
                    ColorMatrix(
                        floatArrayOf(
                            0.36f, 0.48f, 0.16f, 0f, 34f,
                            0.36f, 0.48f, 0.16f, 0f, 38f,
                            0.36f, 0.48f, 0.16f, 0f, 46f,
                            0f, 0f, 0f, 0.86f, 0f
                        )
                    )
                )
            }
            // GPU-fast iOS 26 ClearLight Liquid Glass tile (avoids spawning 24 separate AGSL RuntimeShaders per page!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(6.dp, shape, ambientColor = Color(0x44000000), spotColor = Color(0x55000000))
                    .clip(shape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0x48FFFFFF), Color(0x22E8F2FF), Color(0x38FFFFFF))
                        )
                    )
                    .ios27GlassBezel(cornerRadius),
                contentAlignment = Alignment.Center
            ) {
                RenderIOS27SourceIcon(
                    bundledRes = bundledRes,
                    coreIcon = coreIcon,
                    bitmap = bitmap,
                    label = label,
                    isDarkGlass = isDarkGlass,
                    size = size,
                    imgModifier = Modifier.fillMaxSize(0.84f).clip(RoundedCornerShape(cornerRadius * 0.78f)),
                    colorFilter = clearMatrix,
                    alpha = 0.92f
                )
            }
        }

        isTintedGlass && tintAccent != null -> {
            // True iOS 26/27 Tinted Glass using your Figma iOS 26 icons (NOT stock Android logos!)
            val matrix = remember(tintAccent) {
                val r = tintAccent.red
                val g = tintAccent.green
                val b = tintAccent.blue
                ColorFilter.colorMatrix(
                    ColorMatrix(
                        floatArrayOf(
                            0.34f * r, 0.54f * r, 0.12f * r, 0f, 22f * r,
                            0.34f * g, 0.54f * g, 0.12f * g, 0f, 22f * g,
                            0.34f * b, 0.54f * b, 0.12f * b, 0f, 22f * b,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            // GPU-fast iOS 26/27 Tinted Glass tile (avoids spawning 24 separate AGSL RuntimeShaders per page!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(6.dp, shape, ambientColor = Color(0x55000000), spotColor = Color(0x70000000))
                    .clip(shape)
                    .background(Color(0xD90E1118))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                tintAccent.copy(alpha = 0.28f),
                                Color.Transparent,
                                tintAccent.copy(alpha = 0.16f)
                            )
                        )
                    )
                    .ios27GlassBezel(cornerRadius),
                contentAlignment = Alignment.Center
            ) {
                RenderIOS27SourceIcon(
                    bundledRes = bundledRes,
                    coreIcon = coreIcon,
                    bitmap = bitmap,
                    label = label,
                    isDarkGlass = isDarkGlass,
                    size = size,
                    imgModifier = Modifier.fillMaxSize(0.84f).clip(RoundedCornerShape(cornerRadius * 0.78f)),
                    colorFilter = matrix
                )
            }
        }

        isDarkGlass -> {
            // True iOS 26/27 Dark Icons: deep obsidian tile + rich contrast-shifted dark finish
            val darkFilter = remember {
                ColorFilter.colorMatrix(
                    ColorMatrix(
                        floatArrayOf(
                            0.64f, 0f, 0f, 0f, -26f,
                            0f, 0.64f, 0f, 0f, -26f,
                            0f, 0f, 0.70f, 0f, -20f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(8.dp, shape, ambientColor = Color(0x66000000), spotColor = Color(0x88000000))
                    .clip(shape)
                    .background(Color(0xFF14161D))
                    .ios27GlassBezel(cornerRadius)
            ) {
                RenderIOS27SourceIcon(
                    bundledRes = bundledRes,
                    coreIcon = coreIcon,
                    bitmap = bitmap,
                    label = label,
                    isDarkGlass = isDarkGlass,
                    size = size,
                    imgModifier = Modifier.fillMaxSize(),
                    colorFilter = darkFilter
                )
            }
        }

        coreIcon != null -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(8.dp, shape, ambientColor = Color(0x55000000), spotColor = Color(0x70000000))
                    .clip(shape)
                    .ios27GlassBezel(cornerRadius)
            ) {
                RenderIOS27SourceIcon(
                    bundledRes = bundledRes,
                    coreIcon = coreIcon,
                    bitmap = bitmap,
                    label = label,
                    isDarkGlass = isDarkGlass,
                    size = size,
                    imgModifier = Modifier.fillMaxSize()
                )
            }
        }

        else -> {
            val darkFilter: ColorFilter? = null

            Box(
                modifier = Modifier
                    .fillMaxSize()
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
                            val s = if (hasCustomBitmap) 1f else 1.06f
                            scaleX = s
                            scaleY = s
                        },
                    contentScale = ContentScale.Crop,
                    colorFilter = darkFilter,
                    filterQuality = FilterQuality.High
                )
            }
        }
    }
    // Authentic red iOS unread notification badge (Home, Dock, Library & Search icons)
    if (badgeCount > 0 && size >= 44.dp) {
        val badgeText = if (badgeCount > 99) "99+" else badgeCount.toString()
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 5.dp, y = (-5).dp)
                .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                .shadow(4.dp, CircleShape, ambientColor = Color(0x66000000), spotColor = Color(0x88000000))
                .clip(CircleShape)
                .background(Color(0xFFFF3B30))
                .padding(horizontal = 5.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badgeText,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
    }
}

private fun Modifier.ios27GlassBezel(cornerRadius: Dp): Modifier = this.drawWithContent {
    drawContent()
    val rPx = cornerRadius.toPx()
    drawRect(
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.22f),
            0.26f to Color.White.copy(alpha = 0.04f),
            0.78f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.14f)
        )
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.68f),
            0.30f to Color.White.copy(alpha = 0.14f),
            0.68f to Color.White.copy(alpha = 0.08f),
            1f to Color.White.copy(alpha = 0.42f)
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
        IOS27CoreIcon.MESSAGES -> IOS27MessagesIcon(dark)
        IOS27CoreIcon.CAMERA -> IOS27CameraLensIcon(dark)
        IOS27CoreIcon.PHOTOS -> IOS27PhotosIcon(dark)
        IOS27CoreIcon.BROWSER -> IOS27SafariIcon(dark)
        IOS27CoreIcon.SETTINGS -> IOS27SettingsGearIcon(dark)
        IOS27CoreIcon.CALCULATOR -> IOS27CalculatorIcon()
        IOS27CoreIcon.WEATHER -> IOS27WeatherIcon(dark)
        IOS27CoreIcon.COMPASS -> IOS27CompassIcon()
        IOS27CoreIcon.NOTES -> IOS27NotesIcon(dark)
        IOS27CoreIcon.MUSIC -> {
            // Matches iOS 27 dock Music icon (clean white squircle with crisp black note, or dark inverted)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (dark) Brush.verticalGradient(listOf(Color(0xFF26171B), Color(0xFF150E11)))
                        else Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF0F2F6)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.MusicNote,
                    contentDescription = "Music",
                    tint = if (dark) Color(0xFFFF4D6D) else Color(0xFF14151A),
                    modifier = Modifier.fillMaxSize(0.60f)
                )
            }
        }
        IOS27CoreIcon.MAIL -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (dark) Brush.verticalGradient(listOf(Color(0xFF192438), Color(0xFF101828)))
                        else Brush.verticalGradient(listOf(Color(0xFF1D84FF), Color(0xFF59C1FF)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Email,
                    contentDescription = "Mail",
                    tint = if (dark) Color(0xFF54A8FF) else Color.White,
                    modifier = Modifier.fillMaxSize(0.62f)
                )
            }
        }
        IOS27CoreIcon.MAPS -> IOS27MapsIcon()
        IOS27CoreIcon.APP_STORE -> IOS27AppStoreIcon(dark)
        IOS27CoreIcon.WALLET -> IOS27WalletIcon()
        IOS27CoreIcon.HEALTH -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(if (dark) Color(0xFF1C1E26) else Color.White),
                contentAlignment = Alignment.TopEnd
            ) {
                Icon(
                    Icons.Default.Favorite,
                    contentDescription = "Health",
                    tint = Color(0xFFFF2D55),
                    modifier = Modifier.padding(size * 0.14f).size(size * 0.44f)
                )
            }
        }
        IOS27CoreIcon.GAMES -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFFFF5E57), Color(0xFFE6202C)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.RocketLaunch,
                    contentDescription = "Games",
                    tint = Color.White,
                    modifier = Modifier.fillMaxSize(0.56f)
                )
            }
        }
        IOS27CoreIcon.FACETIME -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF66EE78), Color(0xFF22C543)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Videocam,
                    contentDescription = "FaceTime",
                    tint = Color.White,
                    modifier = Modifier.fillMaxSize(0.58f)
                )
            }
        }
        else -> Unit
    }
}

/**
 * Smooth organic iOS 27 Messages bubble with curved tail (matches Image 3 right dock).
 */
@Composable
private fun IOS27MessagesIcon(dark: Boolean) {
    Canvas(
        Modifier
            .fillMaxSize()
            .background(
                if (dark) Brush.linearGradient(listOf(Color(0xFF1B231E), Color(0xFF101512)))
                else Brush.verticalGradient(listOf(Color(0xFF6CF27E), Color(0xFF22C543)))
            )
    ) {
        val w = size.width
        val h = size.height
        val bubbleColor = if (dark) Color(0xFF4CE368) else Color.White
        drawOval(
            color = bubbleColor,
            topLeft = Offset(w * 0.14f, h * 0.19f),
            size = Size(w * 0.72f, h * 0.56f)
        )
        val tail = Path().apply {
            moveTo(w * 0.28f, h * 0.65f)
            quadraticTo(w * 0.24f, h * 0.78f, w * 0.16f, h * 0.81f)
            quadraticTo(w * 0.34f, h * 0.78f, w * 0.43f, h * 0.71f)
            close()
        }
        drawPath(tail, bubbleColor)
    }
}

/**
 * Official iOS 27 Camera icon: full-bleed dark titanium bezel & deep multi-ring sapphire optical lens
 * (matches Image 1 & Image 3 right!).
 */
@Composable
private fun IOS27CameraLensIcon(dark: Boolean) {
    Canvas(
        Modifier
            .fillMaxSize()
            .background(
                if (dark) Brush.verticalGradient(listOf(Color(0xFF2F323B), Color(0xFF171920)))
                else Brush.verticalGradient(listOf(Color(0xFFCFD4DF), Color(0xFF8B92A0)))
            )
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension * 0.44f
        // Outer metallic ring
        drawCircle(
            brush = Brush.linearGradient(listOf(Color(0xFF3E424E), Color(0xFF181A20))),
            radius = r,
            center = center
        )
        // Inner anodized barrel
        drawCircle(Color(0xFF0C0D12), radius = r * 0.82f, center = center)
        drawCircle(
            color = Color(0xFF30384A),
            radius = r * 0.74f,
            center = center,
            style = Stroke(width = size.minDimension * 0.025f)
        )
        // Multi-coated sapphire glass optical element
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF2C5AA0), Color(0xFF142442), Color(0xFF090D18)),
                center = Offset(center.x - r * 0.14f, center.y - r * 0.16f),
                radius = r * 0.72f
            ),
            radius = r * 0.60f,
            center = center
        )
        // Deep center aperture
        drawCircle(Color(0xFF06080E), radius = r * 0.30f, center = center)
        // Cyan/indigo anti-reflective coating reflections
        drawCircle(
            Color(0x8858B8FF),
            radius = r * 0.16f,
            center = Offset(center.x - r * 0.24f, center.y - r * 0.24f)
        )
        drawCircle(
            Color.White.copy(alpha = 0.85f),
            radius = r * 0.08f,
            center = Offset(center.x - r * 0.28f, center.y - r * 0.28f)
        )
        drawCircle(
            Color(0x6640E0D0),
            radius = r * 0.09f,
            center = Offset(center.x + r * 0.22f, center.y + r * 0.22f)
        )
    }
}

/**
 * Precision spoked metallic Settings gear matching Image 1 & Image 3 right.
 */
@Composable
private fun IOS27SettingsGearIcon(dark: Boolean) {
    Canvas(
        Modifier
            .fillMaxSize()
            .background(
                if (dark) Brush.verticalGradient(listOf(Color(0xFF353842), Color(0xFF1C1E26)))
                else Brush.verticalGradient(listOf(Color(0xFFC8CDD8), Color(0xFF7D8390)))
            )
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerR = size.minDimension * 0.41f
        val innerR = size.minDimension * 0.31f
        val gearColor = if (dark) Color(0xFFB8BDC9) else Color(0xFFF3F5FA)
        val darkRing = if (dark) Color(0xFF1C1E26) else Color(0xFF454954)
        // 18 precision teeth
        for (i in 0 until 18) {
            val angle = i * 20.0 * PI / 180.0
            drawLine(
                color = gearColor,
                start = Offset(center.x + innerR * 0.88f * cos(angle).toFloat(), center.y + innerR * 0.88f * sin(angle).toFloat()),
                end = Offset(center.x + outerR * cos(angle).toFloat(), center.y + outerR * sin(angle).toFloat()),
                strokeWidth = size.minDimension * 0.055f,
                cap = StrokeCap.Round
            )
        }
        drawCircle(gearColor, radius = innerR, center = center)
        drawCircle(darkRing, radius = innerR * 0.72f, center = center)
        // 3 radial spokes
        for (i in 0 until 3) {
            val angle = (i * 120.0 - 90.0) * PI / 180.0
            drawLine(
                color = gearColor,
                start = center,
                end = Offset(center.x + innerR * 0.78f * cos(angle).toFloat(), center.y + innerR * 0.78f * sin(angle).toFloat()),
                strokeWidth = size.minDimension * 0.065f,
                cap = StrokeCap.Round
            )
        }
        drawCircle(gearColor, radius = innerR * 0.34f, center = center)
        drawCircle(darkRing, radius = innerR * 0.16f, center = center)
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

    Canvas(Modifier.fillMaxSize().background(if (dark) Color(0xFF14151A) else Color(0xFF1C1D22))) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.43f
        drawCircle(
            color = if (dark) Color(0xFF23252E) else Color.White,
            radius = radius,
            center = center
        )
        val tickColor = if (dark) Color(0xFFE5E7EF) else Color(0xFF141518)
        for (i in 0 until 12) {
            val angleRad = (i * 30.0 - 90.0) * PI / 180.0
            val outer = Offset(
                center.x + (radius * 0.87f) * cos(angleRad).toFloat(),
                center.y + (radius * 0.87f) * sin(angleRad).toFloat()
            )
            val inner = Offset(
                center.x + (radius * if (i % 3 == 0) 0.66f else 0.76f) * cos(angleRad).toFloat(),
                center.y + (radius * if (i % 3 == 0) 0.66f else 0.76f) * sin(angleRad).toFloat()
            )
            drawLine(
                color = tickColor,
                start = inner,
                end = outer,
                strokeWidth = if (i % 3 == 0) size.minDimension * 0.038f else size.minDimension * 0.020f,
                cap = StrokeCap.Round
            )
        }
        val hourAngle = ((hour + minute / 60f) * 30f - 90f) * (PI / 180.0)
        drawLine(
            color = tickColor,
            start = center,
            end = Offset(
                center.x + radius * 0.50f * cos(hourAngle).toFloat(),
                center.y + radius * 0.50f * sin(hourAngle).toFloat()
            ),
            strokeWidth = size.minDimension * 0.052f,
            cap = StrokeCap.Round
        )
        val minAngle = ((minute + second / 60f) * 6f - 90f) * (PI / 180.0)
        drawLine(
            color = tickColor,
            start = center,
            end = Offset(
                center.x + radius * 0.74f * cos(minAngle).toFloat(),
                center.y + radius * 0.74f * sin(minAngle).toFloat()
            ),
            strokeWidth = size.minDimension * 0.036f,
            cap = StrokeCap.Round
        )
        val secAngle = (second * 6f - 90f) * (PI / 180.0)
        drawLine(
            color = Color(0xFFFF9500),
            start = Offset(
                center.x - radius * 0.16f * cos(secAngle).toFloat(),
                center.y - radius * 0.16f * sin(secAngle).toFloat()
            ),
            end = Offset(
                center.x + radius * 0.80f * cos(secAngle).toFloat(),
                center.y + radius * 0.80f * sin(secAngle).toFloat()
            ),
            strokeWidth = size.minDimension * 0.018f,
            cap = StrokeCap.Round
        )
        drawCircle(Color(0xFFFF9500), radius = size.minDimension * 0.038f, center = center)
    }
}

@Composable
private fun IOS27LiveCalendarIcon(dark: Boolean, size: Dp) {
    val today = remember { Calendar.getInstance() }
    val weekday = remember {
        SimpleDateFormat("EEE", Locale.getDefault()).format(Date())
    }
    val day = today.get(Calendar.DAY_OF_MONTH).toString()
    Column(
        Modifier
            .fillMaxSize()
            .background(if (dark) Color(0xFF1C1D24) else Color(0xFFFCFCFE))
            .padding(top = size * 0.11f, bottom = size * 0.07f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = weekday,
            color = Color(0xFFFF3B30),
            fontSize = (size.value * 0.19f).sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = (size.value * 0.21f).sp
        )
        Text(
            text = day,
            color = if (dark) Color.White else Color(0xFF111216),
            fontSize = (size.value * 0.49f).sp,
            fontWeight = FontWeight.Medium,
            lineHeight = (size.value * 0.50f).sp,
            letterSpacing = (-1).sp
        )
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
                    color = color.copy(alpha = 0.84f),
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
        for (i in 0 until 24) {
            val angle = i * 15.0 * PI / 180.0
            val innerR = if (i % 2 == 0) radius * 0.78f else radius * 0.86f
            drawLine(
                color = Color.White.copy(alpha = 0.88f),
                start = Offset(center.x + innerR * cos(angle).toFloat(), center.y + innerR * sin(angle).toFloat()),
                end = Offset(center.x + radius * 0.94f * cos(angle).toFloat(), center.y + radius * 0.94f * sin(angle).toFloat()),
                strokeWidth = size.minDimension * 0.015f,
                cap = StrokeCap.Round
            )
        }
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
private fun IOS27MapsIcon() {
    Canvas(Modifier.fillMaxSize().background(Color(0xFFEFF4EA))) {
        val w = size.width
        val h = size.height
        // Green park quadrant
        drawRect(Color(0xFF5AD46E), topLeft = Offset(w * 0.48f, 0f), size = Size(w * 0.52f, h * 0.52f))
        // Pink/coral city block
        drawRect(Color(0xFFFF88A4), topLeft = Offset(0f, h * 0.58f), size = Size(w * 0.36f, h * 0.42f))
        // Highway diagonal
        drawLine(Color(0xFFFFCC00), Offset(0f, h * 0.38f), Offset(w, h * 0.38f), strokeWidth = w * 0.11f)
        drawLine(Color.White, Offset(w * 0.56f, 0f), Offset(w * 0.56f, h), strokeWidth = w * 0.12f)
        // Blue navigation arrow badge
        val c = Offset(w * 0.44f, h * 0.62f)
        drawCircle(Color(0xFF007AFF), radius = w * 0.24f, center = c)
        val arrow = Path().apply {
            moveTo(c.x, c.y - w * 0.13f)
            lineTo(c.x + w * 0.10f, c.y + w * 0.10f)
            lineTo(c.x, c.y + w * 0.05f)
            lineTo(c.x - w * 0.10f, c.y + w * 0.10f)
            close()
        }
        drawPath(arrow, Color.White)
    }
}

@Composable
private fun IOS27AppStoreIcon(dark: Boolean) {
    Canvas(
        Modifier
            .fillMaxSize()
            .background(
                if (dark) Brush.verticalGradient(listOf(Color(0xFF172740), Color(0xFF0F1929)))
                else Brush.verticalGradient(listOf(Color(0xFF28A4FF), Color(0xFF006EFF)))
            )
    ) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.085f
        val color = if (dark) Color(0xFF42A5FF) else Color.White
        drawLine(color, Offset(w * 0.50f, h * 0.22f), Offset(w * 0.26f, h * 0.74f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.50f, h * 0.22f), Offset(w * 0.74f, h * 0.74f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.22f, h * 0.62f), Offset(w * 0.78f, h * 0.62f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun IOS27WalletIcon() {
    Canvas(Modifier.fillMaxSize().background(Color(0xFF1B1C22))) {
        val w = size.width
        val h = size.height
        val r = CornerRadius(w * 0.09f, w * 0.09f)
        drawRoundRect(Color(0xFF007AFF), Offset(w * 0.14f, h * 0.20f), Size(w * 0.72f, h * 0.24f), r)
        drawRoundRect(Color(0xFFFF9F0A), Offset(w * 0.14f, h * 0.29f), Size(w * 0.72f, h * 0.24f), r)
        drawRoundRect(Color(0xFF34C759), Offset(w * 0.14f, h * 0.38f), Size(w * 0.72f, h * 0.24f), r)
        drawRoundRect(Color(0xFFFF453A), Offset(w * 0.14f, h * 0.47f), Size(w * 0.72f, h * 0.24f), r)
        drawRoundRect(Color(0xFFF2F2F7), Offset(w * 0.14f, h * 0.56f), Size(w * 0.72f, h * 0.26f), r)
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
        val p1 = centers[0].first
        drawLine(Color.White, Offset(p1.x - sym, p1.y), Offset(p1.x + sym, p1.y), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(p1.x, p1.y - sym), Offset(p1.x, p1.y + sym), stroke, StrokeCap.Round)
        val p2 = centers[1].first
        drawLine(Color.White, Offset(p2.x - sym, p2.y), Offset(p2.x + sym, p2.y), stroke, StrokeCap.Round)
        val p3 = centers[2].first
        val d = sym * 0.72f
        drawLine(Color.White, Offset(p3.x - d, p3.y - d), Offset(p3.x + d, p3.y + d), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(p3.x + d, p3.y - d), Offset(p3.x - d, p3.y + d), stroke, StrokeCap.Round)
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
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFFFE55C), Color(0xFFFFB800)),
                center = Offset(w * 0.62f, h * 0.38f),
                radius = w * 0.22f
            ),
            radius = w * 0.19f,
            center = Offset(w * 0.62f, h * 0.38f)
        )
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
