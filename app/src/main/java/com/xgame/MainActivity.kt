package com.xgame

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.Image
import android.os.Looper
import android.os.Handler
import android.graphics.Canvas
import android.graphics.Bitmap
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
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
private enum class XGamePage { HOME, PERFORMANCE, LIBRARY, SHIZUKU, GAME_MODES }

class MainActivity : ComponentActivity() {
    var shizukuStatus by mutableStateOf("جارٍ فحص Shizuku…")
        private set
    private var privilegedService: IXGameService? = null
    private var isBindingUserService = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceBindTimeout = Runnable {
        if (isBindingUserService && privilegedService == null) {
            isBindingUserService = false
            shizukuStatus = "انتهت مهلة بدء خدمة XGame. تأكد من منح إذن Shizuku ثم أعد المحاولة."
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        runOnUiThread {
            shizukuStatus = "Shizuku يعمل — جارٍ التحقق من الإذن"
            bindIfPermissionGranted()
        }
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        runOnUiThread {
            mainHandler.removeCallbacks(serviceBindTimeout)
            isBindingUserService = false
            privilegedService = null
            shizukuStatus = "انقطع اتصال Shizuku"
        }
    }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_REQUEST_CODE) {
            runOnUiThread {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    shizukuStatus = "تم منح الإذن — جارٍ تشغيل خدمة XGame"
                    bindUserService()
                } else {
                    shizukuStatus = "تم رفض إذن Shizuku"
                }
            }
        }
    }

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(this, XGameUserService::class.java))
            .daemon(false)
            .tag("xgame-service")
            .processNameSuffix("xgame")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            mainHandler.removeCallbacks(serviceBindTimeout)
            isBindingUserService = false
            if (!service.isBinderAlive) {
                privilegedService = null
                shizukuStatus = "وصل رد خدمة XGame لكن Binder غير نشط"
                return
            }
            privilegedService = IXGameService.Stub.asInterface(service)
            shizukuStatus = "متصل ومصرّح — XGame جاهز"
        }

        override fun onServiceDisconnected(name: ComponentName) {
            mainHandler.removeCallbacks(serviceBindTimeout)
            isBindingUserService = false
            privilegedService = null
            shizukuStatus = "انقطع اتصال خدمة XGame"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        refreshShizukuStatus()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Background,
                surface = Panel,
                primary = Accent,
                onBackground = Color.White,
                onSurface = Color.White
            )) {
                XGameRoot(this)
            }
        }
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        mainHandler.removeCallbacks(serviceBindTimeout)
        runCatching {
            if (privilegedService != null || isBindingUserService) {
                Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true)
            }
        }
        isBindingUserService = false
        privilegedService = null
        super.onDestroy()
    }

    private fun refreshShizukuStatus() {
        try {
            if (!Shizuku.pingBinder()) {
                shizukuStatus = "Shizuku غير مشغّل"
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                shizukuStatus = "Shizuku يعمل — جارٍ تشغيل خدمة XGame"
                bindUserService()
            } else {
                shizukuStatus = "Shizuku يعمل — يحتاج إلى إذن XGame"
            }
        } catch (error: Throwable) {
            shizukuStatus = "تعذر الاتصال: ${error.message ?: "خطأ غير معروف"}"
        }
    }

    fun requestShizukuAccess() {
        try {
            if (!Shizuku.pingBinder()) {
                shizukuStatus = "شغّل Shizuku أولاً من تطبيق Shizuku"
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                bindUserService()
            } else {
                Shizuku.requestPermission(SHIZUKU_REQUEST_CODE)
                shizukuStatus = "بانتظار موافقتك على الإذن"
            }
        } catch (error: Throwable) {
            shizukuStatus = "فشل طلب الإذن: ${error.message ?: "خطأ غير معروف"}"
        }
    }

    private fun bindIfPermissionGranted() {
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) bindUserService()
            else shizukuStatus = "Shizuku يعمل — اضغط اتصال وامنح الإذن"
        } catch (_: Throwable) {
            shizukuStatus = "تعذر التحقق من إذن Shizuku"
        }
    }

    private fun bindUserService() {
        try {
            if (!Shizuku.pingBinder()) {
                shizukuStatus = "Shizuku غير مشغّل"
                return
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                shizukuStatus = "يحتاج XGame إلى إذن Shizuku"
                return
            }
            if (privilegedService != null) {
                shizukuStatus = "متصل ومصرّح — XGame جاهز"
                return
            }
            if (isBindingUserService) return

            isBindingUserService = true
            shizukuStatus = "جارٍ تشغيل خدمة XGame…"
            Shizuku.bindUserService(userServiceArgs, userServiceConnection)
            mainHandler.postDelayed(serviceBindTimeout, 12_000L)
        } catch (error: Throwable) {
            mainHandler.removeCallbacks(serviceBindTimeout)
            isBindingUserService = false
            shizukuStatus = "فشل تشغيل الخدمة: ${error.javaClass.simpleName}: ${error.message ?: "تحقق من Shizuku"}"
        }
    }

    fun openShizukuApp() {
        val launch = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        if (launch != null) startActivity(launch)
        else shizukuStatus = "تطبيق Shizuku غير مثبت"
    }

    suspend fun queryGameModes(packageName: String): String = withContext(Dispatchers.IO) {
        try {
            privilegedService?.listGameModes(packageName) ?: "خدمة Shizuku غير جاهزة. اتصل أولاً."
        } catch (error: Throwable) {
            "تعذر قراءة الأوضاع: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    suspend fun applyGameMode(packageName: String, mode: String): String = withContext(Dispatchers.IO) {
        try {
            privilegedService?.setGameMode(packageName, mode) ?: "خدمة Shizuku غير جاهزة. اتصل أولاً."
        } catch (error: Throwable) {
            "تعذر تطبيق الوضع: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    suspend fun queryThermalInfo(): String = withContext(Dispatchers.IO) {
        try {
            privilegedService?.readThermalInfo() ?: "SHIZUKU_NOT_READY"
        } catch (error: Throwable) {
            "THERMAL_ERROR: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    suspend fun startFrameCapture(): String = withContext(Dispatchers.IO) {
        try {
            privilegedService?.startFrameCapture() ?: "SHIZUKU_NOT_READY"
        } catch (error: Throwable) {
            "FPS_ERROR: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    suspend fun readFrameStats(packageName: String): String = withContext(Dispatchers.IO) {
        try {
            privilegedService?.readFrameStats(packageName) ?: "SHIZUKU_NOT_READY"
        } catch (error: Throwable) {
            "FPS_ERROR: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    suspend fun stopFrameCapture(): String = withContext(Dispatchers.IO) {
        try {
            privilegedService?.stopFrameCapture() ?: "SHIZUKU_NOT_READY"
        } catch (error: Throwable) {
            "FPS_ERROR: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    companion object {
        private const val SHIZUKU_REQUEST_CODE = 410
    }
}

@Composable
private fun XGameRoot(activity: MainActivity) {
    var splashVisible by remember { mutableStateOf(true) }
    var page by remember { mutableStateOf(XGamePage.HOME) }
    var selectedGame by remember { mutableStateOf<InstalledApp?>(null) }

    LaunchedEffect(Unit) {
        StartupChime.play()
        delay(2300)
        splashVisible = false
    }

    if (splashVisible) {
        XGameSplash()
        return
    }

    when (page) {
        XGamePage.HOME -> XGameHome(
            activity = activity,
            onPerformance = { page = XGamePage.PERFORMANCE },
            onLibrary = { page = XGamePage.LIBRARY },
            onShizuku = { page = XGamePage.SHIZUKU },
            onGameModes = { game -> selectedGame = game; page = XGamePage.GAME_MODES }
        )
        XGamePage.PERFORMANCE -> PerformanceScreen(activity) { page = XGamePage.HOME }
        XGamePage.LIBRARY -> GameLibraryScreen(
            onBack = { page = XGamePage.HOME },
            onGameModes = { game -> selectedGame = game; page = XGamePage.GAME_MODES }
        )
        XGamePage.SHIZUKU -> ShizukuScreen(activity) { page = XGamePage.HOME }
        XGamePage.GAME_MODES -> selectedGame?.let { game ->
            GameModesScreen(activity, game) { page = XGamePage.LIBRARY }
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
                LinearProgressIndicator(
                    modifier = Modifier.width(124.dp).height(3.dp),
                    color = Accent,
                    trackColor = PanelLight
                )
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
    onShizuku: () -> Unit,
    onGameModes: (InstalledApp) -> Unit
) {
    val context = LocalContext.current
    var games by remember { mutableStateOf(loadLaunchableApps(context).filter { it.isGame }) }
    val pagerState = rememberPagerState(pageCount = { games.size })

    LaunchedEffect(games.size) {
        if (games.isNotEmpty() && pagerState.currentPage >= games.size) {
            pagerState.scrollToPage(0)
        }
    }

    Surface(Modifier.fillMaxSize(), color = Background) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(
                    listOf(Color(0xFF080A1B), Color(0xFF15102D), Color(0xFF071A2B), Background)
                )
            ).background(
                Brush.radialGradient(
                    listOf(Color(0x553F65FF), Color(0x00101020)),
                    radius = 920f
                )
            )
        ) {
        Row(
            Modifier.fillMaxSize().padding(15.dp),
            horizontalArrangement = Arrangement.spacedBy(15.dp)
        ) {
            Column(
                Modifier.width(205.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    XarenaLogo(61.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("XARENA", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                        Text("GAMING HUB", color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text("مركز الألعاب", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                XGameRailAction("مكتبة الألعاب", "إدارة وتشغيل الألعاب", "▦", onLibrary)
                XGameRailAction("الأداء", "ذاكرة وبطارية وعتاد", "◈", onPerformance)
                XGameRailAction("Shizuku", "اتصال وأوضاع النظام", "⚙", onShizuku)
                Spacer(Modifier.weight(1f))
                Card(
                    Modifier.fillMaxWidth().clickable(onClick = onShizuku),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(Modifier.padding(11.dp)) {
                        Text("حالة الخدمة", color = Muted, fontSize = 10.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            activity.shizukuStatus,
                            color = if (activity.shizukuStatus.contains("جاهز")) Success else Accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2
                        )
                    }
                }
                Text("XGAME • ${BuildConfig.VERSION_NAME}", color = Muted, fontSize = 9.sp)
            }

            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("مجموعتك", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                        Text(
                            "اسحب يميناً أو يساراً للانتقال بين ألعابك",
                            color = Muted,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        games.size.toString() + " لعبة",
                        color = Accent,
                        modifier = Modifier.background(Panel, RoundedCornerShape(30.dp)).padding(horizontal = 13.dp, vertical = 8.dp),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        "تحديث ↻",
                        color = Accent,
                        modifier = Modifier.clickable {
                            games = loadLaunchableApps(context).filter { it.isGame }
                        }.padding(8.dp),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(10.dp))
                if (games.isEmpty()) {
                    Box(
                        Modifier.weight(1f).fillMaxWidth()
                            .background(Panel, RoundedCornerShape(25.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            XarenaLogo(90.dp)
                            Spacer(Modifier.height(12.dp))
                            Text("مكتبتك فارغة حالياً", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("أضف ألعابك من مكتبة الألعاب لتظهر هنا.", color = Muted, fontSize = 12.sp)
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = onLibrary,
                                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background)
                            ) { Text("فتح مكتبة الألعاب", fontWeight = FontWeight.Bold) }
                        }
                    }
                } else {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        pageSpacing = 13.dp
                    ) { page ->
                        GameFocusCard(
                            app = games[page],
                            context = context,
                            pageNumber = page + 1,
                            onLaunch = {
                                context.packageManager.getLaunchIntentForPackage(games[page].packageName)
                                    ?.let(context::startActivity)
                            },
                            onModes = { onGameModes(games[page]) }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("‹", color = Muted, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        repeat(games.size.coerceAtMost(12)) { index ->
                            Box(
                                Modifier.padding(horizontal = 3.dp)
                                    .size(if (index == pagerState.currentPage) 17.dp else 6.dp)
                                    .background(
                                        if (index == pagerState.currentPage) Accent else PanelLight,
                                        CircleShape
                                    )
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("›", color = Muted, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            (pagerState.currentPage + 1).toString() + " / " + games.size.toString(),
                            color = Muted,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun XGameRailAction(title: String, subtitle: String, symbol: String, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(symbol, color = Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Muted, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun GameFocusCard(
    app: InstalledApp,
    context: Context,
    pageNumber: Int,
    onLaunch: () -> Unit,
    onModes: () -> Unit
) {
    Card(
        Modifier.fillMaxSize().border(1.dp, Accent.copy(alpha = 0.28f), RoundedCornerShape(25.dp)),
        shape = RoundedCornerShape(25.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(
                    listOf(Color(0xFF15345A), Color(0xFF181532), Color(0xFF101427), Color(0xFF091C2C))
                )
            )
        ) {
            Box(
                Modifier.align(Alignment.CenterEnd).graphicsLayer {
                    alpha = 0.20f
                    scaleX = 2.2f
                    scaleY = 2.2f
                }
            ) {
                GameAppIcon(app, context)
            }
            Text(
                "X",
                modifier = Modifier.align(Alignment.CenterEnd).graphicsLayer {
                    alpha = 0.07f
                    scaleX = 4.0f
                    scaleY = 4.0f
                },
                color = Accent,
                fontSize = 95.sp,
                fontWeight = FontWeight.Black
            )
            Column(
                Modifier.fillMaxSize().padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameAppIcon(app, context)
                    Spacer(Modifier.width(15.dp))
                    Column(Modifier.weight(1f)) {
                        Text("XARENA / GAME PROFILE", color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Spacer(Modifier.height(5.dp))
                        Text(app.label, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black, maxLines = 2)
                        Spacer(Modifier.height(4.dp))
                        Text(app.packageName, color = Muted, fontSize = 9.sp, maxLines = 1)
                    }
                    MiniPill("GAME " + pageNumber.toString())
                }

                Column {
                    Text("جاهزة للعودة إلى اللعب؟", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(5.dp))
                    Text("شغّل اللعبة مباشرة أو افتح ملف أوضاع Android المدعومة.", color = Muted, fontSize = 11.sp)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Button(
                            onClick = onLaunch,
                            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background)
                        ) {
                            Text("▶ تشغيل اللعبة", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onModes,
                            colors = ButtonDefaults.buttonColors(containerColor = PanelLight, contentColor = Color.White)
                        ) {
                            Text("أوضاع اللعبة")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameAppIcon(app: InstalledApp, context: Context) {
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
        Modifier.size(82.dp).background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(19.dp))
            .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(19.dp)),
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
private fun ShizukuScreen(activity: MainActivity, onBack: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = Background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text("XGAME / SERVICE", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text("Shizuku", color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.ExtraBold)
            Text("اتصال آمن لخدمة تحكم تعمل بصلاحية ADB التي يمنحها Shizuku.", color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(20.dp))
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(18.dp)) {
                    Text("حالة الاتصال", color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(activity.shizukuStatus, color = if (activity.shizukuStatus.contains("جاهز")) Success else Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = activity::requestShizukuAccess, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background)) {
                        Text("الاتصال / طلب الإذن", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = activity::openShizukuApp, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = PanelLight, contentColor = Color.White)) {
                        Text("فتح تطبيق Shizuku")
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(17.dp)) {
                    Text("طريقة التشغيل", color = Accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(9.dp))
                    Text("١. افتح تطبيق Shizuku وشغّل الخدمة عبر Wireless debugging (تصحيح الأخطاء اللاسلكي).", color = Color.White, fontSize = 12.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(7.dp))
                    Text("٢. ارجع إلى XGame واضغط الاتصال، ثم وافق على طلب الإذن.", color = Color.White, fontSize = 12.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(7.dp))
                    Text("٣. بعد إعادة تشغيل الهاتف قد تحتاج إلى تشغيل خدمة Shizuku مجدداً.", color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
                }
            }
            Spacer(Modifier.height(20.dp))
            BackButton(onBack)
        }
    }
}

@Composable
private fun GameLibraryScreen(onBack: () -> Unit, onGameModes: (InstalledApp) -> Unit) {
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
                                    SmallAction("أوضاع", Modifier.weight(0.8f)) { onGameModes(app) }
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
private fun GameModesScreen(activity: MainActivity, game: InstalledApp, onBack: () -> Unit) {
    var result by remember { mutableStateOf("يتم فحص أوضاع اللعبة…") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(game.packageName, activity.shizukuStatus) {
        if (activity.shizukuStatus.contains("جاهز")) {
            result = activity.queryGameModes(game.packageName)
        } else {
            result = "اتصل بـ Shizuku أولاً حتى نقرأ الأوضاع المدعومة لهذه اللعبة."
        }
    }

    val availableModes = parseAvailableModes(result)
    Surface(Modifier.fillMaxSize(), color = Background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text("XGAME / GAME PROFILE", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(game.label, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text(game.packageName, color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(18.dp))
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(17.dp)) {
                    Text("أوضاع Android المتاحة", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("يعرض XGame الأوضاع التي يعلن النظام أنها مدعومة لهذه اللعبة فقط.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(14.dp))
                    if (availableModes.isNotEmpty()) {
                        availableModes.forEach { mode ->
                            val label = when (mode) {
                                "standard" -> "قياسي"
                                "performance" -> "أداء"
                                "battery" -> "توفير الطاقة"
                                else -> mode
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        loading = true
                                        result = activity.applyGameMode(game.packageName, mode)
                                        delay(450)
                                        result = activity.queryGameModes(game.packageName)
                                        loading = false
                                    }
                                },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (mode == "performance") Accent else PanelLight, contentColor = if (mode == "performance") Background else Color.White)
                            ) { Text(if (loading) "جارٍ التطبيق…" else "تفعيل وضع $label", fontWeight = FontWeight.Bold) }
                        }
                    } else {
                        Text("لم يعرض النظام قائمة أوضاع قابلة للتغيير بعد. قد لا تدعم اللعبة Game Mode على هذا الهاتف، أو قد لا تكون خدمة Shizuku جاهزة.", color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(14.dp)) {
                    Text("نتيجة النظام", color = Muted, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(result, color = Color.White, fontSize = 11.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("إعادة الفحص ↻", color = Accent, modifier = Modifier.clickable {
                        scope.launch { loading = true; result = activity.queryGameModes(game.packageName); loading = false }
                    }.padding(5.dp), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            BackButton(onBack)
        }
    }
}

private fun parseAvailableModes(raw: String): List<String> {
    val section = raw.substringAfter("available game modes:", "")
    val list = section.substringAfter('[', "").substringBefore(']')
    if (list.isBlank()) return emptyList()
    val upper = list.uppercase(Locale.ROOT)
    return listOf("standard", "performance", "battery").filter { mode ->
        upper.split(',', ' ').any { it.trim() == mode.uppercase(Locale.ROOT) }
    }
}

@Composable
private fun PerformanceScreen(activity: MainActivity, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val games = remember { loadLaunchableApps(context).filter { it.isGame } }
    var selectedGame by remember { mutableStateOf(games.firstOrNull()) }
    var gameMenu by remember { mutableStateOf(false) }
    var metrics by remember { mutableStateOf(readDeviceMetrics(context)) }
    var thermalRaw by remember { mutableStateOf("بانتظار اتصال Shizuku لقراءة حساسات الحرارة…") }
    var captureActive by remember { mutableStateOf(false) }
    var fpsResult by remember { mutableStateOf("لم يبدأ قياس FPS بعد.") }
    var fpsBusy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            metrics = readDeviceMetrics(context)
            if (activity.shizukuStatus.contains("جاهز")) {
                thermalRaw = activity.queryThermalInfo()
            } else {
                thermalRaw = "SHIZUKU_NOT_READY"
            }
            delay(5000)
        }
    }

    val thermalSensors = parseThermalSensors(thermalRaw)
    val fpsValue = fpsResult.lineSequence().firstOrNull { it.startsWith("FPS=") }?.substringAfter("=")
    val frameCount = fpsResult.lineSequence().firstOrNull { it.startsWith("FRAMES=") }?.substringAfter("=")
    val droppedCount = fpsResult.lineSequence().firstOrNull { it.startsWith("DROPPED=") }?.substringAfter("=")
    val refreshRate = fpsResult.lineSequence().firstOrNull { it.startsWith("REFRESH=") }?.substringAfter("=")

    Surface(Modifier.fillMaxSize(), color = Background) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(Color(0xFF080A1B), Color(0xFF14102D), Color(0xFF061B2A), Background))
            )
        ) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    XarenaLogo(64.dp)
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text("XARENA / LIVE TELEMETRY", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("مركز مراقبة الأداء", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                        Text("قراءات النظام • الحرارة • إطارات الألعاب", color = Muted, fontSize = 11.sp)
                    }
                    MiniPill(if (activity.shizukuStatus.contains("جاهز")) "ADB LINK ONLINE" else "ADB LINK OFFLINE")
                }

                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        MetricCard(
                            "استخدام الذاكرة",
                            "${(metrics.ramPercent * 100).toInt()}%",
                            "${metrics.totalRamMb - metrics.availableRamMb} MB مستخدمة من ${metrics.totalRamMb} MB"
                        )
                        LinearProgressIndicator(
                            progress = { metrics.ramPercent },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 5.dp).height(6.dp),
                            color = Accent,
                            trackColor = PanelLight
                        )
                        Spacer(Modifier.height(10.dp))
                        MetricCard("الذاكرة المتاحة", "${metrics.availableRamMb} MB", "RAM التي يعلن أندرويد أنها متاحة")
                    }
                    Column(Modifier.weight(1f)) {
                        MetricCard("حرارة البطارية", metrics.batteryTemp, "حساس البطارية عبر Android")
                        MetricCard("البطارية", metrics.batteryLevel, "مستوى الشحن الحالي")
                        MetricCard("الشريحة", metrics.chipset, "المعمارية: ${metrics.abi}")
                    }
                }

                Spacer(Modifier.height(12.dp))
                Card(
                    Modifier.fillMaxWidth().border(1.dp, Violet.copy(alpha = 0.40f), RoundedCornerShape(21.dp)),
                    shape = RoundedCornerShape(21.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xCC12152D))
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("THERMAL RADAR", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp)
                            Spacer(Modifier.weight(1f))
                            Text("LIVE • 5s", color = Muted, fontSize = 9.sp)
                        }
                        Spacer(Modifier.height(9.dp))
                        if (thermalSensors.isEmpty()) {
                            Text(
                                when {
                                    thermalRaw == "SHIZUKU_NOT_READY" -> "اربط Shizuku لقراءة حساسات حرارة المعالج والرسوميات."
                                    thermalRaw.startsWith("THERMAL_ERROR") -> thermalRaw
                                    else -> "لا يعرض النظام حالياً حساسات CPU/GPU عبر Thermal HAL. حرارة البطارية أعلاه متاحة بشكل مستقل."
                                },
                                color = Muted,
                                fontSize = 11.sp,
                                lineHeight = 17.sp
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                                thermalSensors.take(4).forEach { sensor ->
                                    Column(
                                        Modifier.weight(1f).background(Panel, RoundedCornerShape(14.dp)).padding(11.dp)
                                    ) {
                                        Text(sensor.first, color = Muted, fontSize = 10.sp)
                                        Text(sensor.second, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                            Text("المصدر: حساسات النظام عبر Shizuku / dumpsys thermalservice", color = Muted, fontSize = 9.sp)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Card(
                    Modifier.fillMaxWidth().border(1.dp, Accent.copy(alpha = 0.35f), RoundedCornerShape(21.dp)),
                    shape = RoundedCornerShape(21.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xCC101A2B))
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("FRAME RATE ANALYZER", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                            Spacer(Modifier.weight(1f))
                            MiniPill("SURFACEFLINGER")
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "اختر اللعبة، ابدأ التسجيل، العب خارج XGame، ثم ارجع واضغط إنهاء القياس.",
                            color = Muted,
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                        Spacer(Modifier.height(11.dp))

                        Box {
                            Button(
                                onClick = { gameMenu = true },
                                enabled = !captureActive && !fpsBusy && games.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = PanelLight, contentColor = Color.White)
                            ) {
                                Text(selectedGame?.label ?: "اختر لعبة")
                                Text("  ▾")
                            }
                            DropdownMenu(expanded = gameMenu, onDismissRequest = { gameMenu = false }) {
                                games.forEach { game ->
                                    DropdownMenuItem(
                                        text = { Text(game.label) },
                                        onClick = { selectedGame = game; fpsResult = "اللعبة المحددة: ${game.label}"; gameMenu = false }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(selectedGame?.packageName ?: "لا توجد لعبة مصنفة في المكتبة", color = Muted, fontSize = 9.sp)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        fpsBusy = true
                                        val result = activity.startFrameCapture()
                                        captureActive = result.startsWith("exit=0")
                                        fpsResult = if (captureActive) {
                                            "بدأ التسجيل. اخرج الآن وشغّل ${selectedGame?.label ?: "اللعبة"}، ثم ارجع إلى XGame."
                                        } else result
                                        fpsBusy = false
                                    }
                                },
                                enabled = !captureActive && !fpsBusy && selectedGame != null && activity.shizukuStatus.contains("جاهز"),
                                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background)
                            ) {
                                Text(if (fpsBusy) "جارٍ..." else "● بدء القياس", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        fpsBusy = true
                                        val result = activity.readFrameStats(selectedGame?.packageName.orEmpty())
                                        activity.stopFrameCapture()
                                        captureActive = false
                                        fpsResult = result
                                        fpsBusy = false
                                    }
                                },
                                enabled = captureActive && !fpsBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = Violet, contentColor = Color.White)
                            ) {
                                Text(if (fpsBusy) "جارٍ التحليل..." else "■ إنهاء وقراءة")
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (fpsValue != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Column(Modifier.weight(1f).background(Panel, RoundedCornerShape(13.dp)).padding(11.dp)) {
                                    Text("متوسط FPS", color = Muted, fontSize = 10.sp)
                                    Text(fpsValue, color = Accent, fontSize = 25.sp, fontWeight = FontWeight.Black)
                                }
                                Column(Modifier.weight(1f).background(Panel, RoundedCornerShape(13.dp)).padding(11.dp)) {
                                    Text("الإطارات المرصودة", color = Muted, fontSize = 10.sp)
                                    Text(frameCount ?: "—", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                }
                                Column(Modifier.weight(1f).background(Panel, RoundedCornerShape(13.dp)).padding(11.dp)) {
                                    Text("المسقطة", color = Muted, fontSize = 10.sp)
                                    Text(droppedCount ?: "—", color = Magenta, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text("تحديث الشاشة: ${refreshRate ?: "غير متاح"} FPS • متوسط جلسة التسجيل", color = Muted, fontSize = 9.sp)
                        }
                        Text(fpsResult, color = if (fpsValue != null) Success else Muted, fontSize = 10.sp, lineHeight = 15.sp)
                    }
                }

                Spacer(Modifier.height(13.dp))
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(17.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("معلومات الجهاز", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(5.dp))
                        Text(metrics.device, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(metrics.android, color = Muted, fontSize = 10.sp)
                        Text("ملاحظة: FPS هنا متوسط الجلسة المسجلة، وليس عداداً لحظياً ثابتاً.", color = Muted, fontSize = 9.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                BackButton(onBack)
            }
        }
    }
}

private fun parseThermalSensors(raw: String): List<Pair<String, String>> {
    if (raw.isBlank() || raw == "SHIZUKU_NOT_READY" || raw.startsWith("THERMAL_ERROR")) return emptyList()
    val typeNames = mapOf(
        0 to "CPU",
        1 to "GPU",
        2 to "BATTERY",
        3 to "SKIN",
        4 to "USB",
        5 to "POWER",
        9 to "NPU"
    )
    val records = Regex("""Temperature\{([^}]*)\}""").findAll(raw).mapNotNull { match ->
        val body = match.groupValues[1]
        val value = Regex("""mValue\s*=\s*(-?\d+(?:\.\d+)?)""").find(body)?.groupValues?.get(1)?.toFloatOrNull()
            ?: return@mapNotNull null
        val type = Regex("""mType\s*=\s*(\d+)""").find(body)?.groupValues?.get(1)?.toIntOrNull()
            ?: return@mapNotNull null
        if (value !in -20f..150f) return@mapNotNull null
        val name = typeNames[type] ?: "SENSOR $type"
        name to value
    }.toList()

    return records.groupBy { it.first }.map { (name, values) ->
        name to String.format(Locale.US, "%.1f°C", values.maxOf { it.second })
    }.sortedBy { entry ->
        when (entry.first) {
            "CPU" -> 0
            "GPU" -> 1
            "NPU" -> 2
            "BATTERY" -> 3
            "SKIN" -> 4
            else -> 5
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
