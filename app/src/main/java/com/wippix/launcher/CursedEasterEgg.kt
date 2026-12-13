package com.wippix.launcher

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private object CursedRetroSound {
    private const val SAMPLE_RATE = 16000

    fun playBlock(pitchHz: Double, noiseMix: Double = 0.35, durationMs: Int = 95) {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val pcm = ShortArray(count)
        val rng = Random(System.nanoTime())
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 28.0)
            val square = if (sin(2.0 * PI * pitchHz * t) >= 0) 1.0 else -1.0
            val noise = rng.nextDouble(-1.0, 1.0)
            val sample = (square * (1.0 - noiseMix) + noise * noiseMix) * env * 11000.0
            pcm[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 30L)
            track.stop()
            track.release()
        }
    }
}

/**
 * Secret Easter Egg: Wippix OS 0.0.0 (Cursed Edition) with pre-installed playable Minecraft 0.0.0!
 * Unlocked by tapping Version 7 times in Settings -> Software Update, or typing "0.0.0" / "cursed" in Wippix AI.
 */
@Composable
internal fun WippixCursedZeroZeroZeroOverlay(
    currentVersion: String,
    onExit: () -> Unit
) {
    var insideMinecraft by remember { mutableStateOf(false) }

    AnimatedContent(
        targetState = insideMinecraft,
        transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(120)) },
        label = "cursed-000-mode"
    ) { playingMc ->
        if (playingMc) {
            CursedMinecraft000Game(
                onQuitToCursedHome = { insideMinecraft = false },
                onEscapeToModern = onExit
            )
        } else {
            CursedWippix000Home(
                currentVersion = currentVersion,
                onOpenMinecraft = { insideMinecraft = true },
                onEscapeToModern = onExit
            )
        }
    }
}

