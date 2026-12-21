package com.wippix.launcher

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

internal data class WippixConnectMessage(
    val id: String,
    val from: String, // "phone" or "desktop"
    val device: String,
    val text: String,
    val kind: String = "chat", // "chat" | "ping"
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Wippix Connect: Zero-config bidirectional messaging & ping bridge between
 * Wippix Launcher (Android) and Wippix Desktop (PC) using a shared 6-char pairing code.
 */
internal object WippixConnectManager {
    private const val PREFS = "wippix_settings"
    private const val KEY_CODE = "wippix_connect_code"
    private const val KEY_DEVICE_ID = "wippix_connect_device_id"
    private const val KEY_MESSAGES = "wippix_connect_messages"
    private const val KEY_LAST_TS = "wippix_connect_last_ts"

    private val _messages = MutableStateFlow<List<WippixConnectMessage>>(emptyList())
    val messages: StateFlow<List<WippixConnectMessage>> = _messages.asStateFlow()

    private val _status = MutableStateFlow("Ready to pair")
    val status: StateFlow<String> = _status.asStateFlow()

    fun getOrCreateCode(context: Context): String {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = sp.getString(KEY_CODE, "").orEmpty().trim()
        if (existing.isNotBlank()) return existing
        val num = Random.nextInt(1000, 9999)
        val code = "WIP-$num"
        sp.edit().putString(KEY_CODE, code).apply()
        return code
    }

    fun setCode(context: Context, rawCode: String): String {
        val cleaned = rawCode.uppercase(Locale.US).replace(Regex("[^A-Z0-9-]"), "").take(12)
        val finalCode = cleaned.ifBlank { getOrCreateCode(context) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_CODE, finalCode)
            .putLong(KEY_LAST_TS, 0L)
            .apply()
        _status.value = "Paired room $finalCode"
        return finalCode
    }

    private fun getDeviceId(context: Context): String {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return sp.getString(KEY_DEVICE_ID, null) ?: UUID.randomUUID().toString().take(12).also {
            sp.edit().putString(KEY_DEVICE_ID, it).apply()
        }
    }

    private fun topicForCode(code: String): String {
        val norm = code.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
        return "wippix-bridge-${norm.ifBlank { "default" }}"
    }

    fun loadSavedMessages(context: Context) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_MESSAGES, "[]").orEmpty()
        val parsed = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                WippixConnectMessage(
                    id = o.optString("id"),
                    from = o.optString("from", "desktop"),
                    device = o.optString("device", "Wippix"),
                    text = o.optString("text"),
                    kind = o.optString("kind", "chat"),
                    timestamp = o.optLong("ts", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
        _messages.value = parsed
    }

    private fun persistMessages(context: Context, list: List<WippixConnectMessage>) {
        val bounded = list.takeLast(60)
        val arr = JSONArray()
        bounded.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("from", m.from)
                    .put("device", m.device)
                    .put("text", m.text)
                    .put("kind", m.kind)
                    .put("ts", m.timestamp)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MESSAGES, arr.toString()).apply()
        _messages.value = bounded
    }

    suspend fun sendMessage(context: Context, text: String, kind: String = "chat"): Boolean {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return false
        val code = getOrCreateCode(context)
        val deviceId = getDeviceId(context)
        val msg = WippixConnectMessage(
            id = UUID.randomUUID().toString().take(12),
            from = "phone",
            device = "Wippix Phone",
            text = trimmed,
            kind = kind,
            timestamp = System.currentTimeMillis()
        )
        persistMessages(context, _messages.value + msg)

        return withContext(Dispatchers.IO) {
            runCatching {
                val url = URL("https://ntfy.sh/${topicForCode(code)}")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8000
                    readTimeout = 8000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                val payload = JSONObject()
                    .put("id", msg.id)
                    .put("senderId", deviceId)
                    .put("from", "phone")
                    .put("device", "Wippix Phone")
                    .put("text", msg.text)
                    .put("kind", msg.kind)
                    .put("ts", msg.timestamp)
                    .toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val ok = conn.responseCode in 200..299
                conn.disconnect()
                _status.value = if (ok) "Connected · $code" else "Offline (saved locally)"
                ok
            }.getOrElse {
                _status.value = "Offline (saved locally)"
                false
            }
        }
    }

    suspend fun pollOnce(context: Context): List<WippixConnectMessage> = withContext(Dispatchers.IO) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val code = getOrCreateCode(context)
        val myDeviceId = getDeviceId(context)
        val lastSec = sp.getLong(KEY_LAST_TS, 0L)
        val sinceParam = if (lastSec > 0L) (lastSec + 1L).toString() else "10m"
        val incoming = mutableListOf<WippixConnectMessage>()
        runCatching {
            val url = URL("https://ntfy.sh/${topicForCode(code)}/json?poll=1&since=$sinceParam")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 7000
            }
            if (conn.responseCode in 200..299) {
                var maxSec = lastSec
                val existingIds = _messages.value.mapTo(HashSet()) { it.id }
                BufferedReader(InputStreamReader(conn.inputStream)).use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        val outer = runCatching { JSONObject(line) }.getOrNull()
                        if (outer != null && outer.optString("event") == "message") {
                            val timeSec = outer.optLong("time", 0L)
                            if (timeSec > maxSec) maxSec = timeSec
                            val innerRaw = outer.optString("message")
                            val inner = runCatching { JSONObject(innerRaw) }.getOrNull()
                            if (inner != null) {
                                val senderId = inner.optString("senderId")
                                val msgId = inner.optString("id").ifBlank { outer.optString("id") }
                                if (senderId != myDeviceId && msgId !in existingIds) {
                                    existingIds.add(msgId)
                                    incoming += WippixConnectMessage(
                                        id = msgId,
                                        from = inner.optString("from", "desktop"),
                                        device = inner.optString("device", "Wippix Desktop"),
                                        text = inner.optString("text"),
                                        kind = inner.optString("kind", "chat"),
                                        timestamp = inner.optLong("ts", System.currentTimeMillis())
                                    )
                                }
                            }
                        }
                        line = reader.readLine()
                    }
                }
                if (maxSec > lastSec) {
                    sp.edit().putLong(KEY_LAST_TS, maxSec).apply()
                }
                if (incoming.isNotEmpty()) {
                    persistMessages(context, _messages.value + incoming)
                }
                _status.value = "Connected · $code"
            }
            conn.disconnect()
        }
        incoming
    }
}

