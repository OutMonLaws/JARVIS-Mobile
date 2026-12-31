package com.jarvis.mobile

import android.Manifest
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.os.Build
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.net.TrafficStats
import java.net.InetSocketAddress
import java.net.Socket
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Cyan = Color(0xFF8BE8FF)
private val Muted = Color(0xFF7897A9)
private val Panel = Color(0xFF101D2B)
private val Background = Color(0xFF070B12)

private data class LiveMetrics(val cpu: String = "—", val cpuLabel: String = "CPU", val ping: String = "—", val ram: String = "—", val network: String = "—")

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var assistantEnabled by mutableStateOf(false)
    private var awaitingCommand = false
    private val speechHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var restartSpeechTask: Runnable? = null
    private var status by mutableStateOf("Система готова к работе")
    private var heardText by mutableStateOf("Нажмите кнопку и произнесите команду")
    private var selectedTab by mutableStateOf("ГЛАВНАЯ")
    private var messageInput by mutableStateOf("")
    private var voicePitch by mutableStateOf(0.78f)
    private var voiceRate by mutableStateOf(0.84f)
    private var deviceReport by mutableStateOf("Диагностика ещё не выполнена")
    private var liveMetrics by mutableStateOf(LiveMetrics())
    private val chat = mutableStateListOf<Pair<String, String>>()
    private val terminal = mutableStateListOf<String>()

    private val requestAudioPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) { assistantEnabled = true; awaitingCommand = false; startWakeWordListening() }
            else {
                status = "Для голосового ввода нужен доступ к микрофону"
                log("Доступ к микрофону отклонён")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        log("J.A.R.V.I.S. Mobile запущен")
        log("Интерфейс инициализирован")
        refreshDeviceReport()
        tts = TextToSpeech(this, this)
        setContent {
            MaterialTheme {
                Surface(color = Background, modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color(0xFF101D2B), Background))
                        ).padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CoreVisual(state = status, modifier = Modifier.size(48.dp))
                            Column {
                                Text("J.A.R.V.I.S.", color = Cyan, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                                Text("PERSONAL AI ASSISTANT", color = Muted, fontSize = 10.sp, letterSpacing = 3.sp)
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ГЛАВНАЯ", "ЧАТ", "ТЕРМИНАЛ", "НАСТРОЙКИ").forEach { tab ->
                                Button(
                                    onClick = { selectedTab = tab; log("Открыт раздел: $tab") },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 3.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selectedTab == tab) Color(0xFF087CA8) else Panel
                                    )
                                ) {
                                    Text(tab, fontSize = 9.sp, color = Color.White)
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        when (selectedTab) {
                            "ЧАТ" -> ChatScreen()
                            "ТЕРМИНАЛ" -> TerminalScreen()
                            "НАСТРОЙКИ" -> SettingsScreen()
                            else -> HomeScreen()
                        }
                    }
                }
            }
        }
    }


    @androidx.compose.runtime.Composable
    private fun CoreVisual(state: String, modifier: Modifier = Modifier) {
        val active = state.contains("Слушаю", ignoreCase = true) ||
            state.contains("Говорите", ignoreCase = true) ||
            state.contains("Обрабатываю", ignoreCase = true) ||
            state.contains("Ответ готов", ignoreCase = true)
        val particles = remember {
            List(620) { index ->
                val y = 1f - 2f * (index + 0.5f) / 620f
                val ring = kotlin.math.sqrt(1f - y * y)
                val angle = index * 2.39996323f
                floatArrayOf(kotlin.math.cos(angle) * ring, y, kotlin.math.sin(angle) * ring)
            }
        }
        val transition = rememberInfiniteTransition(label = "particle-sphere")
        val spin by transition.animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(if (active) 4200 else 18000, easing = androidx.compose.animation.core.LinearEasing)),
            label = "sphere-rotation"
        )
        val breathe by transition.animateFloat(
            initialValue = 0.96f, targetValue = if (active) 1.035f else 0.985f,
            animationSpec = infiniteRepeatable(tween(if (active) 1100 else 3600), RepeatMode.Reverse),
            label = "sphere-breathe"
        )
        val gold = Color(0xFFFFC77A)
        val sphereColor = if (active) gold else Color(0xFF72CFFF)
        Canvas(modifier = modifier) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = size.minDimension * 0.41f * breathe
            val angle = Math.toRadians(spin.toDouble())
            val cosA = kotlin.math.cos(angle).toFloat()
            val sinA = kotlin.math.sin(angle).toFloat()
            val tilt = 0.34f
            val cosT = kotlin.math.cos(tilt)
            val sinT = kotlin.math.sin(tilt)
            if (active) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(gold.copy(alpha = 0.34f), gold.copy(alpha = 0.10f), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(cx, cy), radius = radius * 1.45f
                    ), radius = radius * 1.45f, center = androidx.compose.ui.geometry.Offset(cx, cy)
                )
            } else {
                drawCircle(
                    color = Color(0xFF329FEA).copy(alpha = 0.22f), radius = radius * 1.22f,
                    center = androidx.compose.ui.geometry.Offset(cx, cy), style = Stroke(width = size.minDimension * 0.003f)
                )
            }
            particles.forEachIndexed { index, point ->
                val x = point[0]; val y = point[1]; val z = point[2]
                val rx = x * cosA - z * sinA
                val rz = x * sinA + z * cosA
                val ry = y * cosT - rz * sinT
                val depth = y * sinT + rz * cosT
                val perspective = 1f / (1f + depth * 0.16f)
                val px = cx + rx * radius * perspective
                val py = cy + ry * radius * perspective
                val front = ((depth + 1f) / 2f).coerceIn(0f, 1f)
                val alpha = if (active) 0.30f + front * 0.68f else 0.24f + front * 0.48f
                val dot = if (active && index % 17 == 0) Color(0xFFFFE6B9) else sphereColor
                val dotRadius = if (active) size.minDimension * (if (index % 17 == 0) 0.0062f else 0.0031f) else size.minDimension * 0.0030f
                drawCircle(dot.copy(alpha = alpha), dotRadius, androidx.compose.ui.geometry.Offset(px, py))
            }
            if (active) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFFFF5DD), Color(0xFFFFC77A).copy(alpha = 0.95f), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(cx, cy), radius = radius * 0.52f
                    ), radius = radius * 0.52f, center = androidx.compose.ui.geometry.Offset(cx, cy)
                )
                drawCircle(Color(0xFFFFF4D8), size.minDimension * 0.018f, androidx.compose.ui.geometry.Offset(cx, cy))
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun HomeScreen() {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(Modifier.height(30.dp))
            MetricsOrbit(state = status)
            Spacer(Modifier.height(18.dp))
            Text(status, color = Color(0xFFB8D5E4), fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            Text(heardText, color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(22.dp))
            Button(onClick = { toggleAssistant() }, colors = ButtonDefaults.buttonColors(containerColor = if (assistantEnabled) Color(0xFF8A3545) else Color(0xFF087CA8))) {
                Text(if (assistantEnabled) "ВЫКЛЮЧИТЬ JARVIS" else "АКТИВИРОВАТЬ JARVIS", color = Color.White, letterSpacing = 1.sp)
            }
            Spacer(Modifier.height(24.dp))
            Text("Голосовой ввод · Текстовый чат · Системный журнал", color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(18.dp))
            Text(
                "POWERED BY OUTMONLAWS",
                color = Color(0xFF4D7890),
                fontSize = 9.sp,
                letterSpacing = 2.2.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }

    @androidx.compose.runtime.Composable
    private fun MetricsOrbit(state: String) {
        val orbitTransition = rememberInfiniteTransition(label = "metrics-orbit")
        val linePulse by orbitTransition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.78f,
            animationSpec = infiniteRepeatable(tween(1900), RepeatMode.Reverse),
            label = "metrics-line-pulse"
        )
        LaunchedEffect(Unit) {
            var previousCpu = readCpuCounters()
            var previousRx = TrafficStats.getTotalRxBytes()
            var previousTx = TrafficStats.getTotalTxBytes()
            var previousTime = System.currentTimeMillis()
            var previousAppCpu = android.os.Process.getElapsedCpuTime()
            while (true) {
                delay(3000)
                val snapshot = withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis()
                    val cpuNow = readCpuCounters()
                    val appCpuNow = android.os.Process.getElapsedCpuTime()
                    val rx = TrafficStats.getTotalRxBytes()
                    val tx = TrafficStats.getTotalTxBytes()
                    val elapsed = ((now - previousTime).coerceAtLeast(1L)) / 1000.0
                    val cpu = if (previousCpu != null && cpuNow != null) {
                        val totalDelta = cpuNow.first - previousCpu!!.first
                        val idleDelta = cpuNow.second - previousCpu!!.second
                        if (totalDelta > 0) ((totalDelta - idleDelta).toDouble() / totalDelta * 100.0).coerceIn(0.0, 100.0) else null
                    } else null
                    val appCpuDelta = (appCpuNow - previousAppCpu).coerceAtLeast(0L)
                    val appCpuPercent = (appCpuDelta / ((now - previousTime).coerceAtLeast(1L).toDouble()) * 100.0)
                        .coerceIn(0.0, 100.0 * Runtime.getRuntime().availableProcessors())
                    val bytesPerSecond = if (rx >= 0 && tx >= 0 && previousRx >= 0 && previousTx >= 0) {
                        ((rx - previousRx).coerceAtLeast(0L) + (tx - previousTx).coerceAtLeast(0L)) / elapsed
                    } else null
                    val ping = measurePing()
                    Triple(Triple(cpu ?: appCpuPercent, bytesPerSecond, ping), Triple(cpuNow, appCpuNow, rx), tx)
                }
                val cpu = snapshot.first.first
                val speed = snapshot.first.second
                val ping = snapshot.first.third
                val memory = ActivityManager.MemoryInfo()
                (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory)
                val usedRam = memory.totalMem - memory.availMem
                val ramPercent = if (memory.totalMem > 0) usedRam * 100 / memory.totalMem else 0L
                liveMetrics = LiveMetrics(
                    cpu = snapshot.first.first?.let { String.format(Locale.US, "%.0f%%", it) } ?: "н/д",
                    cpuLabel = if (snapshot.second.first == null) "CPU APP" else "CPU",
                    ping = ping?.let { "${it} мс" } ?: "н/д",
                    ram = "${ramPercent}%",
                    network = speed?.let { if (it >= 1024) String.format(Locale.US, "%.1f МБ/с", it / 1024 / 1024) else String.format(Locale.US, "%.0f КБ/с", it / 1024) } ?: "н/д"
                )
                previousCpu = snapshot.second.first
                previousRx = snapshot.second.third
                previousTx = snapshot.third
                previousTime = System.currentTimeMillis()
                previousAppCpu = snapshot.second.second
            }
        }
        Box(Modifier.fillMaxWidth().height(320.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val edge = Color(0xFF2688B8).copy(alpha = linePulse)
                val links = listOf(
                    androidx.compose.ui.geometry.Offset(centerX - 48.dp.toPx(), centerY - 48.dp.toPx()) to androidx.compose.ui.geometry.Offset(size.width * 0.28f, size.height * 0.18f),
                    androidx.compose.ui.geometry.Offset(centerX + 48.dp.toPx(), centerY - 48.dp.toPx()) to androidx.compose.ui.geometry.Offset(size.width * 0.72f, size.height * 0.18f),
                    androidx.compose.ui.geometry.Offset(centerX - 48.dp.toPx(), centerY + 48.dp.toPx()) to androidx.compose.ui.geometry.Offset(size.width * 0.28f, size.height * 0.82f),
                    androidx.compose.ui.geometry.Offset(centerX + 48.dp.toPx(), centerY + 48.dp.toPx()) to androidx.compose.ui.geometry.Offset(size.width * 0.72f, size.height * 0.82f)
                )
                links.forEach { (origin, target) ->
                    drawLine(edge, origin, target, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(Color(0xFF70DFFF), 2.5.dp.toPx(), target)
                }
            }
            CoreVisual(state = state, modifier = Modifier.align(Alignment.Center).size(190.dp).clickable { toggleAssistant() })
            MetricChip(liveMetrics.cpuLabel, liveMetrics.cpu, Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 2.dp))
            MetricChip("PING", liveMetrics.ping, Modifier.align(Alignment.TopEnd).padding(end = 2.dp, top = 2.dp))
            MetricChip("RAM", liveMetrics.ram, Modifier.align(Alignment.BottomStart).padding(start = 2.dp, bottom = 2.dp))
            MetricChip("СЕТЬ", liveMetrics.network, Modifier.align(Alignment.BottomEnd).padding(end = 2.dp, bottom = 2.dp))
        }
    }

    @androidx.compose.runtime.Composable
    private fun MetricChip(label: String, value: String, modifier: Modifier = Modifier) {
        Column(
            modifier = modifier
                .background(Color(0xE6102636), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .width(112.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = Color(0xFF6DCDF0), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Text(value, color = Color(0xFFE5F7FF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    private fun readCpuCounters(): Pair<Long, Long>? {
        return try {
            val fields = java.io.File("/proc/stat").readLines().first().trim().split(Regex("\\s+"))
            val values = fields.drop(1).map { it.toLong() }
            val idle = values.getOrNull(3) ?: return null
            val total = values.sum()
            total to idle
        } catch (_: Exception) { null }
    }

    private fun measurePing(): Long? = try {
        val started = System.nanoTime()
        Socket().use { socket ->
            socket.connect(InetSocketAddress("1.1.1.1", 443), 1200)
        }
        (System.nanoTime() - started) / 1_000_000L
    } catch (_: Exception) { null }

    @androidx.compose.runtime.Composable
    private fun ChatScreen() {
        Column(Modifier.fillMaxSize()) {
            Text("ДИАЛОГ", color = Cyan, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier.weight(1f).fillMaxWidth().background(Panel, RoundedCornerShape(12.dp))
                    .padding(12.dp).verticalScroll(rememberScrollState())
            ) {
                if (chat.isEmpty()) Text("Здесь будут отображаться ваши сообщения и ответы J.A.R.V.I.S.", color = Muted, fontSize = 13.sp)
                chat.forEach { (speaker, message) ->
                    Text(speaker, color = if (speaker == "ВЫ") Cyan else Color(0xFF70D6A5), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(message, color = Color(0xFFE0EDF4), fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = messageInput,
                onValueChange = { messageInput = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Введите сообщение...", color = Muted) },
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { sendMessage() },
                modifier = Modifier.fillMaxWidth(),
                enabled = messageInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087CA8))
            ) { Text("ОТПРАВИТЬ") }
        }
    }

    @androidx.compose.runtime.Composable
    private fun TerminalScreen() {
        Column(Modifier.fillMaxSize()) {
            Text("SYSTEM CONSOLE", color = Cyan, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text("Журнал событий текущего сеанса", color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.fillMaxSize().background(Color(0xFF03070B), RoundedCornerShape(12.dp))
                    .padding(12.dp).verticalScroll(rememberScrollState())
            ) {
                terminal.forEach { line ->
                    val lineColor = when {
                        "[ERROR]" in line -> Color(0xFFFF657A)
                        "[WARN]" in line -> Color(0xFFFFC46B)
                        "[VOICE]" in line -> Color(0xFF82DFFF)
                        "[OK]" in line -> Color(0xFF75D6A7)
                        else -> Color(0xFF9BB4C5)
                    }
                    Text(line, color = lineColor, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun SettingsScreen() {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text("НАСТРОЙКИ ГОЛОСА", color = Cyan, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(22.dp))
            Text("АДАПТИВНЫЙ ПРОФИЛЬ УСТРОЙСТВА", color = Cyan, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(deviceReport, color = Color(0xFFD2E4EE), fontSize = 12.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { refreshDeviceReport(); log("Диагностика устройства обновлена") },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087CA8))
            ) { Text("ОБНОВИТЬ ДИАГНОСТИКУ") }
            Spacer(Modifier.height(20.dp))
            Spacer(Modifier.height(16.dp))
            Text("Высота голоса: ${"%.2f".format(Locale.US, voicePitch)}", color = Color.White)
            Slider(
                value = voicePitch,
                onValueChange = {
                    voicePitch = it
                    tts?.setPitch(it)
                    log("Изменена высота голоса: ${"%.2f".format(Locale.US, it)}")
                },
                valueRange = 0.55f..1.15f
            )
            Spacer(Modifier.height(12.dp))
            Text("Скорость речи: ${"%.2f".format(Locale.US, voiceRate)}", color = Color.White)
            Slider(
                value = voiceRate,
                onValueChange = {
                    voiceRate = it
                    tts?.setSpeechRate(it)
                    log("Изменена скорость речи: ${"%.2f".format(Locale.US, it)}")
                },
                valueRange = 0.60f..1.10f
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    voicePitch = 0.78f
                    voiceRate = 0.84f
                    tts?.setPitch(voicePitch)
                    tts?.setSpeechRate(voiceRate)
                    log("Восстановлен голосовой профиль по умолчанию")
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087CA8))
            ) { Text("СБРОСИТЬ ГОЛОС") }
            Spacer(Modifier.height(20.dp))
            Text("Примечание: доступные тембр и качество зависят от установленного на телефоне движка синтеза речи и выбранного русского голоса.", color = Muted, fontSize = 12.sp)
        }
    }

    private fun refreshDeviceReport() {
        val activityManager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        val totalGb = memoryInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availableGb = memoryInfo.availMem / (1024.0 * 1024.0 * 1024.0)
        val profile = when {
            activityManager.isLowRamDevice || totalGb < 5.0 -> "БАЗОВЫЙ · около 4 ГБ RAM"
            totalGb < 7.5 -> "СТАНДАРТНЫЙ · около 6 ГБ RAM"
            else -> "РАСШИРЕННЫЙ · 8 ГБ RAM и выше"
        }
        val guidance = when {
            activityManager.isLowRamDevice || totalGb < 5.0 ->
                "Рекомендация: системные голосовые функции и лёгкие команды. Локальную языковую модель по умолчанию не загружать."
            totalGb < 7.5 ->
                "Рекомендация: лёгкая квантованная модель может тестироваться отдельно; загрузка только по запросу и после проверки свободной памяти."
            else ->
                "Рекомендация: можно тестировать компактные локальные модели, сохраняя контроль свободной памяти и нагрева."
        }
        deviceReport = "Профиль: $profile\n" +
            "Физическая RAM: ~${String.format(Locale.US, "%.1f", totalGb)} ГБ\n" +
            "Свободно сейчас: ~${String.format(Locale.US, "%.1f", availableGb)} ГБ\n" +
            "Лимит памяти приложения: ${activityManager.memoryClass} МБ\n" +
            "Режим экономии RAM Android: ${if (activityManager.isLowRamDevice) "да" else "нет"}\n" +
            "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
            "ABI: ${Build.SUPPORTED_ABIS.firstOrNull() ?: "неизвестно"}\n\n" +
            guidance
    }
    private fun sendMessage() {
        val message = messageInput.trim()
        if (message.isEmpty()) return
        messageInput = ""
        chat.add("ВЫ" to message)
        log("Получено текстовое сообщение: $message")
        val answer = createAnswer(message)
        chat.add("J.A.R.V.I.S." to answer)
        log("Сформирован ответ для чата")
    }

    private fun executeDeviceCommand(raw: String): String? {
        val command = raw.lowercase(Locale("ru", "RU")).trim()
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager

        when {
            command.contains("увеличь громкость") || command.contains("громкость выше") || command.contains("сделай громче") -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                log("Громкость мультимедиа увеличена")
                return "Громкость увеличена, сэр."
            }
            command.contains("уменьши громкость") || command.contains("громкость ниже") || command.contains("сделай тише") -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                log("Громкость мультимедиа уменьшена")
                return "Громкость уменьшена, сэр."
            }
            command.contains("выключи звук") || command.contains("без звука") || command.contains("поставь громкость на ноль") -> {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                log("Громкость мультимедиа установлена на ноль")
                return "Звук мультимедиа выключен, сэр."
            }
        }

        val volumeMatch = Regex("(?:громкость|звук)\\s*(?:на|до)?\\s*(\\d{1,3})\\s*%?").find(command)
        if (volumeMatch != null) {
            val percent = volumeMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 100) ?: return "Не удалось определить уровень громкости."
            val maximum = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (maximum * percent / 100f).toInt(), AudioManager.FLAG_SHOW_UI)
            log("Громкость мультимедиа установлена: " + percent + "%")
            return "Громкость установлена на " + percent + " процентов, сэр."
        }

        val settingsIntent = when {
            "настройки wi-fi" in command || "настройки вай фай" in command || "открой wi-fi" in command -> Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
            "настройки bluetooth" in command || "открой bluetooth" in command -> Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
            "настройки звука" in command || "настройки громкости" in command -> Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
            "настройки экрана" in command || "настройки дисплея" in command -> Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)
            "открой настройки" in command || "открой параметры" in command -> Intent(android.provider.Settings.ACTION_SETTINGS)
            else -> null
        }
        if (settingsIntent != null) {
            return try {
                startActivity(settingsIntent)
                log("Открыты системные настройки")
                "Открываю системные настройки, сэр."
            } catch (e: Exception) {
                log("Не удалось открыть системные настройки")
                "Не удалось открыть этот раздел настроек."
            }
        }

        when {
            "открой камеру" in command || "запусти камеру" in command -> return launchIntent(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE), "камеру")
            "открой телефон" in command || "открой звонилку" in command -> return launchIntent(Intent(Intent.ACTION_DIAL), "телефон")
            "открой сообщения" in command || "открой смс" in command -> return launchIntent(Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.APP_MESSAGING"), "сообщения")
            "открой браузер" in command || "запусти браузер" in command -> return launchIntent(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")), "браузер")
        }

        val prefixes = listOf("открой приложение ", "запусти приложение ", "открой ", "запусти ")
        val prefix = prefixes.firstOrNull { command.startsWith(it) }
        if (prefix != null) {
            val requested = command.removePrefix(prefix).trim()
            if (requested.isNotBlank()) return launchInstalledApp(requested)
        }
        return null
    }

    private fun launchIntent(intent: Intent, appName: String): String {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            log("Запущено: " + appName)
            "Открываю " + appName + ", сэр."
        } catch (e: Exception) {
            log("Приложение недоступно: " + appName)
            "Не удалось открыть " + appName + ". Возможно, подходящее приложение не установлено."
        }
    }

    private fun launchInstalledApp(requestedName: String): String {
        return try {
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val matches = packageManager.queryIntentActivities(launcher, 0)
            val match = matches.firstOrNull {
                it.loadLabel(packageManager).toString().lowercase(Locale("ru", "RU")).contains(requestedName)
            }
            if (match == null) {
                log("Не найдено приложение: " + requestedName)
                return "Не нашёл приложение «" + requestedName + "», сэр. Проверьте его название."
            }
            val launch = packageManager.getLaunchIntentForPackage(match.activityInfo.packageName)
                ?: return "У приложения «" + requestedName + "» нет доступной команды запуска."
            startActivity(launch)
            val label = match.loadLabel(packageManager).toString()
            log("Запущено приложение: " + label)
            "Запускаю " + label + ", сэр."
        } catch (e: Exception) {
            log("Ошибка запуска приложения")
            "Не удалось запустить приложение."
        }
    }

    private fun createAnswer(raw: String): String {
        executeDeviceCommand(raw)?.let { return it }
        val text = raw.lowercase(Locale("ru", "RU"))
        return when {
            "привет" in text -> "Здравствуйте, сэр. Рад вас слышать."
            "как дела" in text -> "Все системы работают штатно, сэр."
            "время" in text -> "Сейчас, сэр, " + SimpleDateFormat("HH:mm", Locale("ru", "RU")).format(Date()) + "."
            "джарвис" in text -> "К вашим услугам, сэр."
            "помощь" in text -> "Пока доступны тестовые команды: приветствие, статус системы и запрос времени."
            else -> "Я получил ваше сообщение, сэр. Пока мой диалоговый модуль работает в демонстрационном режиме и поддерживает ограниченный набор команд."
        }
    }

    private fun log(message: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val level = when {
            "Ошибка" in message || "отклонён" in message || "недоступно" in message -> "ERROR"
            "Изменена" in message || "Открыт раздел" in message -> "INFO"
            "Распознано" in message || "речи" in message || "Микрофон" in message -> "VOICE"
            "инициализирован" in message || "запущен" in message || "готов" in message || "Ответ" in message -> "OK"
            else -> "INFO"
        }
        terminal.add("[$time] [$level] $message")
        if (terminal.size > 250) terminal.removeAt(0)
    }

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            val languageResult = engine.setLanguage(Locale.forLanguageTag("ru-RU"))
            val russianVoices: List<Voice> = engine.voices
                ?.filter { it.locale.language == "ru" }
                ?.sortedWith(compareBy<Voice> { it.isNetworkConnectionRequired }.thenByDescending { it.quality })
                .orEmpty()
            russianVoices.firstOrNull()?.let { engine.voice = it }
            engine.setPitch(voicePitch)
            engine.setSpeechRate(voiceRate)
            log("Синтез речи инициализирован")
            if (languageResult == TextToSpeech.LANG_MISSING_DATA || languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                status = "Установите русский голос в настройках синтеза речи Android"
                log("Русский голос не найден на устройстве")
            }
        } else {
            log("Ошибка инициализации синтеза речи")
        }
    }

    private fun toggleAssistant() {
        if (assistantEnabled) { stopAssistant(); return }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            assistantEnabled = true
            awaitingCommand = false
            startWakeWordListening()
        } else requestAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun stopAssistant() {
        assistantEnabled = false
        awaitingCommand = false
        restartSpeechTask?.let { speechHandler.removeCallbacks(it) }
        restartSpeechTask = null
        speechRecognizer?.cancel()
        speechRecognizer?.destroy()
        speechRecognizer = null
        status = "JARVIS отключён"
        log("Голосовой помощник выключен пользователем")
    }

    private fun scheduleWakeListening(delayMs: Long = 650L) {
        restartSpeechTask?.let { speechHandler.removeCallbacks(it) }
        val task = Runnable {
            if (assistantEnabled && !isFinishing && !isDestroyed &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startSpeechSession()
        }
        restartSpeechTask = task
        speechHandler.postDelayed(task, delayMs)
    }

    private fun startWakeWordListening() {
        if (!assistantEnabled) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status = "Распознавание речи недоступно на устройстве"
            assistantEnabled = false
            log("Распознавание речи недоступно")
            return
        }
        awaitingCommand = false
        status = "Ожидаю слово «Джарвис»"
        log("Режим ожидания ключевого слова включён")
        scheduleWakeListening(100L)
    }

    private fun startSpeechSession() {
        if (!assistantEnabled || isFinishing || isDestroyed) return
        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).also { recognizer ->
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { status = if (awaitingCommand) "Слушаю команду..." else "Ожидаю слово «Джарвис»" }
                    override fun onBeginningOfSpeech() { status = if (awaitingCommand) "Говорите, сэр" else "Слушаю..." }
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() { status = "Обрабатываю речь..." }
                    override fun onError(error: Int) {
                        log("Сессия распознавания завершена с кодом $error")
                        if (assistantEnabled) scheduleWakeListening(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1200L else 700L)
                    }
                    override fun onResults(results: Bundle?) {
                        if (!assistantEnabled) return
                        val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                        if (phrase.isBlank()) { scheduleWakeListening(); return }
                        heardText = phrase
                        log("Распознано: $phrase")
                        if (awaitingCommand) {
                            awaitingCommand = false
                            processVoiceCommand(phrase)
                            return
                        }
                        val normalized = phrase.lowercase(Locale("ru", "RU")).trim()
                        // Ignore weak ASR guesses and require the wake word as a separate word.
                        val confidence = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)?.firstOrNull()
                        val wakeMatch = Regex("(?<![\\p{L}\\p{N}])джарвис(?![\\p{L}\\p{N}])")
                            .find(normalized)
                        val confidentEnough = confidence == null || confidence >= 0.72f
                        if (wakeMatch != null && confidentEnough) {
                            val command = phrase.substring(wakeMatch.range.last + 1).trim(' ', ',', '.', '!', '?', ':', ';')
                            if (command.isNotBlank()) processVoiceCommand(command)
                            else {
                                awaitingCommand = true
                                status = "Слушаю команду..."
                                tts?.speak("Да, сэр. Слушаю.", TextToSpeech.QUEUE_FLUSH, null, "jarvis_wake_ack")
                                scheduleWakeListening(1300L)
                            }
                        } else {
                            log("Ключевое слово не подтверждено; продолжаю ожидание")
                            scheduleWakeListening(500L)
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }
                recognizer.startListening(intent)
            }
        } catch (e: Exception) {
            log("Не удалось запустить распознавание: " + e.message)
            if (assistantEnabled) scheduleWakeListening(1500L)
        }
    }

    private fun processVoiceCommand(command: String) {
        heardText = command
        chat.add("ВЫ · ГОЛОС" to command)
        val answer = createAnswer(command)
        chat.add("J.A.R.V.I.S." to answer)
        status = "Ответ готов"
        log("Команда обработана: $command")
        tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "jarvis_command_reply")
        scheduleWakeListening(2500L)
    }

    override fun onResume() {
        super.onResume()
        if (assistantEnabled) scheduleWakeListening(300L)
    }

    override fun onPause() {
        restartSpeechTask?.let { speechHandler.removeCallbacks(it) }
        restartSpeechTask = null
        speechRecognizer?.cancel()
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onPause()
    }

    override fun onDestroy() {
        restartSpeechTask?.let { speechHandler.removeCallbacks(it) }
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