@Composable
private fun CursedWippix000Home(
    currentVersion: String,
    onOpenMinecraft: () -> Unit,
    onEscapeToModern: () -> Unit
) {
    val view = LocalView.current
    var cursedTicks by remember { mutableIntStateOf(59) }
    var cursedToast by remember { mutableStateOf("BOOTING FORBIDDEN BUILD 0.0.0...") }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            cursedTicks = if (cursedTicks <= 0) 59 else cursedTicks - 1
        }
    }

    val infinite = rememberInfiniteTransition(label = "cursed-glitch")
    val glitchShift by infinite.animateFloat(
        initialValue = -2.5f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(tween(140, easing = LinearEasing), RepeatMode.Reverse),
        label = "cursed-shift"
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A140A), Color(0xFF150814), Color(0xFF050505))
                )
            )
    ) {
        // Retro CRT scanlines + glitch stripes
        Canvas(Modifier.fillMaxSize()) {
            var y = 0f
            while (y < size.height) {
                drawLine(Color(0x2400FF41), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
                y += 7f
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Cursed Status Bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "00:00:${cursedTicks.toString().padStart(2, '0')}",
                        color = Color(0xFF00FF41),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "WIPPIX 0.0.0 · CURSED",
                        color = Color(0xFFFF3B30),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.graphicsLayer { translationX = glitchShift }
                    )
                    Text(
                        "-4% ▓",
                        color = Color(0xFFFFD60A),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }

                // Spooky warning banner
                Box(
                    Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, Color(0xAAFF3B30), RoundedCornerShape(4.dp))
                        .background(Color(0x66220000))
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(
                        "⚠ PROTOTYPE BUILD 0.0.0 (DO NOT DISTRIBUTE)\n$cursedToast",
                        color = Color(0xFFFFB4AB),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            // Cursed Home Screen App Grid featuring pre-installed Minecraft 0.0.0!
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    // Pre-installed Minecraft 0.0.0 (Playable!)
                    CursedHomeIcon(
                        label = "Minecraft\n0.0.0",
                        tiltDeg = -3.5f,
                        onClick = {
                            WippixHaptics.confirm(view)
                            onOpenMinecraft()
                        }
                    ) {
                        GrassBlockPixelIcon(Modifier.size(58.dp))
                    }

                    CursedHomeIcon(
                        label = "Liquid\nGlass.exe",
                        tiltDeg = 4.5f,
                        onClick = {
                            WippixHaptics.reject(view)
                            cursedToast = "ERROR: Liquid Glass hasn't been invented yet in 0.0.0!"
                        }
                    ) {
                        Box(
                            Modifier
                                .size(58.dp)
                                .background(Color(0xFF1F2937))
                                .border(2.dp, Color(0xFF00FF41)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("404", color = Color(0xFF00FF41), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        }
                    }

                    CursedHomeIcon(
                        label = "Not A\nVirus",
                        tiltDeg = -5f,
                        onClick = {
                            WippixHaptics.reject(view)
                            cursedToast = "Relax, it's just Herobrine checking your FPS."
                        }
                    ) {
                        Box(
                            Modifier
                                .size(58.dp)
                                .background(Color(0xFF3B0764))
                                .border(2.dp, Color(0xFFFF00FF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("👁 👁", color = Color.White, fontSize = 16.sp)
                        }
                    }
                }

                // Big blinking launch prompt for Minecraft 0.0.0
                Box(
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF2E7D32))
                        .border(2.dp, Color(0xFFA5D6A7), RoundedCornerShape(4.dp))
                        .clickable {
                            WippixHaptics.confirm(view)
                            onOpenMinecraft()
                        }
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Text(
                        "▶ PLAY PRE-INSTALLED MINECRAFT 0.0.0",
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Cursed Dock + 1-tap Escape back to Modern Wippix
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(Color(0x99111111))
                        .border(1.5.dp, Color(0x8800FF41))
                        .clickable {
                            WippixHaptics.confirm(view)
                            onEscapeToModern()
                        }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "⟵ ESCAPE TIME MACHINE BACK TO WIPPIX $currentVersion",
                        color = Color(0xFF00FF41),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun CursedHomeIcon(
    label: String,
    tiltDeg: Float,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .width(82.dp)
            .graphicsLayer { rotationZ = tiltDeg }
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon()
        Text(
            label,
            color = Color(0xFFE2E8F0),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun GrassBlockPixelIcon(modifier: Modifier = Modifier) {
    Canvas(modifier.border(2.dp, Color(0xFF1B1B1B))) {
        val w = size.width
        val h = size.height
        // Dirt base
        drawRect(Color(0xFF79553A), Offset.Zero, Size(w, h))
        // Pixel dirt speckles
        val cell = w / 8f
        val dirtDark = Color(0xFF5D402B)
        val grassTop = Color(0xFF4CAF50)
        val grassEdge = Color(0xFF388E3C)
        for (gx in 0 until 8) {
            val drop = if (gx % 2 == 0) 3 else 2
            drawRect(grassTop, Offset(gx * cell, 0f), Size(cell + 1f, cell * 2f))
            drawRect(grassEdge, Offset(gx * cell, cell * 2f), Size(cell + 1f, cell * (drop - 1)))
            drawRect(dirtDark, Offset(gx * cell, cell * (4 + (gx % 3))), Size(cell, cell))
        }
    }
}

/**
 * Playable Cursed Minecraft 0.0.0 (Pre-Classic Cave Game) built right into Wippix!
 * Tap empty sky to place blocks, tap blocks to break them, place TNT to detonate craters!
 */
@Composable
private fun CursedMinecraft000Game(
    onQuitToCursedHome: () -> Unit,
    onEscapeToModern: () -> Unit
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val cols = 10
    val rows = 14
    // 0=Air, 1=Grass, 2=Dirt, 3=Stone, 4=Wood Planks, 5=Diamond, 6=Cursed TNT
    val grid = remember {
        mutableStateListOf<Int>().apply {
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val block = when {
                        r == 8 -> 1 // Grass surface
                        r in 9..10 -> 2 // Dirt
                        r >= 11 -> if ((r == 12 && (c == 2 || c == 7))) 5 else 3 // Stone + Diamond
                        else -> 0 // Sky
                    }
                    add(block)
                }
            }
        }
    }

    var selectedBlock by remember { mutableIntStateOf(1) }
    var statusMsg by remember { mutableStateOf("Tap sky to PLACE · Tap block to MINE") }
    var shakeFrames by remember { mutableIntStateOf(0) }

    LaunchedEffect(shakeFrames) {
        if (shakeFrames > 0) {
            delay(50L)
            shakeFrames--
        }
    }

    val blockNames = remember { listOf("Air", "Grass", "Dirt", "Stone", "Planks", "Diamond", "TNT") }
    val blockColors = remember {
        listOf(
            Color.Transparent,
            Color(0xFF4CAF50),
            Color(0xFF79553A),
            Color(0xFF787C82),
            Color(0xFFB8864B),
            Color(0xFF38BDF8),
            Color(0xFFEF4444)
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF111111))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Retro Unregistered HyperCam 2 / Minecraft 0.0.0 HUD
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF1A1A1A))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Minecraft 0.0.0 (Cursed)",
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    statusMsg,
                    color = Color(0xFF86EFAC),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "0.0.0",
                    color = Color(0xFFFFD60A),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .border(1.dp, Color(0xFFFFD60A))
                        .clickable(onClick = onQuitToCursedHome)
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                )
                Text(
                    "EXIT",
                    color = Color(0xFFFF453A),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(1.dp, Color(0xFFFF453A))
                        .clickable(onClick = onEscapeToModern)
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
        }

        // Playable Pixel World Canvas
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer {
                    if (shakeFrames > 0) {
                        translationX = (if (shakeFrames % 2 == 0) 9f else -9f)
                        translationY = (if (shakeFrames % 3 == 0) 6f else -6f)
                    }
                }
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(selectedBlock) {
                        detectTapGestures { offset ->
                            val cellW = size.width.toFloat() / cols
                            val cellH = size.height.toFloat() / rows
                            val c = (offset.x / cellW).toInt().coerceIn(0, cols - 1)
                            val r = (offset.y / cellH).toInt().coerceIn(0, rows - 1)
                            val idx = r * cols + c
                            val current = grid[idx]
                            if (current == 0) {
                                // Place block
                                if (selectedBlock == 6) {
                                    // Cursed TNT explodes immediately into a 3x3 crater!
                                    WippixHaptics.longPress(view)
                                    shakeFrames = 8
                                    for (dr in -1..1) {
                                        for (dc in -1..1) {
                                            val nr = r + dr
                                            val nc = c + dc
                                            if (nr in 0 until rows && nc in 0 until cols) {
                                                grid[nr * cols + nc] = 0
                                            }
                                        }
                                    }
                                    statusMsg = "BOOM!! Herobrine watched that..."
                                    scope.launch(Dispatchers.Default) {
                                        CursedRetroSound.playBlock(95.0, noiseMix = 0.85, durationMs = 220)
                                    }
                                } else {
                                    grid[idx] = selectedBlock
                                    WippixHaptics.tick(view)
                                    statusMsg = "Placed ${blockNames[selectedBlock]}"
                                    scope.launch(Dispatchers.Default) {
                                        CursedRetroSound.playBlock(260.0 + selectedBlock * 45.0, noiseMix = 0.25)
                                    }
                                }
                            } else {
                                // Break block
                                grid[idx] = 0
                                WippixHaptics.tap(view)
                                statusMsg = if (current == 5) "Found CURSED DIAMOND!" else "Mined ${blockNames[current]}"
                                scope.launch(Dispatchers.Default) {
                                    CursedRetroSound.playBlock(170.0, noiseMix = 0.55)
                                }
                            }
                        }
                    }
            ) {
                val cellW = size.width / cols
                val cellH = size.height / rows

                // Cursed nostalgic foggy sky
                drawRect(
                    Brush.verticalGradient(listOf(Color(0xFF4F88D6), Color(0xFF8CC5FF), Color(0xFFCDE7FF))),
                    Offset.Zero,
                    size
                )
                // Pixel sun
                drawRect(Color(0xFFFFF59D), Offset(size.width * 0.74f, size.height * 0.06f), Size(cellW * 1.4f, cellW * 1.4f))

                // Draw blocks
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val b = grid[r * cols + c]
                        if (b == 0) continue
                        val x = c * cellW
                        val y = r * cellH
                        when (b) {
                            1 -> { // Grass block
                                drawRect(Color(0xFF79553A), Offset(x, y), Size(cellW, cellH))
                                drawRect(Color(0xFF4CAF50), Offset(x, y), Size(cellW, cellH * 0.34f))
                            }
                            2 -> drawRect(Color(0xFF79553A), Offset(x, y), Size(cellW, cellH))
                            3 -> drawRect(Color(0xFF787C82), Offset(x, y), Size(cellW, cellH))
                            4 -> { // Planks
                                drawRect(Color(0xFFB8864B), Offset(x, y), Size(cellW, cellH))
                                drawLine(Color(0xFF7A5328), Offset(x, y + cellH * 0.5f), Offset(x + cellW, y + cellH * 0.5f), 2f)
                            }
                            5 -> { // Diamond ore
                                drawRect(Color(0xFF787C82), Offset(x, y), Size(cellW, cellH))
                                drawRect(Color(0xFF38BDF8), Offset(x + cellW * 0.22f, y + cellH * 0.22f), Size(cellW * 0.25f, cellH * 0.25f))
                                drawRect(Color(0xFF7DD3FC), Offset(x + cellW * 0.55f, y + cellH * 0.52f), Size(cellW * 0.26f, cellH * 0.24f))
                            }
                            6 -> { // TNT
                                drawRect(Color(0xFFDC2626), Offset(x, y), Size(cellW, cellH))
                                drawRect(Color(0xFFF8FAFC), Offset(x, y + cellH * 0.32f), Size(cellW, cellH * 0.36f))
                            }
                        }
                        // Crisp pixel block outline
                        drawLine(Color(0x44000000), Offset(x, y), Offset(x + cellW, y), 1.5f)
                        drawLine(Color(0x44000000), Offset(x, y), Offset(x, y + cellH), 1.5f)
                    }
                }
            }
        }

        // Classic Minecraft Hotbar
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF262626))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            for (blockId in 1..6) {
                val active = selectedBlock == blockId
                Column(
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (active) Color(0xFF475569) else Color(0xFF1F2937))
                        .border(if (active) 2.5.dp else 1.dp, if (active) Color.White else Color(0xFF52525B), RoundedCornerShape(4.dp))
                        .clickable {
                            selectedBlock = blockId
                            WippixHaptics.tick(view)
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .background(blockColors[blockId])
                            .border(1.dp, Color(0x88000000))
                    )
                    Text(
                        blockNames[blockId],
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp
                    )
                }
            }
        }
    }
}
