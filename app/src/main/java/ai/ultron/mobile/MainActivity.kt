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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale("ta", "IN")
        }
        setContent { UltronScreen { text -> tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ultron") } }
    }
    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        AiClient.release()
        super.onDestroy()
    }
}

data class ChatMessage(val text: String, val fromUser: Boolean)

@Composable
fun UltronScreen(speak: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var ready by remember { mutableStateOf(AiClient.isModelReady(context)) }
    var status by remember { mutableStateOf(if (ready) "OFFLINE AI READY" else "OFFLINE COMMAND MODE") }
    var messages by remember { mutableStateOf(listOf(ChatMessage("Hello! I am ULTRON AI. No API key is needed. Download the local model to enable offline AI chat.", false))) }

    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        input = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty().ifBlank { input }
    }

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF050816), Color(0xFF151B35), Color(0xFF080B18))))
            .padding(16.dp)
    ) {
        Text("ULTRON AI", fontSize = 30.sp, color = Color(0xFF62E6FF))
        Text("PRIVATE • ON-DEVICE • NO API KEY", fontSize = 11.sp, color = Color.LightGray)
        Spacer(Modifier.height(8.dp))
        Text(status, color = Color(0xFF80E8B0), fontSize = 12.sp)

        if (!ready) {
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    if (!downloading) scope.launch {
                        downloading = true
                        status = "DOWNLOADING MODEL • WI-FI RECOMMENDED"
                        try {
                            AiClient.downloadModel(context) { done, total ->
                                if (total > 0) progress = done.toFloat() / total.toFloat()
                            }
                            ready = AiClient.isModelReady(context)
                            status = if (ready) "OFFLINE AI READY" else "MODEL DOWNLOAD INCOMPLETE"
                            if (ready) messages = messages + ChatMessage("Offline model installed. ULTRON can now run AI locally.", false)
                        } catch (e: Exception) {
                            status = "DOWNLOAD FAILED"
                            messages = messages + ChatMessage("Download failed: ${e.message}. Check internet and retry.", false)
                        } finally { downloading = false }
                    }
                },
                enabled = !downloading,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF176B87))
            ) { Text(if (downloading) "DOWNLOADING…" else "DOWNLOAD OFFLINE AI MODEL") }
            if (downloading) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text("${(progress * 100).toInt()}%", color = Color.LightGray, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(14.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(messages) { item ->
                Column(
                    Modifier.fillMaxWidth()
                        .background(if (item.fromUser) Color(0x664A5B83) else Color(0x55303C60), RoundedCornerShape(18.dp))
                        .padding(14.dp)
                ) {
                    Text(if (item.fromUser) "YOU" else "ULTRON", color = Color(0xFF62E6FF), fontSize = 12.sp)
                    Spacer(Modifier.height(5.dp))
                    Text(item.text, color = Color.White, fontSize = 15.sp)
                }
            }
        }
        if (loading) Text("ULTRON is thinking on your phone…", color = Color(0xFF62E6FF))

        OutlinedTextField(
            value = input, onValueChange = { input = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Ask ULTRON anything…") }, shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF62E6FF), unfocusedBorderColor = Color.Gray
            )
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN")
                    }
                    try { speech.launch(intent) }
                    catch (_: Exception) { messages = messages + ChatMessage("Speech recognition is unavailable.", false) }
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF343E62))
            ) { Text("VOICE") }
            Button(
                onClick = {
                    val question = input.trim()
                    if (question.isNotEmpty() && !loading) {
                        input = ""
                        messages = messages + ChatMessage(question, true)
                        scope.launch {
                            loading = true
                            try {
                                val answer = AiClient.ask(context, question)
                                messages = messages + ChatMessage(answer, false)
                                speak(answer)
                            } catch (e: Exception) {
                                messages = messages + ChatMessage("Local AI error: ${e.message}", false)
                            }
                            loading = false
                        }
                    }
                },
                modifier = Modifier.weight(1f), enabled = !loading,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF176B87))
            ) { Text("SEND") }
        }
    }
}
