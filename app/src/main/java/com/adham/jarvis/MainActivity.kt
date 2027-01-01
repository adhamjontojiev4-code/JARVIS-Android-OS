package com.adham.jarvis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.sin

data class ChatMessage(val text: String, val isUser: Boolean, val time: String)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        setContent {
            JarvisApp(
                onSpeak = { text -> speakOut(text) },
                onStopSpeak = { tts?.stop() }
            )
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale("uz", "UZ")
        }
    }

    private fun speakOut(text: String) {
        if (ttsReady) {
            val clean = text.replace("*", "").replace("#", "")
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "jarvis_tts")
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
fun JarvisApp(onSpeak: (String) -> Unit, onStopSpeak: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE) }
    var apiKey by remember { mutableStateOf(prefs.getString("gemini_api_key", "") ?: "") }
    var showSettings by remember { mutableStateOf(false) }
    var voiceEnabled by remember { mutableStateOf(prefs.getBoolean("voice_enabled", true)) }

    var inputText by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("TIZIM TAYYOR") }
    var isThinking by remember { mutableStateOf(false) }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var currentTime by remember { mutableStateOf(timeFormat.format(Date())) }
    var batteryLevel by remember { mutableStateOf(getBatteryLevel(context)) }

    val messages = remember {
        mutableStateListOf(
            ChatMessage(
                "Salom Adhamjon! Men JARVIS — yangilangan HUD va ovozli boshqaruv tizimi bilan tayyorman. Nimada yordam beray?",
                false,
                timeFormat.format(Date())
            )
        )
    }

    val brain = remember(apiKey) { JarvisBrain(apiKey) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        while (true) {
            currentTime = timeFormat.format(Date())
            batteryLevel = getBatteryLevel(context)
            delay(15000)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || isThinking) return

        val now = timeFormat.format(Date())
        messages.add(ChatMessage(text, true, now))
        inputText = ""

        val commandResult = tryExecuteCommand(context, text)
        if (commandResult != null) {
            messages.add(ChatMessage(commandResult, false, timeFormat.format(Date())))
            statusText = "BUYRUQ BAJARILDI"
            if (voiceEnabled) onSpeak(commandResult)
            return
        }

        isThinking = true
        statusText = "TAHLIL QILMOQDAMAN..."
        scope.launch {
            val reply = brain.ask(text)
            messages.add(ChatMessage(reply, false, timeFormat.format(Date())))
            isThinking = false
            statusText = "ONLAYN"
            if (voiceEnabled) onSpeak(reply)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                sendMessage(spoken)
            }
        }
    }

    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF040812), Color(0xFF091224), Color(0xFF03060C))
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .systemBarsPadding()
    ) {
        // HUD Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x660E1B33))
                .border(1.dp, Color(0x4400E5FF), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "J A R V I S",
                    color = Color(0xFF00E5FF),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "$statusText • $currentTime • BAT $batteryLevel%",
                    color = Color(0xFFFFB703),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        voiceEnabled = !voiceEnabled
                        prefs.edit().putBoolean("voice_enabled", voiceEnabled).apply()
                        if (!voiceEnabled) onStopSpeak()
                    }
                ) {
                    Icon(
                        imageVector = if (voiceEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                        contentDescription = "Ovoz",
                        tint = if (voiceEnabled) Color(0xFF00E5FF) else Color.Gray
                    )
                }
                IconButton(onClick = { showSettings = true }) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Sozlamalar",
                        tint = Color(0xFFFFB703)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Arc Reactor HUD
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(185.dp),
            contentAlignment = Alignment.Center
        ) {
            JarvisHudReactor(isThinking = isThinking)
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Chat History
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 290.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 14.dp,
                                    topEnd = 14.dp,
                                    bottomStart = if (msg.isUser) 14.dp else 4.dp,
                                    bottomEnd = if (msg.isUser) 4.dp else 14.dp
                                )
                            )
                            .background(
                                if (msg.isUser) Color(0x33FFB703) else Color(0x550C1B33)
                            )
                            .border(
                                1.dp,
                                if (msg.isUser) Color(0x88FFB703) else Color(0x6600E5FF),
                                RoundedCornerShape(
                                    topStart = 14.dp,
                                    topEnd = 14.dp,
                                    bottomStart = if (msg.isUser) 14.dp else 4.dp,
                                    bottomEnd = if (msg.isUser) 4.dp else 14.dp
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = if (msg.isUser) "ADHAMJON • ${msg.time}" else "JARVIS • ${msg.time}",
                            color = if (msg.isUser) Color(0xFFFFB703) else Color(0xFF00E5FF),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = msg.text,
                            color = Color(0xFFEAF6FF),
                            fontSize = 14.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        "Buyruq yoki savol yozing...",
                        color = Color(0xFF6B85A3),
                        fontSize = 13.sp
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF00E5FF),
                    unfocusedBorderColor = Color(0x6600E5FF),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color(0x550A162B),
                    unfocusedContainerColor = Color(0x440A162B)
                ),
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(8.dp))

            // Mic Button
            IconButton(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "JARVIS eshitmoqda...")
                    }
                    try {
                        speechLauncher.launch(intent)
                    } catch (_: Exception) {
                        statusText = "MIKROFON TOPILMADI"
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0D2847))
                    .border(1.5.dp, Color(0xFF00E5FF), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Gapirish",
                    tint = Color(0xFF00E5FF)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Send Button
            IconButton(
                onClick = { sendMessage(inputText) },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFFB703))
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = "Yuborish",
                    tint = Color(0xFF040812)
                )
            }
        }
    }

    if (showSettings) {
        var tempKey by remember { mutableStateOf(apiKey) }
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = Color(0xFF0B1528),
            title = {
                Text("JARVIS Sozlamalari", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    Text(
                        "Google AI Studio (Gemini) API kalitini kiriting:",
                        color = Color(0xFFD0E4F7),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tempKey,
                        onValueChange = { tempKey = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00E5FF),
                            unfocusedBorderColor = Color(0x6600E5FF),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        apiKey = tempKey.trim()
                        prefs.edit().putString("gemini_api_key", apiKey).apply()
                        showSettings = false
                        statusText = "KALIT SAQLANDI"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
                ) {
                    Text("Saqlash", color = Color(0xFF040812), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("Bekor qilish", color = Color(0xFFFFB703))
                }
            }
        )
    }
}

