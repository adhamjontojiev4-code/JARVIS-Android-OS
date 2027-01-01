package com.adham.jarvis

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val brain = JarvisBrain(this)

        setContent {
            JarvisMainScreen(brain = brain)
        }
    }
}

@Composable
fun JarvisMainScreen(brain: JarvisBrain) {
    val scope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("Tayyorman") }
    var responseText by remember { mutableStateOf("Salom, Adham! Qanday yordam bera olaman?") }
    var isSpeaking by remember { mutableStateOf(false) }

    // Tasdiqlash kartasi (qo'ng'iroq/SMS uchun)
    var showConfirmCard by remember { mutableStateOf(false) }
    var confirmTarget by remember { mutableStateOf("") }

    // Sozlamalar oynasi (Gemini API kaliti uchun)
    var showSettings by remember { mutableStateOf(false) }
    var apiKeyInput by remember { mutableStateOf(brain.getApiKey()) }

    val bgDark = Color(0xFF0A0A0E)
    val goldAccent = Color(0xFFFFC107)
    val orangeGlow = Color(0xFFFF6D00)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgDark)
            .padding(20.dp)
    ) {
        // 1. Yuqori panel
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "J A R V I S",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1A1A22))
                        .border(1.dp, goldAccent.copy(alpha = 0.5f), CircleShape)
                        .clickable { showSettings = !showSettings },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "⚙", color = goldAccent, fontSize = 18.sp)
                }
            }
        }

        // 2. Markaziy Olovli-Oltin Sfera va Status
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            JarvisEnergyOrb(isActive = isSpeaking, gold = goldAccent, orange = orangeGlow)
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = statusText,
                color = goldAccent,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF141824))
                    .padding(16.dp)
            ) {
                Text(
                    text = responseText,
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            }
        }

        // 3. Pastki yozish paneli
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Jarvis'ga yozing...", color = Color.Gray) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = goldAccent,
                    unfocusedBorderColor = Color.DarkGray,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color(0xFF14141A),
                    unfocusedContainerColor = Color(0xFF14141A)
                ),
                singleLine = true
            )

            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(goldAccent)
                    .clickable {
                        val query = inputText.trim()
                        if (query.isNotEmpty()) {
                            inputText = ""
                            statusText = "Bajarilmoqda..."
                            isSpeaking = true

                            val fastResult = brain.tryFastCommand(query)
                            if (fastResult != null) {
                                if (fastResult.startsWith("CONFIRM_CALL:")) {
                                    confirmTarget = query
                                    showConfirmCard = true
                                    statusText = "Tasdiqlang"
                                    responseText = "Qo'ng'iroq qilishni tasdiqlaysizmi?"
                                } else {
                                    responseText = fastResult
                                    statusText = "Gapiryapman"
                                }
                                isSpeaking = false
                            } else {
                                scope.launch {
                                    val aiReply = brain.askGemini(query)
                                    responseText = aiReply
                                    statusText = "Gapiryapman"
                                    isSpeaking = false
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(text = "➤", color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 4. Qo'ng'iroqni tasdiqlash kartasi (Bekor / Ha)
        if (showConfirmCard) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF1A1E29))
                    .border(1.dp, goldAccent.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(text = "Qo'ng'iroq", color = goldAccent, fontSize = 14.sp)
                    Text(text = confirmTarget, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                showConfirmCard = false
                                statusText = "Bekor qilindi"
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Text("Bekor", color = Color.White)
                        }
                        Button(
                            onClick = {
                                showConfirmCard = false
                                responseText = "Qo'ng'iroq boshlanmoqda..."
                                statusText = "Bajarildi"
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = goldAccent)
                        ) {
                            Text("Ha", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 5. Gemini API kaliti sozlamalari
        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                containerColor = Color(0xFF1A1A22),
                title = { Text("Gemini API kaliti", color = Color.White) },
                text = {
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        placeholder = { Text("AIza...", color = Color.Gray) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            brain.saveApiKey(apiKeyInput)
                            showSettings = false
                            responseText = "Gemini API kaliti saqlandi!"
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = goldAccent)
                    ) {
                        Text("Saqlash", color = Color.Black)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSettings = false }) {
                        Text("Yopish", color = Color.Gray)
                    }
                }
            )
        }
    }
}

@Composable
fun JarvisEnergyOrb(isActive: Boolean, gold: Color, orange: Color) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = if (isActive) 1.12f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isActive) 600 else 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    Canvas(modifier = Modifier.size(220.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = (size.minDimension / 3f) * pulse

        // Tashqi radar chiziqlari
        val bars = 48
        for (i in 0 until bars) {
            val angleRad = Math.toRadians((i * (360.0 / bars) + rotation))
            val startR = radius + 16f
            val endR = startR + if (i % 3 == 0 && isActive) 24f else 12f
            val start = Offset(
                center.x + (startR * cos(angleRad)).toFloat(),
                center.y + (startR * sin(angleRad)).toFloat()
            )
            val end = Offset(
                center.x + (endR * cos(angleRad)).toFloat(),
                center.y + (endR * sin(angleRad)).toFloat()
            )
            drawLine(color = gold.copy(alpha = 0.7f), start = start, end = end, strokeWidth = 3f)
        }

        // Ichki olovli-oltin sfera
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, gold, orange, Color.Transparent),
                center = center,
                radius = radius * 1.3f
            ),
            radius = radius * 1.3f,
            center = center
        )
    }
}
