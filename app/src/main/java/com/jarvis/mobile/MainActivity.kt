package com.jarvis.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var status by mutableStateOf("Система готова к работе")
    private var heardText by mutableStateOf("Нажмите на реактор и произнесите команду")

    private val requestAudioPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startListening()
            else status = "Для голосового ввода нужен доступ к микрофону"
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            val transition = rememberInfiniteTransition(label = "reactor")
            val pulse by transition.animateFloat(
                initialValue = 0.94f,
                targetValue = 1.06f,
                animationSpec = infiniteRepeatable(tween(1300), RepeatMode.Reverse),
                label = "pulse"
            )
            MaterialTheme {
                Surface(color = Color(0xFF070B12), modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color(0xFF101D2B), Color(0xFF05080E)))
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("J.A.R.V.I.S.", color = Color(0xFF8BE8FF), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text("PERSONAL AI ASSISTANT", color = Color(0xFF6D91A5), fontSize = 11.sp, letterSpacing = 3.sp)
                        Spacer(Modifier.height(54.dp))
                        Box(
                            modifier = Modifier.size(220.dp).scale(pulse).background(
                                Brush.radialGradient(
                                    listOf(Color(0xFF64E8FF), Color(0xFF087CA8), Color(0xFF10243A), Color.Transparent)
                                ), CircleShape
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.size(112.dp).background(Color(0xFF071522), CircleShape), contentAlignment = Alignment.Center) {
                                Text("J", color = Color(0xFF9AF2FF), fontSize = 54.sp, fontWeight = FontWeight.Light)
                            }
                        }
                        Spacer(Modifier.height(44.dp))
                        Text(status, color = Color(0xFFB8D5E4), fontSize = 15.sp)
                        Spacer(Modifier.height(12.dp))
                        Text(heardText, color = Color(0xFF7897A9), fontSize = 13.sp)
                        Spacer(Modifier.height(28.dp))
                        Button(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    startListening()
                                } else requestAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087CA8))
                        ) {
                            Text("АКТИВИРОВАТЬ", color = Color.White, letterSpacing = 1.sp)
                        }
                    }
                }
            }
        }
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

            val russianLocale = Locale.forLanguageTag("ru-RU")
            val languageResult = engine.setLanguage(russianLocale)

            // Prefer a high-quality installed Russian voice. Offline voices are preferred
            // so replies remain available without a network connection.
            val russianVoices: List<Voice> = engine.voices
                ?.filter { it.locale.language == "ru" }
                ?.sortedWith(
                    compareBy<Voice> { it.isNetworkConnectionRequired }
                        .thenByDescending { it.quality }
                )
                .orEmpty()

            russianVoices.firstOrNull()?.let { engine.voice = it }

            // A restrained low register and measured pace give a calmer,
            // more composed assistant delivery without making speech sluggish.
            engine.setPitch(0.78f)
            engine.setSpeechRate(0.84f)

            if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                languageResult == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                status = "Установите русский голос в настройках синтеза речи Android"
            }
        }
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status = "Распознавание речи недоступно на устройстве"
            return
        }
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).also { recognizer ->
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status = "Слушаю..." }
                override fun onBeginningOfSpeech() { status = "Говорите, сэр" }
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { status = "Обрабатываю запрос..." }
                override fun onError(error: Int) { status = "Не удалось распознать речь. Попробуйте ещё раз." }
                override fun onResults(results: Bundle?) {
                    val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    heardText = phrase
                    respond(phrase)
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            }
            recognizer.startListening(intent)
        }
    }

    private fun respond(raw: String) {
        val text = raw.lowercase(Locale("ru", "RU"))
        val answer = when {
            "привет" in text -> "Здравствуйте, сэр. Рад вас слышать."
            "как дела" in text -> "Все системы работают штатно, сэр."
            "время" in text -> "Сейчас, сэр, " + SimpleDateFormat("HH:mm", Locale("ru", "RU")).format(Date()) + "."
            "джарвис" in text -> "К вашим услугам, сэр."
            else -> "Команда получена, сэр. Пока я умею отвечать на несколько тестовых запросов."
        }
        status = "Ответ готов"
        tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