@Composable
fun JarvisHudReactor(isThinking: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "hud")
    val outerAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isThinking) 3500 else 12000, easing = LinearEasing)
        ),
        label = "outer"
    )
    val innerAngle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isThinking) 2200 else 8000, easing = LinearEasing)
        ),
        label = "inner"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isThinking) 600 else 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val cyan = Color(0xFF00E5FF)
    val gold = Color(0xFFFFB703)

    Canvas(modifier = Modifier.size(180.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseR = size.minDimension / 2f

        // Outer rotating dashed radar
        rotate(outerAngle, pivot = center) {
            for (i in 0 until 36) {
                val rad = Math.toRadians((i * 10).toDouble())
                val startR = baseR * 0.82f
                val endR = baseR * if (i % 3 == 0) 0.96f else 0.89f
                drawLine(
                    color = if (i % 3 == 0) cyan else cyan.copy(alpha = 0.45f),
                    start = Offset(
                        center.x + (startR * cos(rad)).toFloat(),
                        center.y + (startR * sin(rad)).toFloat()
                    ),
                    end = Offset(
                        center.x + (endR * cos(rad)).toFloat(),
                        center.y + (endR * sin(rad)).toFloat()
                    ),
                    strokeWidth = if (i % 3 == 0) 4f else 2f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Middle segmented gold arcs
        rotate(innerAngle, pivot = center) {
            val arcR = baseR * 0.68f
            val arcSize = Size(arcR * 2f, arcR * 2f)
            val topLeft = Offset(center.x - arcR, center.y - arcR)
            for (i in 0 until 3) {
                drawArc(
                    color = gold,
                    startAngle = i * 120f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 6f, cap = StrokeCap.Round)
                )
            }
        }

        // Inner energy core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White,
                    if (isThinking) gold else cyan,
                    if (isThinking) Color(0xAAFF5722) else Color(0x880055AA),
                    Color.Transparent
                ),
                center = center,
                radius = baseR * 0.56f * pulse
            ),
            radius = baseR * 0.56f * pulse,
            center = center
        )

        drawCircle(
            color = cyan.copy(alpha = 0.65f),
            radius = baseR * 0.52f,
            center = center,
            style = Stroke(width = 2.5f)
        )
    }
}

private fun getBatteryLevel(context: Context): Int {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    return if (level >= 0 && scale > 0) (level * 100) / scale else 100
}

private fun tryExecuteCommand(context: Context, input: String): String? {
    val text = input.lowercase(Locale.getDefault())
    return try {
        when {
            text.contains("youtube") && text.contains("och") -> {
                val intent = context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                if (intent != null) {
                    context.startActivity(intent)
                    "YouTube ochilmoqda, Adhamjon!"
                } else "YouTube ilovasi topilmadi."
            }
            text.contains("telegram") && text.contains("och") -> {
                val intent = context.packageManager.getLaunchIntentForPackage("org.telegram.messenger")
                if (intent != null) {
                    context.startActivity(intent)
                    "Telegram ochilmoqda, Adhamjon!"
                } else "Telegram ilovasi topilmadi."
            }
            text.contains("kamera") && text.contains("och") -> {
                context.startActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
                "Kamera ochilmoqda!"
            }
            text.contains("sozlama") && text.contains("och") -> {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
                "Telefon sozlamalari ochilmoqda!"
            }
            text.contains("chrome") && text.contains("och") -> {
                val intent = context.packageManager.getLaunchIntentForPackage("com.android.chrome")
                if (intent != null) {
                    context.startActivity(intent)
                    "Chrome brauzeri ochilmoqda!"
                } else "Chrome topilmadi."
            }
            else -> null
        }
    } catch (_: Exception) {
        "Ilovani ochib bo'lmadi."
    }
}
