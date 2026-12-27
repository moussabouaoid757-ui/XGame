package com.xgame

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas as ComposeCanvas
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.provider.Settings
import android.os.Bundle
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private val Background = Color(0xFF060713)
private val Panel = Color(0xFF11162B)
private val PanelLight = Color(0xFF202A48)
private val Accent = Color(0xFF62E8FF)
private val Muted = Color(0xFFA8B4D6)
private val Success = Color(0xFF68F5C4)
private val Violet = Color(0xFF8A63FF)
private val Magenta = Color(0xFFFF4FCB)

data class DeviceMetrics(
    val totalRamMb: Long, val availableRamMb: Long, val ramPercent: Float,
    val batteryTemp: String, val batteryLevel: String, val device: String,
    val android: String, val chipset: String, val abi: String
)
data class InstalledApp(
    val label: String,
    val packageName: String,
    val isGame: Boolean
)
private enum class XGamePage { HOME, PERFORMANCE, LIBRARY, APP_SETTINGS }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Background, surface = Panel, primary = Accent,
                    onBackground = Color.White, onSurface = Color.White
                )
            ) { XGameRoot(this) }
        }
    }

    /** Opens Android's own App Info page; the user controls all system changes. */
    fun openSystemAppSettings(packageName: String) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
        runCatching { startActivity(intent) }
    }
}

@Composable
private fun XGameRoot(activity: MainActivity) {
    var splashVisible by remember { mutableStateOf(true) }
    var page by remember { mutableStateOf(XGamePage.HOME) }
    var selectedGame by remember { mutableStateOf<InstalledApp?>(null) }

    LaunchedEffect(Unit) {
        StartupChime.play()
        delay(1900)
        splashVisible = false
    }
    if (splashVisible) { XGameSplash(); return }

    when (page) {
        XGamePage.HOME -> XGameHome(
            activity = activity,
            onPerformance = { page = XGamePage.PERFORMANCE },
            onLibrary = { page = XGamePage.LIBRARY },
            onAppSettings = { game -> selectedGame = game; page = XGamePage.APP_SETTINGS }
        )
        XGamePage.PERFORMANCE -> PerformanceScreen { page = XGamePage.HOME }
        XGamePage.LIBRARY -> GameLibraryScreen(
            onBack = { page = XGamePage.HOME },
            onAppSettings = { game -> selectedGame = game; page = XGamePage.APP_SETTINGS }
        )
        XGamePage.APP_SETTINGS -> selectedGame?.let { game ->
            SystemAppSettingsScreen(activity, game) { page = XGamePage.LIBRARY }
        } ?: run { page = XGamePage.LIBRARY }
    }
}

@Composable
private fun XarenaLogo(size: Dp = 76.dp) {
    val transition = rememberInfiniteTransition(label = "xarena-3d")
    val tilt by transition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "tilt"
    )
    val glow by transition.animateFloat(
        initialValue = 0.30f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "glow"
    )
    Box(Modifier.size(size).scale(1.0f), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    rotationY = tilt
                    rotationX = -tilt * 0.30f
                    rotationZ = tilt * 0.12f
                    cameraDistance = 18f * density
                }
                .background(
                    Brush.linearGradient(listOf(Color(0xFF47D9FF), Color(0xFF176BBD), Color(0xFF10213F))),
                    RoundedCornerShape(23.dp)
                )
                .border(2.dp, Accent.copy(alpha = glow), RoundedCornerShape(23.dp))
                .padding(5.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.fillMaxSize()
                    .background(
                        Brush.radialGradient(listOf(Color(0xFF244E7D), Color(0xFF101B32))),
                        RoundedCornerShape(19.dp)
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(19.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "X",
                    color = Color.White,
                    fontSize = (size.value * 0.60f).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-3).sp
                )
            }
        }
    }
}

@Composable
private fun OriginalXArenaLoader() {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.Asset("xarena/original_loader.json")
    )
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = Int.MAX_VALUE
    )

    if (composition != null) {
        LottieAnimation(
            composition = composition,
            progress = { progress },
            modifier = Modifier.size(76.dp)
        )
    } else {
        LinearProgressIndicator(
            modifier = Modifier.width(124.dp).height(3.dp),
            color = Accent,
            trackColor = PanelLight
        )
    }
}