@Composable
internal fun WippixConnectScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val messages by WippixConnectManager.messages.collectAsState()
    val status by WippixConnectManager.status.collectAsState()

    var activeCode by remember { mutableStateOf(WippixConnectManager.getOrCreateCode(context)) }
    var pairInput by remember { mutableStateOf(activeCode) }
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        WippixConnectManager.loadSavedMessages(context)
        while (true) {
            WippixConnectManager.pollOnce(context)
            delay(3000L)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }

    val connectWp = LocalWippixWallpaper.current
    val frostedConnectWp = remember(connectWp) {
        LiquidGlassBackdropStore.peekCached(connectWp)?.frostedBitmap?.asImageBitmap()
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A1224), Color(0xFF101C36), Color(0xFF070C18))
                )
            )
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        if (frostedConnectWp != null) {
            androidx.compose.foundation.Image(
                bitmap = frostedConnectWp,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
            Box(Modifier.fillMaxSize().background(Color(0x78070C16)))
        } else if (connectWp != null) {
            androidx.compose.foundation.Image(
                bitmap = connectWp,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
            Box(Modifier.fillMaxSize().background(Color(0xAA070C16)))
        }
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LiquidGlassPanel(
                    modifier = Modifier
                        .size(38.dp)
                        .clickable {
                            WippixHaptics.tap(view)
                            onBack()
                        },
                    shape = CircleShape,
                    dockStyle = true,
                    cornerRadiusDp = 19f
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.ChevronLeft, "Back", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Wippix Connect", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(status, color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
                LiquidGlassPanel(
                    modifier = Modifier
                        .size(38.dp)
                        .clickable {
                            WippixHaptics.confirm(view)
                            scope.launch {
                                WippixConnectManager.sendMessage(context, "🔔 Ping from Wippix Phone!", kind = "ping")
                            }
                        },
                    shape = CircleShape,
                    dockStyle = true,
                    cornerRadiusDp = 19f
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.NotificationsActive, "Ping PC", tint = Color(0xFFFFD166), modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Pairing Code Card
            LiquidGlassPanel(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                dockStyle = true,
                cornerRadiusDp = 24f,
                frostStrength = 0.24f
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Computer, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(18.dp))
                            Text("Pair with Wippix Desktop", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(Color(0x28FFFFFF))
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Wippix Code", activeCode))
                                    Toast.makeText(context, "Copied $activeCode", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, null, tint = Color.White, modifier = Modifier.size(12.dp))
                            Text(activeCode, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x24FFFFFF))
                                .border(0.8.dp, Color(0x38FFFFFF), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = pairInput,
                                onValueChange = { pairInput = it.uppercase(Locale.US) },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                                cursorBrush = SolidColor(Color(0xFF38BDF8)),
                                decorationBox = { inner ->
                                    if (pairInput.isEmpty()) Text("Enter Desktop code (e.g. WIP-4829)", color = Color(0x99FFFFFF), fontSize = 13.sp)
                                    inner()
                                }
                            )
                        }
                        Box(
                            Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0A84FF))
                                .clickable {
                                    WippixHaptics.confirm(view)
                                    activeCode = WippixConnectManager.setCode(context, pairInput)
                                    pairInput = activeCode
                                    scope.launch { WippixConnectManager.pollOnce(context) }
                                }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.Link, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Text("Pair", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Quick Phone -> Desktop Actions: Send Clipboard & Live Battery Status
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x28FFFFFF))
                        .border(0.8.dp, Color(0x40FFFFFF), RoundedCornerShape(14.dp))
                        .clickable {
                            WippixHaptics.tap(view)
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                            if (clipText.isBlank()) {
                                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                            } else {
                                scope.launch {
                                    WippixConnectManager.sendMessage(context, "📋 Clipboard: $clipText", kind = "clipboard")
                                }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("📋 Send Clipboard", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x2834C759))
                        .border(0.8.dp, Color(0x5034C759), RoundedCornerShape(14.dp))
                        .clickable {
                            WippixHaptics.tap(view)
                            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
                            val pct = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: -1
                            val chg = bm?.isCharging == true
                            val statusText = if (pct >= 0) {
                                "🔋 Phone Battery: $pct%${if (chg) " (Charging ⚡)" else ""}"
                            } else {
                                "📱 Wippix Phone online"
                            }
                            scope.launch {
                                WippixConnectManager.sendMessage(context, statusText, kind = "status")
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🔋 Send Battery", color = Color(0xFFB8F7C8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Auto-Continuity toggle (mirror phone notifications / now playing to Wippix Desktop)
            val connectPrefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
            var autoMirror by remember { mutableStateOf(connectPrefs.getBoolean("connect_auto_mirror", false)) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (autoMirror) Color(0x280A84FF) else Color(0x1CFFFFFF))
                    .border(0.8.dp, if (autoMirror) Color(0x660A84FF) else Color(0x30FFFFFF), RoundedCornerShape(14.dp))
                    .clickable {
                        WippixHaptics.tick(view)
                        autoMirror = !autoMirror
                        connectPrefs.edit().putBoolean("connect_auto_mirror", autoMirror).apply()
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (autoMirror) "✨ Auto-Continuity: ON (mirroring to Desktop)" else "✨ Auto-Continuity: OFF (tap to enable)",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Messages Stream
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        LiquidGlassPanel(
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                            shape = RoundedCornerShape(22.dp),
                            dockStyle = true,
                            cornerRadiusDp = 22f
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Smartphone, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(26.dp))
                                    Icon(Icons.Default.Link, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                                    Icon(Icons.Default.Computer, null, tint = Color(0xFFA5B4FC), modifier = Modifier.size(26.dp))
                                }
                                Text("Phone ↔ Desktop Messaging", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Enter code $activeCode in Wippix Desktop → Wippix Connect to send messages, links, and pings between your phone and PC.",
                                    color = Color(0xCCFFFFFF),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        val fromPhone = msg.from == "phone"
                        val timeStr = remember(msg.timestamp) {
                            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (fromPhone) Arrangement.End else Arrangement.Start
                        ) {
                            Box(
                                Modifier
                                    .widthIn(max = 275.dp)
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = 20.dp,
                                            topEnd = 20.dp,
                                            bottomStart = if (fromPhone) 20.dp else 6.dp,
                                            bottomEnd = if (fromPhone) 6.dp else 20.dp
                                        )
                                    )
                                    .background(
                                        if (fromPhone) Brush.linearGradient(listOf(Color(0xFF0A84FF), Color(0xFF0066DD)))
                                        else Brush.linearGradient(listOf(Color(0x52FFFFFF), Color(0x2AFFFFFF)))
                                    )
                                    .border(
                                        0.8.dp,
                                        if (fromPhone) Color(0x66FFFFFF) else Color(0x44FFFFFF),
                                        RoundedCornerShape(
                                            topStart = 20.dp,
                                            topEnd = 20.dp,
                                            bottomStart = if (fromPhone) 20.dp else 6.dp,
                                            bottomEnd = if (fromPhone) 6.dp else 20.dp
                                        )
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        "${msg.device} · $timeStr",
                                        color = Color(0xBBFFFFFF),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        msg.text,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        lineHeight = 19.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Liquid Glass Message Input Bar
            LiquidGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape,
                dockStyle = true,
                cornerRadiusDp = 24f,
                frostStrength = 0.22f
            ) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(Color(0xFF38BDF8)),
                        decorationBox = { inner ->
                            if (draft.isEmpty()) Text("Message Wippix Desktop…", color = Color(0xAAFFFFFF), fontSize = 14.sp)
                            inner()
                        }
                    )
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (draft.isNotBlank()) Color(0xFF0A84FF) else Color(0x2EFFFFFF))
                            .clickable(enabled = draft.isNotBlank()) {
                                val textToSend = draft
                                draft = ""
                                WippixHaptics.tap(view)
                                scope.launch { WippixConnectManager.sendMessage(context, textToSend) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Send, "Send", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
    }
}
