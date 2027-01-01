package com.adham.jarvis

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.sin

data class ChatMessage(val text: String, val isUser: Boolean, val time: String)
data class PendingAction(val title: String, val subtitle: String, val onConfirm: () -> Unit)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        setContent {
            JarvisProApp(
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
fun JarvisProApp(onSpeak: (String) -> Unit, onStopSpeak: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE) }
    val memory = remember { JarvisMemory(context) }

    var apiKey by remember { mutableStateOf(prefs.getString("gemini_api_key", "") ?: "") }
    var voiceEnabled by remember { mutableStateOf(prefs.getBoolean("voice_enabled", true)) }
    var heyJarvisEnabled by remember { mutableStateOf(prefs.getBoolean("hey_jarvis", false)) }
    var showSettings by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<PendingAction?>(null) }

    var inputText by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("TIZIM TAYYOR") }
    var isThinking by remember { mutableStateOf(false) }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var currentTime by remember { mutableStateOf(timeFormat.format(Date())) }
    var batteryLevel by remember { mutableStateOf(getBatteryLevel(context)) }

    val messages = remember {
        mutableStateListOf(
            ChatMessage(
                "Salom Adhamjon! Men JARVIS PRO — yangilangan HUD, xotira, bank himoyasi va tezkor buyruqlar bilan tayyorman.",
                false,
                timeFormat.format(Date())
            )
        )
    }

    val brain = remember(apiKey) { JarvisBrain(apiKey, memory) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LaunchedEffect(Unit) {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())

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

    fun startForegroundServiceToggle(enable: Boolean) {
        val intent = Intent(context, JarvisService::class.java)
        if (enable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } else {
            context.stopService(intent)
        }
    }

    fun handleCommand(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || isThinking) return

        val now = timeFormat.format(Date())
        messages.add(ChatMessage(text, true, now))
        inputText = ""

        val lower = text.lowercase(Locale.getDefault())

        // 1. Xotiraga yozish: "Eslab qol: ..."
        if (lower.startsWith("eslab qol:")) {
            val fact = text.substringAfter(":").trim()
            memory.saveFact("Fakt ${memory.getAllFacts().size + 1}", fact)
            brain.refreshMemory()
            val reply = "Xotiraga saqlandi: $fact"
            messages.add(ChatMessage(reply, false, timeFormat.format(Date())))
            if (voiceEnabled) onSpeak(reply)
            return
        }

        // 2. Qo'ng'iroq tasdiqlash oynasi
        if (lower.contains("telefon qil") || lower.contains("qo'ng'iroq qil") || lower.contains("qungiroq qil")) {
            val who = text
                .replace("telefon qil", "", ignoreCase = true)
                .replace("qo'ng'iroq qil", "", ignoreCase = true)
                .replace("qungiroq qil", "", ignoreCase = true)
                .replace("ga", "", ignoreCase = true)
                .trim()
                .ifEmpty { "Kontakt" }

            pendingAction = PendingAction(
                title = "Qo'ng'iroq",
                subtitle = "$who raqamiga qo'ng'iroq qilaymi?",
                onConfirm = {
                    val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                        data = Uri.parse("tel:")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(dialIntent)
                }
            )
            statusText = "TASDIQLASH KUTILMOQDA"
            return
        }

        // 3. Tezkor ilova ochish (bank himoyasi bilan)
        if (lower.contains("och")) {
            val appName = lower
                .replace("ni och", "")
                .replace("ochib ber", "")
                .replace("och", "")
                .trim()

            if (appName.contains("kamera")) {
                context.startActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
                val reply = "Kamera ochilmoqda!"
                messages.add(ChatMessage(reply, false, timeFormat.format(Date())))
                if (voiceEnabled) onSpeak(reply)
                return
            }
            if (appName.contains("sozlama")) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
                val reply = "Telefon sozlamalari ochilmoqda!"
                messages.add(ChatMessage(reply, false, timeFormat.format(Date())))
                if (voiceEnabled) onSpeak(reply)
                return
            }
            if (appName.isNotEmpty()) {
                val reply = JarvisSecurity.launchAppFast(context, appName)
                messages.add(ChatMessage(reply, false, timeFormat.format(Date())))
                statusText = "BUYRUQ BAJARILDI"
                if (voiceEnabled) onSpeak(reply)
                return
            }
        }

        // 4. Gemini AI javobi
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
                handleCommand(spoken)
            }
        }
    }

    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF06090F), Color(0xFF0B1220), Color(0xFF04060A))
    )

    Box(modifier = Modifier.fillMaxSize().background(bgBrush)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Top HUD Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x8811192A))
                    .border(1.dp, Color(0x55FFB703), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "J A R V I S",
                        color = Color(0xFFFFD166),
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "$statusText • $currentTime • BAT $batteryLevel%",
                        color = Color(0xFF00E5FF),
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

            // Golden Reactor
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp),
                contentAlignment = Alignment.Center
            ) {
                JarvisGoldenReactor(isThinking = isThinking)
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
                                .widthIn(max = 295.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (msg.isUser) Color(0x33FFB703) else Color(0x66111B2E))
                                .border(
                                    1.dp,
                                    if (msg.isUser) Color(0x88FFB703) else Color(0x5500E5FF),
                                    RoundedCornerShape(14.dp)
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
                                color = Color(0xFFF1F5F9),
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
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text("Jarvis'ga yozing...", color = Color(0xFF7B8FA6), fontSize = 13.sp)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(26.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFFFB703),
                        unfocusedBorderColor = Color(0x66FFB703),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color(0x660F172A),
                        unfocusedContainerColor = Color(0x550F172A)
                    ),
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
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
                        .background(Color(0xFF0F2640))
                        .border(1.5.dp, Color(0xFF00E5FF), CircleShape)
                ) {
                    Icon(Icons.Default.Mic, contentDescription = "Gapirish", tint = Color(0xFF00E5FF))
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = { handleCommand(inputText) },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFB703))
                ) {
                    Icon(Icons.Default.Send, contentDescription = "Yuborish", tint = Color(0xFF050811))
                }
            }
        }

        // Confirmation Card (Bekor / Ha)
        pendingAction?.let { action ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x88000000))
                    .padding(16.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF141B29))
                        .border(1.5.dp, Color(0xFFFFB703), RoundedCornerShape(20.dp))
                        .padding(18.dp)
                ) {
                    Text(action.title, color = Color(0xFFFFB703), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(action.subtitle, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { pendingAction = null },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Bekor", color = Color(0xFFFFD166))
                        }
                        Button(
                            onClick = {
                                action.onConfirm()
                                pendingAction = null
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFB703))
                        ) {
                            Text("Ha", color = Color(0xFF06090F), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Full Settings Dialog
    if (showSettings) {
        var tempKey by remember { mutableStateOf(apiKey) }
        val facts = remember(showSettings) { memory.getAllFacts() }

        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = Color(0xFF0D1424),
            title = {
                Text("Sozlamalar", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold)
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("Gemini API kaliti", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = tempKey,
                        onValueChange = { tempKey = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFFFB703),
                            unfocusedBorderColor = Color(0x55FFB703),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("\"Hey Jarvis\" fon xizmati", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("Bildirishnoma pardasida tayyor turadi", color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                        Switch(
                            checked = heyJarvisEnabled,
                            onCheckedChange = {
                                heyJarvisEnabled = it
                                prefs.edit().putBoolean("hey_jarvis", it).apply()
                                startForegroundServiceToggle(it)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Ruxsatlar holati", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    PermissionRow("Mikrofon", ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                    PermissionRow("Qo'ng'iroq", ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED)
                    PermissionRow("Kontaktlar", ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
                    PermissionRow("SMS", ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED)

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Xotira (${facts.size} ta)", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    if (facts.isEmpty()) {
                        Text("Hali hech narsa saqlanmagan. 'Eslab qol: ...' deb yozing.", color = Color(0xFF94A3B8), fontSize = 11.sp)
                    } else {
                        facts.values.forEach { v ->
                            Text("• $v", color = Color(0xFFE2E8F0), fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(onClick = {
                            memory.clearAll()
                            brain.refreshMemory()
                            showSettings = false
                        }) {
                            Text("Hammasini unutish", color = Color(0xFFFF6B6B), fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        apiKey = tempKey.trim()
                        prefs.edit().putString("gemini_api_key", apiKey).apply()
                        brain.refreshMemory()
                        showSettings = false
                        statusText = "SAQLANDI"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFB703))
                ) {
                    Text("Saqlash", color = Color(0xFF06090F), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("Yopish", color = Color(0xFF00E5FF))
                }
            }
        )
    }
}

@Composable
private fun PermissionRow(name: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, color = Color(0xFFE2E8F0), fontSize = 12.sp)
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = if (granted) Color(0xFF22C55E) else Color(0xFF64748B),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
fun JarvisGoldenReactor(isThinking: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "reactor")
    val angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (isThinking) 3000 else 10000, easing = LinearEasing)),
        label = "angle"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(if (isThinking) 550 else 1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    Canvas(modifier = Modifier.size(180.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f

        rotate(angle, pivot = center) {
            for (i in 0 until 40) {
                val rad = Math.toRadians((i * 9).toDouble())
                val startR = r * 0.80f
                val endR = r * if (i % 4 == 0) 0.97f else 0.88f
                drawLine(
                    color = if (i % 4 == 0) Color(0xFFFFD166) else Color(0x88FFB703),
                    start = Offset(center.x + (startR * cos(rad)).toFloat(), center.y + (startR * sin(rad)).toFloat()),
                    end = Offset(center.x + (endR * cos(rad)).toFloat(), center.y + (endR * sin(rad)).toFloat()),
                    strokeWidth = if (i % 4 == 0) 4f else 2f,
                    cap = StrokeCap.Round
                )
            }
        }

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color(0xFFFFD166), Color(0xFFFF8800), Color.Transparent),
                center = center,
                radius = r * 0.65f * pulse
            ),
            radius = r * 0.65f * pulse,
            center = center
        )

        drawArc(
            color = Color(0xFF00E5FF),
            startAngle = angle,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(center.x - r * 0.72f, center.y - r * 0.72f),
            size = Size(r * 1.44f, r * 1.44f),
            style = Stroke(width = 4f, cap = StrokeCap.Round)
        )
    }
}

private fun getBatteryLevel(context: Context): Int {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    return if (level >= 0 && scale > 0) (level * 100) / scale else 100
}
