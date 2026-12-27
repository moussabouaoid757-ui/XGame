package com.xgame

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

private val Background = Color(0xFF080B14)
private val Panel = Color(0xFF141B2B)
private val Accent = Color(0xFF55D6FF)
private val Muted = Color(0xFF9AA8BD)

data class DeviceMetrics(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val ramPercent: Float,
    val batteryTemp: String,
    val batteryLevel: String,
    val device: String,
    val android: String,
    val chipset: String,
    val abi: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Background,
                surface = Panel,
                primary = Accent,
                onBackground = Color.White,
                onSurface = Color.White
            )) {
                XGameApp()
            }
        }
    }
}

@Composable
private fun XGameApp() {
    var showPerformance by remember { mutableStateOf(false) }
    if (showPerformance) {
        PerformanceScreen(onBack = { showPerformance = false })
    } else {
        XGameHome(onOpenPerformance = { showPerformance = true })
    }
}

@Composable
private fun XGameHome(onOpenPerformance: () -> Unit) {
    val tools = listOf(
        "مكتبة الألعاب" to "إدارة وتشغيل ألعابك",
        "مراقبة الأداء" to "قراءات النظام المتاحة",
        "ملفات الألعاب" to "إعدادات مستقلة لكل لعبة",
        "أدوات اللعب" to "اختصارات وتجربة أكثر هدوءاً"
    )

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("XGAME", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("Gaming Center", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text(
                    "BETA 0.2",
                    color = Accent,
                    modifier = Modifier
                        .background(Panel, RoundedCornerShape(14.dp))
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("مساحة اللعب الخاصة بك", color = Muted, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("استعد. ركّز. العب.", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "منصة ألعاب تجمع أدواتك ومعلومات جهازك في مكان واحد.",
                        color = Muted,
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
            Text("مركز التحكم", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(tools) { item ->
                    ToolCard(
                        title = item.first,
                        subtitle = item.second,
                        onClick = if (item.first == "مراقبة الأداء") onOpenPerformance else { {} }
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))
            Text(
                "XGame • مشروع مفتوح المصدر قيد التطوير",
                color = Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 18.dp).fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ToolCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(126.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(7.dp))
            Text(subtitle, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

private fun readDeviceMetrics(context: Context): DeviceMetrics {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memory = ActivityManager.MemoryInfo()
    manager.getMemoryInfo(memory)
    val totalMb = memory.totalMem / (1024L * 1024L)
    val availableMb = memory.availMem / (1024L * 1024L)
    val usedPercent = if (totalMb > 0) {
        ((totalMb - availableMb).toFloat() / totalMb.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val temperatureTenths = batteryIntent?.getIntExtra("temperature", -1) ?: -1
    val batteryTemp = if (temperatureTenths >= 0) {
        String.format(Locale.getDefault(), "%.1f °C", temperatureTenths / 10f)
    } else "غير متاح"

    val batteryLevelValue = batteryIntent?.getIntExtra("level", -1) ?: -1
    val batteryScale = batteryIntent?.getIntExtra("scale", 100) ?: 100
    val batteryLevel = if (batteryLevelValue >= 0 && batteryScale > 0) {
        "${(batteryLevelValue * 100) / batteryScale}%"
    } else "غير متاح"

    val chipset = if (Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL.isNotBlank()) {
        Build.SOC_MODEL
    } else Build.HARDWARE

    return DeviceMetrics(
        totalRamMb = totalMb,
        availableRamMb = availableMb,
        ramPercent = usedPercent,
        batteryTemp = batteryTemp,
        batteryLevel = batteryLevel,
        device = "${Build.MANUFACTURER} ${Build.MODEL}",
        android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        chipset = chipset,
        abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "غير معروف"
    )
}

@Composable
private fun PerformanceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var metrics by remember { mutableStateOf(readDeviceMetrics(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            metrics = readDeviceMetrics(context)
            delay(2000)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text("XGAME  /  الأداء", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            Text("مراقبة الأداء", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text("تتحدث القراءات تلقائياً كل ثانيتين", color = Muted, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(18.dp))

            MetricCard(title = "استخدام RAM", value = "${(metrics.ramPercent * 100).toInt()}%", detail = "${metrics.totalRamMb - metrics.availableRamMb} MB مستخدمة من ${metrics.totalRamMb} MB")
            LinearProgressIndicator(
                progress = { metrics.ramPercent },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(7.dp),
                color = Accent,
                trackColor = Panel
            )
            Spacer(modifier = Modifier.height(12.dp))
            MetricCard(title = "RAM المتاحة", value = "${metrics.availableRamMb} MB", detail = "الذاكرة التي يبلّغ أندرويد أنها متاحة حالياً")
            MetricCard(title = "حرارة البطارية", value = metrics.batteryTemp, detail = "هذه حرارة البطارية وليست حرارة المعالج")
            MetricCard(title = "مستوى البطارية", value = metrics.batteryLevel, detail = "قراءة مباشرة من نظام أندرويد")
            MetricCard(title = "الجهاز", value = metrics.device, detail = metrics.android)
            MetricCard(title = "الشريحة / العتاد", value = metrics.chipset, detail = "معمارية التطبيق: ${metrics.abi}")

            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("معدل الإطارات FPS", color = Accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("غير متاح للقياس العام حالياً. أندرويد لا يسمح للتطبيق العادي بقراءة FPS لكل الألعاب مباشرةً.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background)
            ) {
                Text("العودة إلى الرئيسية", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, detail: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, color = Muted, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(5.dp))
            Text(value, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(detail, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}
