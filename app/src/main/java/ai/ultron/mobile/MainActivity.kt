
package ai.ultron.mobile

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var speaker: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        speaker = TextToSpeech(this) {
            speaker?.language = Locale.US
        }

        setContent {
            UltronScreen(
                speak = { text ->
                    speaker?.speak(
                        text,
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        "ultron_reply"
                    )
                }
            )
        }
    }

    override fun onDestroy() {
        speaker?.stop()
        speaker?.shutdown()
        super.onDestroy()
    }
}

data class ChatMessage(
    val text: String,
    val fromUser: Boolean
)

@Composable
fun UltronScreen(speak: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var messages by remember {
        mutableStateOf(
            listOf(
                ChatMessage(
                    "Hello! I am ULTRON AI. How can I help you?",
                    false
                )
            )
        )
    }

    val scope = rememberCoroutineScope()

    val speechLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            val spoken = result.data
                ?.getStringArrayListExtra(
                    RecognizerIntent.EXTRA_RESULTS
                )
                ?.firstOrNull()

            if (!spoken.isNullOrBlank()) {
                input = spoken
            }
        }

    val background = Brush.verticalGradient(
        listOf(
            Color(0xFF050816),
            Color(0xFF151B35),
            Color(0xFF080B18)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .padding(16.dp)
    ) {
        Text(
            "ULTRON AI",
            fontSize = 30.sp,
            color = Color(0xFF62E6FF)
        )

        Text(
            "YOUR PERSONAL AI ASSISTANT",
            fontSize = 11.sp,
            color = Color.LightGray
        )

        Spacer(Modifier.height(20.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messages) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (item.fromUser)
                                Color(0x664A5B83)
                            else
                                Color(0x55303C60),
                            RoundedCornerShape(18.dp)
                        )
                        .padding(16.dp)
                ) {
                    Text(
                        if (item.fromUser) "YOU" else "ULTRON",
                        color = Color(0xFF62E6FF),
                        fontSize = 12.sp
                    )

                    Spacer(Modifier.height(6.dp))

                    Text(
                        item.text,
                        color = Color.White,
                        fontSize = 16.sp
                    )
                }
            }
        }

        if (loading) {
            Text(
                "ULTRON is thinking...",
                color = Color(0xFF62E6FF)
            )
        }

        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text("Ask ULTRON anything...")
            },
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF62E6FF),
                unfocusedBorderColor = Color.Gray
            )
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    val intent = Intent(
                        RecognizerIntent.ACTION_RECOGNIZE_SPEECH
                    ).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE,
                            "en-IN"
                        )
                    }

                    try {
                        speechLauncher.launch(intent)
                    } catch (_: Exception) {
                        messages = messages + ChatMessage(
                            "Speech recognition is unavailable on this device.",
                            false
                        )
                    }
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF343E62)
                )
            ) {
                Text("VOICE")
            }

            Button(
                onClick = {
                    val question = input.trim()

                    if (question.isNotEmpty() && !loading) {
                        input = ""
                        messages = messages + ChatMessage(
                            question,
                            true
                        )

                        scope.launch {
                            loading = true

                            try {
                                val answer = AiClient.ask(question)
                                messages = messages + ChatMessage(
                                    answer,
                                    false
                                )
                                speak(answer)
                            } catch (e: Exception) {
                                messages = messages + ChatMessage(
                                    "Error: ${e.message}",
                                    false
                                )
                            }

                            loading = false
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !loading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF176B87)
                )
            ) {
                Text("SEND")
            }
        }
    }
}

