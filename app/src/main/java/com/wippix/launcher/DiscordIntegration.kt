package com.wippix.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

internal data class WippixDiscordProfile(
    val userId: String,
    val username: String,
    val displayName: String,
    val inWippixServer: Boolean,
    val serverName: String,
    val roleLabel: String,
    val roleBadgeHex: Long,
    val roleCount: Int
)

internal object WippixDiscordAuth {
    private const val PREFS = "wippix_settings"
    const val REDIRECT_URI_LOCAL = "http://localhost:53134/callback"
    const val REDIRECT_URI_SCHEME = "wippix://discord-auth"
    const val TARGET_SERVER_NAME = "Wippix Desktop"

    fun loadSavedProfile(context: Context): WippixDiscordProfile? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val userId = prefs.getString("discord_user_id", "").orEmpty()
        if (userId.isBlank()) return null
        return WippixDiscordProfile(
            userId = userId,
            username = prefs.getString("discord_username", "").orEmpty(),
            displayName = prefs.getString("discord_display_name", "").orEmpty(),
            inWippixServer = prefs.getBoolean("discord_in_wippix_server", false),
            serverName = prefs.getString("discord_server_name", TARGET_SERVER_NAME).orEmpty().ifBlank { TARGET_SERVER_NAME },
            roleLabel = prefs.getString("discord_role_label", "Member").orEmpty(),
            roleBadgeHex = prefs.getLong("discord_role_hex", 0xFF5865F2L),
            roleCount = prefs.getInt("discord_role_count", 0)
        )
    }

    fun getClientId(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("discord_oauth_client_id", "").orEmpty().trim()

    fun setClientId(context: Context, clientId: String, guildId: String = "", inviteUrl: String = "") {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("discord_oauth_client_id", clientId.trim())
            .putString("discord_target_guild_id", guildId.trim())
            .putString("discord_server_invite", inviteUrl.trim())
            .apply()
    }

    fun signOut(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("discord_access_token")
            .remove("discord_user_id")
            .remove("discord_username")
            .remove("discord_display_name")
            .remove("discord_in_wippix_server")
            .remove("discord_role_label")
            .remove("discord_role_hex")
            .remove("discord_role_count")
            .apply()
    }

    fun buildAuthorizeUrl(clientId: String, redirectUri: String = REDIRECT_URI_LOCAL): String {
        val encodedRedirect = URLEncoder.encode(redirectUri, "UTF-8")
        val scope = URLEncoder.encode("identify guilds guilds.members.read", "UTF-8")
        return "https://discord.com/oauth2/authorize?client_id=${clientId.trim()}&redirect_uri=$encodedRedirect&response_type=token&scope=$scope&prompt=consent"
    }

    fun extractTokenFromUrl(url: String): String? {
        val fragment = url.substringAfter('#', "")
        val query = url.substringAfter('?', "").substringBefore('#')
        val params = (if (fragment.isNotBlank()) fragment else query).split('&')
        for (pair in params) {
            val idx = pair.indexOf('=')
            if (idx > 0 && pair.substring(0, idx) == "access_token") {
                return Uri.decode(pair.substring(idx + 1)).takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private fun discordGet(endpoint: String, accessToken: String): String {
        val conn = (URL("https://discord.com/api/v10$endpoint").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Authorization", "Bearer ${accessToken.trim()}")
            setRequestProperty("User-Agent", "WippixLauncher (Android, 0.9.18)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("Discord API returned HTTP ${conn.responseCode}")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun verifyAndSaveToken(context: Context, accessToken: String): Result<WippixDiscordProfile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanToken = accessToken.trim().removePrefix("Bearer ").trim()
                val meObj = JSONObject(discordGet("/users/@me", cleanToken))
                val userId = meObj.getString("id")
                val username = meObj.optString("username", "user")
                val displayName = meObj.optString("global_name", "").takeIf { it.isNotBlank() && it != "null" } ?: username

                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val targetGuildId = prefs.getString("discord_target_guild_id", "").orEmpty().trim()
                val guildsArr = runCatching { JSONArray(discordGet("/users/@me/guilds", cleanToken)) }.getOrDefault(JSONArray())

                var matchedGuild: JSONObject? = null
                for (i in 0 until guildsArr.length()) {
                    val g = guildsArr.optJSONObject(i) ?: continue
                    val gId = g.optString("id")
                    val gName = g.optString("name")
                    if ((targetGuildId.isNotBlank() && gId == targetGuildId) ||
                        gName.equals(TARGET_SERVER_NAME, ignoreCase = true) ||
                        gName.contains("wippix desktop", ignoreCase = true)
                    ) {
                        matchedGuild = g
                        break
                    }
                }
                if (matchedGuild == null) {
                    for (i in 0 until guildsArr.length()) {
                        val g = guildsArr.optJSONObject(i) ?: continue
                        if (g.optString("name").contains("wippix", ignoreCase = true)) {
                            matchedGuild = g
                            break
                        }
                    }
                }

                var inServer = false
                var resolvedServerName = TARGET_SERVER_NAME
                var roleLabel = "Not in Wippix Desktop Server"
                var roleHex = 0xFF64748BL
                var roleCount = 0

                if (matchedGuild != null) {
                    inServer = true
                    val guildId = matchedGuild.optString("id")
                    resolvedServerName = matchedGuild.optString("name", TARGET_SERVER_NAME)
                    val isOwner = matchedGuild.optBoolean("owner", false)
                    val perms = matchedGuild.optString("permissions", "0").toLongOrNull() ?: 0L
                    val isAdmin = (perms and 0x8L) != 0L
                    val isStaff = (perms and 0x20L) != 0L || (perms and 0x10000000L) != 0L

                    val memberJson = runCatching {
                        JSONObject(discordGet("/users/@me/guilds/$guildId/member", cleanToken))
                    }.getOrNull()

                    val rolesArr = memberJson?.optJSONArray("roles") ?: JSONArray()
                    roleCount = rolesArr.length()
                    val isBooster = memberJson?.optString("premium_since", "")
                        ?.let { it.isNotBlank() && it != "null" } == true
                    val nick = memberJson?.optString("nick", "")
                        ?.takeIf { it.isNotBlank() && it != "null" }

                    // Optional custom role-ID -> role-name JSON mapping in prefs
                    val customRoleMap = runCatching {
                        JSONObject(prefs.getString("discord_role_map_json", "{}") ?: "{}")
                    }.getOrDefault(JSONObject())
                    var customMatchedRole: String? = null
                    for (rIdx in 0 until rolesArr.length()) {
                        val rId = rolesArr.optString(rIdx)
                        val mapped = customRoleMap.optString(rId, "")
                        if (mapped.isNotBlank()) {
                            customMatchedRole = mapped
                            break
                        }
                    }

                    when {
                        isOwner -> {
                            roleLabel = "Server Owner · $resolvedServerName"
                            roleHex = 0xFFF59E0BL
                        }
                        customMatchedRole != null -> {
                            roleLabel = "$customMatchedRole · $resolvedServerName"
                            roleHex = 0xFF8B5CF6L
                        }
                        isAdmin -> {
                            roleLabel = "Admin · $resolvedServerName"
                            roleHex = 0xFFEC4899L
                        }
                        isStaff -> {
                            roleLabel = "Moderator · $resolvedServerName"
                            roleHex = 0xFF06B6D4L
                        }
                        isBooster -> {
                            roleLabel = "Server Booster · $resolvedServerName"
                            roleHex = 0xFFF472B6L
                        }
                        roleCount > 0 -> {
                            roleLabel = "Verified Member · $roleCount Role${if (roleCount == 1) "" else "s"}"
                            roleHex = 0xFF5865F2L
                        }
                        else -> {
                            roleLabel = "Member · $resolvedServerName"
                            roleHex = 0xFF34C759L
                        }
                    }

                    val finalDisplay = nick ?: displayName
                    val profile = WippixDiscordProfile(
                        userId = userId,
                        username = username,
                        displayName = finalDisplay,
                        inWippixServer = true,
                        serverName = resolvedServerName,
                        roleLabel = roleLabel,
                        roleBadgeHex = roleHex,
                        roleCount = roleCount
                    )
                    saveProfile(prefs, cleanToken, profile)
                    return@runCatching profile
                }

                val profile = WippixDiscordProfile(
                    userId = userId,
                    username = username,
                    displayName = displayName,
                    inWippixServer = inServer,
                    serverName = resolvedServerName,
                    roleLabel = roleLabel,
                    roleBadgeHex = roleHex,
                    roleCount = roleCount
                )
                saveProfile(prefs, cleanToken, profile)
                profile
            }
        }

    private fun saveProfile(
        prefs: android.content.SharedPreferences,
        token: String,
        profile: WippixDiscordProfile
    ) {
        prefs.edit()
            .putString("discord_access_token", token)
            .putString("discord_user_id", profile.userId)
            .putString("discord_username", profile.username)
            .putString("discord_display_name", profile.displayName)
            .putBoolean("discord_in_wippix_server", profile.inWippixServer)
            .putString("discord_server_name", profile.serverName)
            .putString("discord_role_label", profile.roleLabel)
            .putLong("discord_role_hex", profile.roleBadgeHex)
            .putInt("discord_role_count", profile.roleCount)
            .apply()
    }
}

/**
 * Reusable Discord Add-On Card for Setup Wizard & Settings:
 * Authenticates via Discord OAuth2, checks membership in the "Wippix Desktop" Discord server,
 * and displays the user's live verified server role badge.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun WippixDiscordAddonCard(
    darkSurface: Boolean = true,
    onProfileUpdated: (WippixDiscordProfile?) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf(WippixDiscordAuth.loadSavedProfile(context)) }
    var showOAuthWebView by remember { mutableStateOf(false) }
    var showConfigSheet by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    val primaryText = if (darkSurface) Color.White else Color(0xFF17181C)
    val secondaryText = if (darkSurface) Color(0xCCDBE5F5) else Color(0xFF5E6370)
    val cardBg = if (darkSurface) Color(0x44161D2E) else Color(0xD8FFFFFF)
    val borderCol = if (darkSurface) Color(0x40FFFFFF) else Color(0x22000000)

    fun handleAccessToken(token: String) {
        showOAuthWebView = false
        showConfigSheet = false
        busy = true
        errorMsg = ""
        scope.launch {
            val res = WippixDiscordAuth.verifyAndSaveToken(context, token)
            busy = false
            res.onSuccess { p ->
                profile = p
                onProfileUpdated(p)
            }.onFailure { e ->
                errorMsg = e.message ?: "Couldn't verify Discord account."
            }
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(cardBg)
            .border(0.9.dp, borderCol, RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF5865F2), Color(0xFF4752C4)))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Groups, contentDescription = "Discord", tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (profile != null) profile!!.displayName else "Wippix Desktop · Discord",
                            color = primaryText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (profile?.inWippixServer == true) {
                            Icon(Icons.Default.Verified, contentDescription = "Verified", tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        if (profile != null) "@${profile!!.username} · Synced with Discord"
                        else "Sign in to sync your role from the Wippix Desktop server",
                        color = secondaryText,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "Configure Discord OAuth",
                    tint = secondaryText,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { showConfigSheet = true }
                )
            }

            if (profile != null) {
                val p = profile!!
                val badgeColor = Color(p.roleBadgeHex)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(badgeColor.copy(alpha = 0.18f))
                        .border(0.8.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        p.roleLabel,
                        color = primaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x245865F2))
                            .clickable {
                                val savedToken = context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
                                    .getString("discord_access_token", "").orEmpty()
                                if (savedToken.isNotBlank()) handleAccessToken(savedToken)
                                else showConfigSheet = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFF818CF8), modifier = Modifier.size(15.dp))
                            Text("Refresh Role", color = primaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Box(
                        Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x22FF3B30))
                            .clickable {
                                WippixDiscordAuth.signOut(context)
                                profile = null
                                onProfileUpdated(null)
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = "Sign out", tint = Color(0xFFFF453A), modifier = Modifier.size(16.dp))
                    }
                }
            } else {
                if (errorMsg.isNotBlank()) {
                    Text(errorMsg, color = Color(0xFFFF6B6B), fontSize = 11.sp)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF5865F2), Color(0xFF6D5DFB))))
                        .clickable(enabled = !busy) {
                            val cid = WippixDiscordAuth.getClientId(context)
                            if (cid.isNotBlank()) {
                                showOAuthWebView = true
                            } else {
                                showConfigSheet = true
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (busy) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Text(
                            "Sign in with Discord · Wippix Desktop",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    // In-App Official Discord OAuth2 Authorize Sheet (intercepts localhost/wippix redirect automatically!)
    if (showOAuthWebView) {
        val cid = WippixDiscordAuth.getClientId(context)
        val authUrl = remember(cid) { WippixDiscordAuth.buildAuthorizeUrl(cid) }
        Dialog(
            onDismissRequest = { showOAuthWebView = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xE6080B12))
                    .padding(horizontal = 14.dp, vertical = 28.dp)
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(26.dp))
                        .background(Color(0xFF12151E))
                        .border(1.dp, Color(0x38FFFFFF), RoundedCornerShape(26.dp))
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Discord OAuth2 · Wippix Desktop", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Browser",
                                color = Color(0xFF7AA7FF),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    val browserUrl = WippixDiscordAuth.buildAuthorizeUrl(cid, WippixDiscordAuth.REDIRECT_URI_SCHEME)
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(browserUrl))) }
                                    showOAuthWebView = false
                                }
                            )
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp).clickable { showOAuthWebView = false }
                            )
                        }
                    }
                    AndroidView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = object : WebViewClient() {
                                    private fun intercept(url: String): Boolean {
                                        if (url.startsWith("http://localhost:53134") || url.startsWith("wippix://discord-auth")) {
                                            val tok = WippixDiscordAuth.extractTokenFromUrl(url)
                                            if (tok != null) {
                                                handleAccessToken(tok)
                                            } else {
                                                showOAuthWebView = false
                                                errorMsg = "Discord sign-in was cancelled."
                                            }
                                            return true
                                        }
                                        return false
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val u = request?.url?.toString().orEmpty()
                                        return intercept(u)
                                    }

                                    @Deprecated("Deprecated in Java")
                                    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                                        return intercept(url.orEmpty())
                                    }
                                }
                                loadUrl(authUrl)
                            }
                        }
                    )
                }
            }
        }
    }

    // Discord OAuth2 Client ID & Direct Token Verification Sheet
    if (showConfigSheet) {
        val prefs = remember { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
        var clientIdInput by remember { mutableStateOf(WippixDiscordAuth.getClientId(context)) }
        var guildIdInput by remember { mutableStateOf(prefs.getString("discord_target_guild_id", "").orEmpty()) }
        var directTokenInput by remember { mutableStateOf("") }

        Dialog(onDismissRequest = { showConfigSheet = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xF5131824))
                    .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(26.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Connect Wippix Desktop Discord", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFB8C4D9), modifier = Modifier.size(20.dp).clickable { showConfigSheet = false })
                }
                Text(
                    "Enter your Discord App Client ID (with OAuth2 Redirect http://localhost:53134/callback or wippix://discord-auth) to launch official Discord OAuth2 login and sync your Wippix Desktop role:",
                    color = Color(0xFFC5D0E6),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("DISCORD APPLICATION CLIENT ID", color = Color(0xFF8FA3C8), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x22FFFFFF))
                            .border(0.7.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 11.dp)
                    ) {
                        BasicTextField(
                            value = clientIdInput,
                            onValueChange = { clientIdInput = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                            cursorBrush = SolidColor(Color(0xFF5865F2)),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (clientIdInput.isEmpty()) Text("e.g. 1234567890123456789", color = Color(0x77FFFFFF), fontSize = 13.sp)
                                inner()
                            }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("WIPPIX DESKTOP SERVER ID (OPTIONAL · AUTO-DETECTS BY NAME)", color = Color(0xFF8FA3C8), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x22FFFFFF))
                            .border(0.7.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 11.dp)
                    ) {
                        BasicTextField(
                            value = guildIdInput,
                            onValueChange = { guildIdInput = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                            cursorBrush = SolidColor(Color(0xFF5865F2)),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (guildIdInput.isEmpty()) Text("Auto-matches 'Wippix Desktop'", color = Color(0x77FFFFFF), fontSize = 13.sp)
                                inner()
                            }
                        )
                    }
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (clientIdInput.isNotBlank()) Color(0xFF5865F2) else Color(0x445865F2))
                        .clickable(enabled = clientIdInput.isNotBlank()) {
                            WippixDiscordAuth.setClientId(context, clientIdInput, guildIdInput)
                            showConfigSheet = false
                            showOAuthWebView = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Save & Launch Discord OAuth2", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("OR VERIFY DIRECT OAUTH2 BEARER TOKEN", color = Color(0xFF8FA3C8), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x22FFFFFF))
                                .border(0.7.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            BasicTextField(
                                value = directTokenInput,
                                onValueChange = { directTokenInput = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                                cursorBrush = SolidColor(Color(0xFF34C759)),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    if (directTokenInput.isEmpty()) Text("Paste OAuth2 access_token", color = Color(0x77FFFFFF), fontSize = 12.sp)
                                    inner()
                                }
                            )
                        }
                        Box(
                            Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (directTokenInput.isNotBlank()) Color(0xFF34C759) else Color(0x3334C759))
                                .clickable(enabled = directTokenInput.isNotBlank()) {
                                    if (guildIdInput.isNotBlank()) {
                                        WippixDiscordAuth.setClientId(context, clientIdInput, guildIdInput)
                                    }
                                    handleAccessToken(directTokenInput)
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Verify", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
