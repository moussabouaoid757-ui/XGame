package com.xgame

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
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

private val Background = Color(0xFF070A12)
private val Panel = Color(0xFF131B2C)
private val PanelLight = Color(0xFF1A263B)
private val Accent = Color(0xFF55D6FF)
private val Muted = Color(0xFF9AA8BD)
private val Success = Color(0xFF54D69A)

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

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        runOnUiThread {
            shizukuStatus = "Shizuku يعمل — جارٍ التحقق من الإذن"
            bindIfPermissionGranted()
        }
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        runOnUiThread {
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
            .processNameSuffix("xgame")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            privilegedService = IXGameService.Stub.asInterface(service)
            shizukuStatus = "متصل ومصرّح — XGame جاهز"
        }

        override fun onServiceDisconnected(name: ComponentName) {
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
        runCatching {
            if (privilegedService != null) {
                Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true)
            }
        }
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
            if (privilegedService == null) {
                Shizuku.bindUserService(userServiceArgs, userServiceConnection)
                shizukuStatus = "جارٍ الاتصال بخدمة XGame…"
            }
        } catch (error: Throwable) {
            shizukuStatus = "فشل تشغيل الخدمة: ${error.message ?: "تحقق من Shizuku"}"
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
            onShizuku = { page = XGamePage.SHIZUKU }
        )
        XGamePage.PERFORMANCE -> PerformanceScreen { page = XGamePage.HOME }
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
private fun XGameSplash() {
    val transition = rememberInfiniteTransition(label = "xgame-pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
        label = "pulse"
    )
    val ringAlpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
        label = "ring"
    )
    Surface(Modifier.fillMaxSize(), color = Background) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF111D31), Background, Color(0xFF070A12)))), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.size(178.dp).scale(pulse).border(2.dp, Accent.copy(alpha = ringAlpha), CircleShape).padding(13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(
                            Brush.radialGradient(listOf(Color(0xFF315C82), Color(0xFF172A45), Color(0xFF0B1220))),
                            CircleShape
                        ).border(1.dp, Accent.copy(alpha = 0.65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("X", color = Color.White, fontSize = 78.sp, fontWeight = FontWeight.Black)
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text("XGAME", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 5.sp)
                Spacer(Modifier.height(6.dp))
                Text("ENTER YOUR GAME SPACE", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.height(28.dp))
                LinearProgressIndicator(
                    modifier = Modifier.width(116.dp).height(3.dp),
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
                val sampleRate = 22050
                val durationSeconds = 0.78
                val count = (sampleRate * durationSeconds).toInt()
                val samples = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toDouble() / sampleRate
                    val attack = (i / (sampleRate * 0.025)).coerceAtMost(1).toDouble()
                    val envelope = attack * exp(-4.2 * t)
                    val chord = sin(2.0 * PI * 523.25 * t) * 0.52 +
                        sin(2.0 * PI * 659.25 * t) * 0.31 +
                        sin(2.0 * PI * 783.99 * t) * 0.20 +
                        sin(2.0 * PI * 1046.5 * t) * 0.08
                    samples[i] = (chord * envelope * 4800.0).toInt().coerceIn(-32768, 32767).toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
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
                track.play()
                Thread.sleep((durationSeconds * 1000).toLong() + 80)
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
    onShizuku: () -> Unit
) {
    val context = LocalContext.current
    val gameCount = remember { loadLaunchableApps(context).count { it.isGame } }
    Surface(Modifier.fillMaxSize(), color = Background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("XGAME", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                    Text("Gaming Center", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text("BETA 0.4", color = Accent, modifier = Modifier.background(Panel, RoundedCornerShape(14.dp)).padding(horizontal = 13.dp, vertical = 9.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(23.dp))
            Card(
                Modifier.fillMaxWidth().height(190.dp),
                shape = RoundedCornerShape(25.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF203D5D), Panel, Color(0xFF101725)))).padding(20.dp)) {
                    Column(Modifier.align(Alignment.CenterStart)) {
                        Text("WELCOME TO YOUR ARENA", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("استعد. ركّز. العب.", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(8.dp))
                        Text("كل ألعابك وأدواتك في مساحة واحدة.", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(15.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MiniPill("${gameCount} لعبة")
                            MiniPill(if (activity.shizukuStatus.contains("جاهز")) "Shizuku جاهز" else "Shizuku")
                        }
                    }
                    Text("X", modifier = Modifier.align(Alignment.CenterEnd).graphicsLayer { alpha = 0.14f; scaleX = 2.8f; scaleY = 2.8f }, color = Accent, fontSize = 90.sp, fontWeight = FontWeight.Black)
                }
            }

            Spacer(Modifier.height(24.dp))
            Text("مركز التحكم", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(13.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DashboardTile("مكتبة الألعاب", "اجمع ألعابك وشغّلها", "🎮", Modifier.weight(1f), onLibrary)
                    DashboardTile("مراقبة الأداء", "RAM والبطارية والجهاز", "◉", Modifier.weight(1f), onPerformance)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DashboardTile("Shizuku والتحكم", "أوضاع الألعاب المتاحة", "⚙", Modifier.weight(1f), onShizuku)
                    DashboardTile("ملفات الألعاب", "قريباً: إعدادات لكل لعبة", "▤", Modifier.weight(1f), {})
                }
            }

            Spacer(Modifier.height(18.dp))
            Card(Modifier.fillMaxWidth().clickable(onClick = onShizuku), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("حالة Shizuku", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(5.dp))
                        Text(activity.shizukuStatus, color = if (activity.shizukuStatus.contains("جاهز")) Success else Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("إدارة ›", color = Accent, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("XGame • مصنوع للاعبين", color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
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
    val section = raw.substringAfter("available game modes:", "").substringAfter("available game modes:", "")
    val list = section.substringAfter('[', "").substringBefore(']')
    if (list.isBlank()) return emptyList()
    val upper = list.uppercase(Locale.ROOT)
    return listOf("standard", "performance", "battery").filter { mode ->
        upper.split(',', ' ').any { it.trim() == mode.uppercase(Locale.ROOT) }
    }
}

@Composable
private fun PerformanceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var metrics by remember { mutableStateOf(readDeviceMetrics(context)) }
    LaunchedEffect(Unit) {
        while (true) { metrics = readDeviceMetrics(context); delay(2000) }
    }
    Surface(Modifier.fillMaxSize(), color = Background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text("XGAME / PERFORMANCE", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text("مراقبة الأداء", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text("تتحدث القراءات تلقائياً كل ثانيتين", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(18.dp))
            MetricCard("استخدام RAM", "${(metrics.ramPercent * 100).toInt()}%", "${metrics.totalRamMb - metrics.availableRamMb} MB مستخدمة من ${metrics.totalRamMb} MB")
            LinearProgressIndicator(progress = { metrics.ramPercent }, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(7.dp), color = Accent, trackColor = Panel)
            Spacer(Modifier.height(12.dp))
            MetricCard("RAM المتاحة", "${metrics.availableRamMb} MB", "الذاكرة التي يبلّغ أندرويد أنها متاحة حالياً")
            MetricCard("حرارة البطارية", metrics.batteryTemp, "هذه حرارة البطارية وليست حرارة المعالج")
            MetricCard("مستوى البطارية", metrics.batteryLevel, "قراءة مباشرة من نظام أندرويد")
            MetricCard("الجهاز", metrics.device, metrics.android)
            MetricCard("الشريحة / العتاد", metrics.chipset, "معمارية التطبيق: ${metrics.abi}")
            Card(Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp)) {
                    Text("معدل الإطارات FPS", color = Accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("لا يوجد قياس عام موثوق لكل الألعاب من تطبيق عادي؛ لن نعرض رقماً وهمياً.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
            Spacer(Modifier.height(20.dp))
            BackButton(onBack)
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