@Composable
private fun XGameSplash() {
    Surface(Modifier.fillMaxSize(), color = Background) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(
                    listOf(Color(0xFF193A5E), Color(0xFF0A1221), Background)
                )
            ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                XarenaLogo(150.dp)
                Spacer(Modifier.height(20.dp))
                Text("XARENA", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                Spacer(Modifier.height(6.dp))
                Text("YOUR GAMES. YOUR ARENA.", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.height(25.dp))
                OriginalXArenaLoader()
            }
        }
    }
}

private object StartupChime {
    fun play() {
        Thread {
            runCatching {
                val sampleRate = 24000
                val duration = 2.25
                val count = (sampleRate * duration).toInt()
                val samples = ShortArray(count)
                val melody = doubleArrayOf(523.25, 659.25, 783.99, 1046.50, 783.99)
                val noteLength = 0.39

                for (i in 0 until count) {
                    val t = i.toDouble() / sampleRate
                    val noteIndex = (t / noteLength).toInt().coerceIn(0, melody.lastIndex)
                    val localT = t - noteIndex * noteLength
                    val noteAttack = (localT / 0.035).coerceIn(0.0, 1.0)
                    val noteRelease = exp(-2.8 * localT)
                    val note = sin(2.0 * PI * melody[noteIndex] * localT) * noteAttack * noteRelease

                    val padFade = (t / 0.18).coerceIn(0.0, 1.0) * exp(-0.38 * t)
                    val pad = (
                        sin(2.0 * PI * 130.81 * t) * 0.18 +
                        sin(2.0 * PI * 196.00 * t) * 0.15 +
                        sin(2.0 * PI * 261.63 * t) * 0.12 +
                        sin(2.0 * PI * 392.00 * t) * 0.08
                    ) * padFade

                    val shimmer = sin(2.0 * PI * (1180.0 + 190.0 * t) * t) *
                        exp(-2.7 * t) * 0.07
                    val bassPulse = sin(2.0 * PI * 65.41 * t) *
                        (0.5 + 0.5 * sin(2.0 * PI * 2.0 * t)) * exp(-0.85 * t) * 0.20
                    val master = (t / 0.04).coerceIn(0.0, 1.0) *
                        ((duration - t) / 0.22).coerceIn(0.0, 1.0)
                    val mixed = (note * 0.42 + pad + shimmer + bassPulse) * master
                    samples[i] = (mixed * 10500.0).toInt().coerceIn(-32768, 32767).toShort()
                }

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.setVolume(0.68f)
                track.play()
                Thread.sleep((duration * 1000).toLong() + 100)
                track.release()
            }
        }.start()
    }
}

@Composable
private fun XGameHome(
    activity: MainActivity,
    onPerformance: () -> Unit,
    onLibrary: () -> Unit,
    onAppSettings: (InstalledApp) -> Unit
) {
    val context = LocalContext.current
    var games by remember { mutableStateOf(loadLaunchableApps(context).filter { it.isGame }) }
    val pagerState = rememberPagerState(pageCount = { games.size })
    val scope = rememberCoroutineScope()
    val ambient = rememberInfiniteTransition(label = "arena-ambient")
    val backgroundPulse by ambient.animateFloat(
        initialValue = 0.22f, targetValue = 0.48f,
        animationSpec = infiniteRepeatable(tween(2600), RepeatMode.Reverse),
        label = "background-pulse"
    )
    LaunchedEffect(games.size) {
        if (games.isNotEmpty() && pagerState.currentPage >= games.size) pagerState.scrollToPage(0)
    }

    Surface(Modifier.fillMaxSize(), color = Background) {
        Box(Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFF050915), Color(0xFF10152C), Color(0xFF10102A), Color(0xFF061826)))
        )) {
            ComposeCanvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawCircle(Accent.copy(alpha = backgroundPulse * 0.17f), h * 0.83f, Offset(w * 0.78f, h * 0.50f))
                drawCircle(Violet.copy(alpha = backgroundPulse * 0.12f), h * 0.64f, Offset(w * 0.78f, h * 0.50f), style = Stroke(1.2.dp.toPx()))
                for (i in 0..12) {
                    val x = w * i / 12f
                    drawLine(Color.White.copy(alpha = 0.018f), Offset(x, 0f), Offset(x - h * 0.38f, h), 1.dp.toPx())
                }
                for (i in 0..5) {
                    drawCircle(Color.White.copy(alpha = 0.018f), h * (0.18f + i * 0.12f), Offset(w * 0.77f, h * 0.50f), style = Stroke(1.dp.toPx()))
                }
            }

            Row(Modifier.fillMaxSize().padding(13.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                Column(
                    Modifier.width(174.dp).fillMaxHeight()
                        .background(Color(0xCC0D1427), RoundedCornerShape(23.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(23.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        XarenaLogo(44.dp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("XARENA", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                            Text("GAMING HUB", color = Accent, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 1.1.sp)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text("مركز الألعاب", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    XGameRailAction("الرئيسية", "ساحة اللعب", "⌂", true) { }
                    XGameRailAction("مكتبة الألعاب", "كل الألعاب والتطبيقات", "▦", false, onLibrary)
                    XGameRailAction("الأداء", "معلومات الجهاز", "◈", false, onPerformance)
                    Spacer(Modifier.height(8.dp))
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF17243A))) {
                        Column(Modifier.padding(8.dp)) {
                            Text("ANDROID CONTROL", color = Accent, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                            Spacer(Modifier.height(4.dp))
                            Text("بموافقة النظام", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("بدون صلاحيات خاصة", color = Muted, fontSize = 8.sp)
                        }
                    }
                    Text("XGAME • \${BuildConfig.VERSION_NAME}", color = Muted, fontSize = 8.sp)
                }

                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("YOUR ARENA", color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                            Text("ميدان ألعابك", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("\${games.size} لعبة", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("على هذا الجهاز", color = Muted, fontSize = 8.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text("تحديث ↻", color = Accent,
                            modifier = Modifier.background(Panel, RoundedCornerShape(11.dp))
                                .clickable { games = loadLaunchableApps(context).filter { it.isGame } }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(Modifier.height(7.dp))
                    if (games.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth().background(Panel.copy(alpha = 0.85f), RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                XarenaLogo(76.dp)
                                Spacer(Modifier.height(10.dp))
                                Text("ساحتك جاهزة", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                                Text("لم نعثر على ألعاب مصنّفة. افتح المكتبة لإضافة ألعابك.", color = Muted, fontSize = 10.sp)
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = onLibrary, colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background)) {
                                    Text("فتح المكتبة", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f).fillMaxWidth(), pageSpacing = 12.dp) { page ->
                            val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            GameFocusCard(
                                app = games[page], context = context, pageNumber = page + 1, pageOffset = offset,
                                onLaunch = {
                                    context.packageManager.getLaunchIntentForPackage(games[page].packageName)?.let(context::startActivity)
                                },
                                onSystemSettings = { onAppSettings(games[page]) }
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Row(Modifier.fillMaxWidth().height(25.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Text("‹", color = Color.White, modifier = Modifier.clickable {
                                scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) }
                            }.padding(horizontal = 9.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            val startDot = (pagerState.currentPage - 4).coerceIn(0, (games.size - 9).coerceAtLeast(0))
                            repeat(games.size.coerceAtMost(9)) { index ->
                                val actualIndex = startDot + index
                                Box(Modifier.padding(horizontal = 3.dp).size(if (actualIndex == pagerState.currentPage) 17.dp else 6.dp)
                                    .background(if (actualIndex == pagerState.currentPage) Accent else PanelLight, CircleShape))
                            }
                            Text("›", color = Color.White, modifier = Modifier.clickable {
                                scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(games.lastIndex)) }
                            }.padding(horizontal = 9.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Text("\${pagerState.currentPage + 1} / \${games.size}", color = Muted, fontSize = 9.sp)
                            Spacer(Modifier.width(10.dp))
                            Text("اسحب للتنقل بين الألعاب", color = Muted, fontSize = 9.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun XGameRailAction(title: String, subtitle: String, symbol: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) Color(0xFF17344B) else Color.White.copy(alpha = 0.035f), RoundedCornerShape(14.dp))
            .border(1.dp, if (selected) Accent.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.035f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(symbol, color = if (selected) Accent else Muted, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Muted, fontSize = 7.sp, maxLines = 1)
        }
    }
}

@Composable
private fun GameFocusCard(
    app: InstalledApp, context: Context, pageNumber: Int, pageOffset: Float,
    onLaunch: () -> Unit, onSystemSettings: () -> Unit
) {
    val accent = remember(app.packageName) { gameAccent(app.packageName) }
    val distance = kotlin.math.abs(pageOffset).coerceIn(0f, 1f)
    Card(
        Modifier.fillMaxSize().graphicsLayer {
            val scale = 1f - (distance * 0.055f)
            scaleX = scale; scaleY = scale
            alpha = 1f - (distance * 0.28f)
            rotationY = pageOffset * -7f
            cameraDistance = 22f * density
        }.border(1.dp, accent.copy(alpha = 0.50f), RoundedCornerShape(25.dp)),
        shape = RoundedCornerShape(25.dp), colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                listOf(Color(0xFF101B31), accent.copy(alpha = 0.27f), Color(0xFF17132D), Color(0xFF080F1D))
            )))
            XGameCoverArt(accent, Modifier.fillMaxSize())
            ComposeCanvas(Modifier.fillMaxSize()) {
                drawCircle(accent.copy(alpha = 0.13f), size.height * 0.62f, Offset(size.width * 0.79f, size.height * 0.53f))
                drawCircle(Color.White.copy(alpha = 0.10f), size.height * 0.51f, Offset(size.width * 0.79f, size.height * 0.53f), style = Stroke(1.2.dp.toPx()))
            }
            Row(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1.2f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(accent, CircleShape))
                        Spacer(Modifier.width(7.dp))
                        Text("XARENA / GAME PROFILE", color = accent, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                        Spacer(Modifier.weight(1f))
                        MiniPill("GAME \${pageNumber.toString().padStart(2, '0')}")
                    }
                    Column {
                        Text("READY TO PLAY", color = accent, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(app.label, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black, maxLines = 2)
                        Spacer(Modifier.height(5.dp))
                        Text(app.packageName, color = Muted, fontSize = 8.sp, maxLines = 1)
                        Spacer(Modifier.height(13.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onLaunch, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Background),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 15.dp, vertical = 7.dp)) {
                                Text("▶ تشغيل اللعبة", fontSize = 10.sp, fontWeight = FontWeight.Black)
                            }
                            Button(onClick = onSystemSettings, colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.10f), contentColor = Color.White),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 7.dp)) {
                                Text("إعدادات Android", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Box(Modifier.weight(0.78f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text("X", modifier = Modifier.graphicsLayer {
                        alpha = 0.13f; rotationZ = -12f; scaleX = 3.1f; scaleY = 3.1f
                    }, color = accent, fontSize = 68.sp, fontWeight = FontWeight.Black)
                    Box(Modifier.size(144.dp).background(accent.copy(alpha = 0.12f), CircleShape)
                        .border(1.dp, accent.copy(alpha = 0.48f), CircleShape).padding(11.dp), contentAlignment = Alignment.Center) {
                        GameAppIcon(app, context, 122.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun XGameCoverArt(accent: Color, modifier: Modifier = Modifier) {
    ComposeCanvas(modifier) {
        val w = size.width
        val h = size.height
        for (i in 0..8) {
            val x = w * (0.42f + i * 0.075f)
            drawLine(accent.copy(alpha = 0.10f), Offset(x, 0f), Offset(x - h * 0.62f, h), 1.1.dp.toPx())
        }
        drawCircle(accent.copy(alpha = 0.10f), h * 0.70f, Offset(w * 0.79f, h * 0.52f), style = Stroke(1.5.dp.toPx()))
        drawCircle(accent.copy(alpha = 0.075f), h * 0.56f, Offset(w * 0.79f, h * 0.52f), style = Stroke(1.dp.toPx()))
        drawLine(Color.White.copy(alpha = 0.055f), Offset(0f, h * 0.83f), Offset(w, h * 0.20f), 1.dp.toPx())
    }
}

private fun gameAccent(packageName: String): Color {
    val palette = listOf(Color(0xFF56E0FF), Color(0xFFFF985E), Color(0xFF9B87FF), Color(0xFF56E7B4), Color(0xFFFF6EA8), Color(0xFFFFD166))
    return palette[Math.floorMod(packageName.hashCode(), palette.size)]
}

@Composable
private fun GameAppIcon(app: InstalledApp, context: Context, iconSize: Dp = 82.dp) {
    val iconBitmap = remember(app.packageName) {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(app.packageName)
            val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, 144, 144)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
    Box(
        Modifier.size(iconSize).background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(23.dp))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(23.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = app.label,
                modifier = Modifier.fillMaxSize().padding(8.dp),
                contentScale = ContentScale.Fit
            )
        } else {
            Text(app.label.take(1).uppercase(Locale.getDefault()), color = Accent, fontSize = 34.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun DashboardTile(title: String, subtitle: String, symbol: String, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier.height(140.dp).clickable(onClick = onClick), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.fillMaxSize().padding(15.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(symbol, color = Accent, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Column {
                Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }
    }
}

@Composable
private fun MiniPill(text: String) {
    Text(text, color = Color.White, fontSize = 10.sp, modifier = Modifier.background(Color.White.copy(alpha = 0.09f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp))
}



@Composable
private fun GameLibraryScreen(onBack: () -> Unit, onAppSettings: (InstalledApp) -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf(loadLaunchableApps(context)) }
    var gamesOnly by remember { mutableStateOf(true) }
    var search by remember { mutableStateOf("") }
    val filtered = apps.filter { app ->
        (!gamesOnly || app.isGame) &&
            (app.label.contains(search, true) || app.packageName.contains(search, true))
    }

    Surface(Modifier.fillMaxSize(), color = Background) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 18.dp)) {
            Text("XGAME / LIBRARY", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("مكتبة الألعاب", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            Text("${apps.count { it.isGame }} لعبة مصنفة • ${apps.size} تطبيق قابل للتشغيل", color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("ابحث عن لعبة أو تطبيق…", color = Muted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Accent, unfocusedBorderColor = PanelLight,
                    cursorColor = Accent
                )
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill("الألعاب", gamesOnly) { gamesOnly = true }
                FilterPill("كل التطبيقات", !gamesOnly) { gamesOnly = false }
                Spacer(Modifier.weight(1f))
                Text("تحديث ↻", color = Accent, modifier = Modifier.clickable { apps = loadLaunchableApps(context) }.padding(8.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(if (gamesOnly) "لا توجد ألعاب مصنّفة بعد. افتح «كل التطبيقات» وأضف ألعابك يدوياً." else "لم نجد تطبيقاً بهذا الاسم.", color = Muted, fontSize = 13.sp)
                }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(filtered, key = { it.packageName }) { app ->
                        Card(shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.fillMaxWidth().padding(13.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(app.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(app.packageName, color = Muted, fontSize = 9.sp)
                                    }
                                    Text(if (app.isGame) "لعبة" else "تطبيق", color = if (app.isGame) Accent else Muted, fontSize = 10.sp)
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SmallAction("تشغيل", Modifier.weight(1f)) {
                                        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let(context::startActivity)
                                    }
                                    SmallAction(if (app.isGame) "إزالة من الألعاب" else "＋ أضف للألعاب", Modifier.weight(1f)) {
                                        val newValue = !app.isGame
                                        context.getSharedPreferences("xgame_library", Context.MODE_PRIVATE).edit().putBoolean(app.packageName, newValue).apply()
                                        apps = apps.map { if (it.packageName == app.packageName) it.copy(isGame = newValue) else it }
                                    }
                                    SmallAction("إعدادات النظام", Modifier.weight(0.9f)) { onAppSettings(app) }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            BackButton(onBack)
        }
    }
}

@Composable
private fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(text, color = if (selected) Background else Color.White, modifier = Modifier.background(if (selected) Accent else Panel, RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 8.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun SmallAction(text: String, modifier: Modifier, onClick: () -> Unit) {
    Text(text, color = Accent, modifier = modifier.background(PanelLight, RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 7.dp, vertical = 9.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold)
}

private fun loadLaunchableApps(context: Context): List<InstalledApp> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val prefs = context.getSharedPreferences("xgame_library", Context.MODE_PRIVATE)
    return context.packageManager.queryIntentActivities(intent, 0).mapNotNull { info ->
        val appInfo = info.activityInfo?.applicationInfo ?: return@mapNotNull null
        val pkg = appInfo.packageName
        if (pkg == context.packageName) return@mapNotNull null
        val classifiedAsGame = appInfo.category == ApplicationInfo.CATEGORY_GAME
        val isGame = prefs.getBoolean(pkg, classifiedAsGame)
        InstalledApp(info.loadLabel(context.packageManager).toString(), pkg, isGame)
    }.distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale.getDefault()) }
}

@Composable
private fun SystemAppSettingsScreen(activity: MainActivity, game: InstalledApp, onBack: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = Background) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF080D1C), Color(0xFF11152C), Color(0xFF071A29))))) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameAppIcon(game, LocalContext.current, 64.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("ANDROID / APP CONTROL", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp)
                        Text(game.label, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                        Text(game.packageName, color = Muted, fontSize = 9.sp)
                    }
                    MiniPill("SYSTEM OWNED")
                }
                Card(Modifier.fillMaxWidth().border(1.dp, Accent.copy(alpha = 0.24f), RoundedCornerShape(22.dp)),
                    shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.padding(18.dp)) {
                        Text("التحكم من إعدادات Android", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("سيفتح XGame صفحة معلومات التطبيق الرسمية. من هناك يمكنك مراجعة الخيارات التي يتيحها هاتفك، مثل البطارية والإشعارات والأذونات. أي تغيير يتم بواسطتك داخل واجهة النظام.",
                            color = Color.White, fontSize = 12.sp, lineHeight = 19.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("ملاحظة: Android لا يمنح التطبيقات العادية صلاحية فرض وضع أداء المعالج أو تغيير إعدادات الألعاب العامة. لذلك لا يعرض XGame أزراراً توهمك بأن هذه الأوامر نُفذت.",
                            color = Muted, fontSize = 10.sp, lineHeight = 16.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { activity.openSystemAppSettings(game.packageName) }, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background)) {
                        Text("فتح إعدادات Android", fontWeight = FontWeight.Black)
                    }
                    Button(onClick = onBack, modifier = Modifier.weight(0.7f),
                        colors = ButtonDefaults.buttonColors(containerColor = PanelLight, contentColor = Color.White)) { Text("العودة") }
                }
            }
        }
    }
}

@Composable
private fun PerformanceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var metrics by remember { mutableStateOf(readDeviceMetrics(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            metrics = readDeviceMetrics(context)
            delay(5000)
        }
    }
    Surface(Modifier.fillMaxSize(), color = Background) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF080A1B), Color(0xFF14102D), Color(0xFF061B2A), Background)))) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    XarenaLogo(58.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("XARENA / DEVICE STATUS", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.8.sp)
                        Text("مركز مراقبة الجهاز", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                        Text("قراءات عامة يوفرها Android للتطبيقات العادية", color = Muted, fontSize = 10.sp)
                    }
                    MiniPill("STANDARD ANDROID API")
                }
                Spacer(Modifier.height(12.dp))
                XArenaOriginalAssets()
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        MetricCard("استخدام الذاكرة", "\${(metrics.ramPercent * 100).toInt()}%",
                            "\${metrics.totalRamMb - metrics.availableRamMb} MB مستخدمة من \${metrics.totalRamMb} MB")
                        LinearProgressIndicator(progress = { metrics.ramPercent },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 5.dp).height(6.dp), color = Accent, trackColor = PanelLight)
                        Spacer(Modifier.height(9.dp))
                        MetricCard("الذاكرة المتاحة", "\${metrics.availableRamMb} MB", "الذاكرة التي يعلن Android أنها متاحة")
                    }
                    Column(Modifier.weight(1f)) {
                        MetricCard("حرارة البطارية", metrics.batteryTemp, "من بث حالة البطارية الرسمي في Android")
                        MetricCard("مستوى البطارية", metrics.batteryLevel, "نسبة الشحن الحالية")
                        MetricCard("المعالج", metrics.chipset, "المعمارية: \${metrics.abi}")
                    }
                }
                Spacer(Modifier.height(10.dp))
                Card(Modifier.fillMaxWidth().border(1.dp, Accent.copy(alpha = 0.22f), RoundedCornerShape(19.dp)),
                    shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.padding(15.dp)) {
                        Text("معلومات الجهاز", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(5.dp))
                        Text(metrics.device, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(metrics.android, color = Muted, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF17172C))) {
                    Column(Modifier.padding(14.dp)) {
                        Text("حدود الصلاحيات الرسمية", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(5.dp))
                        Text("لا يملك التطبيق العادي وصولاً عاماً إلى حساسات حرارة CPU/GPU أو عدّاد FPS لكل لعبة، ولا يستطيع فرض وضع أداء النظام. لن نعرض قيماً تقديرية على أنها قياسات حقيقية.",
                            color = Muted, fontSize = 10.sp, lineHeight = 16.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                BackButton(onBack)
            }
        }
    }
}



private data class XArenaArtwork(val label: String, val bitmap: ImageBitmap)

@Composable
private fun XArenaOriginalAssets() {
    val context = LocalContext.current
    val artwork = remember {
        listOf(
            "ram_usage.png" to "RAM",
            "cpu_usage.png" to "CPU",
            "gpu_usage.png" to "GPU"
        ).mapNotNull { (fileName, label) ->
            runCatching {
                context.assets.open("xarena/$fileName").use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()?.let {
                        XArenaArtwork(label, it)
                    }
                }
            }.getOrNull()
        }
    }

    Card(
        Modifier.fillMaxWidth().border(1.dp, Accent.copy(alpha = 0.20f), RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("XArena ORIGINAL ARTWORK", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.3.sp)
                    Text("رسومات XArena الأصلية المدمجة", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                MiniPill("${artwork.size}/3")
            }
            Spacer(Modifier.height(8.dp))
            if (artwork.isEmpty()) {
                Text("لم يتم العثور على ملفات الرسوم داخل التطبيق.", color = Muted, fontSize = 10.sp)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    artwork.forEach { visual ->
                        Column(
                            Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                bitmap = visual.bitmap,
                                contentDescription = "XArena ${visual.label} artwork",
                                modifier = Modifier.fillMaxWidth().height(72.dp)
                                    .background(Color(0xFF0A1020), RoundedCornerShape(12.dp))
                                    .padding(5.dp),
                                contentScale = ContentScale.Fit
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(visual.label, color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private fun readDeviceMetrics(context: Context): DeviceMetrics {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memory = ActivityManager.MemoryInfo()
    manager.getMemoryInfo(memory)
    val totalMb = memory.totalMem / (1024L * 1024L)
    val availableMb = memory.availMem / (1024L * 1024L)
    val usedPercent = if (totalMb > 0) ((totalMb - availableMb).toFloat() / totalMb.toFloat()).coerceIn(0f, 1f) else 0f
    val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val temp = battery?.getIntExtra("temperature", -1) ?: -1
    val batteryTemp = if (temp >= 0) String.format(Locale.getDefault(), "%.1f °C", temp / 10f) else "غير متاح"
    val level = battery?.getIntExtra("level", -1) ?: -1
    val scale = battery?.getIntExtra("scale", 100) ?: 100
    val batteryLevel = if (level >= 0 && scale > 0) "${(level * 100) / scale}%" else "غير متاح"
    val chipset = if (Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL.isNotBlank()) Build.SOC_MODEL else Build.HARDWARE
    return DeviceMetrics(totalMb, availableMb, usedPercent, batteryTemp, batteryLevel,
        "${Build.MANUFACTURER} ${Build.MODEL}", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        chipset, Build.SUPPORTED_ABIS.firstOrNull() ?: "غير معروف")
}

@Composable
private fun MetricCard(title: String, value: String, detail: String) {
    Card(Modifier.fillMaxWidth().padding(vertical = 5.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(5.dp))
            Text(value, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(detail, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    Button(onClick = onBack, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background)) {
        Text("العودة", fontWeight = FontWeight.Bold)
    }
}
