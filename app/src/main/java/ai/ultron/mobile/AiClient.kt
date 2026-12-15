package ai.ultron.mobile

import android.content.Context
import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import dev.ffmpegkit.llama.LlamaModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AiClient {
    private const val MODEL_FILE = "qwen2.5-0.5b-instruct-q4_k_m.gguf"
    private const val MODEL_URL =
        "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf"

    private val mutex = Mutex()
    @Volatile private var loaded: LlamaModel? = null

    fun modelFile(context: Context) = File(File(context.filesDir, "models"), MODEL_FILE)
    fun isModelReady(context: Context) = modelFile(context).exists() && modelFile(context).length() > 100_000_000L

    suspend fun downloadModel(context: Context, progress: (Long, Long) -> Unit) =
        withContext(Dispatchers.IO) {
            val target = modelFile(context)
            if (isModelReady(context)) return@withContext
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, "$MODEL_FILE.part")
            val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 60000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ULTRON-AI")
            }
            try {
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Model download HTTP ${connection.responseCode}")
                }
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    temp.outputStream().buffered().use { output ->
                        val buffer = ByteArray(65536)
                        var countTotal = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            countTotal += count
                            progress(countTotal, total)
                        }
                    }
                }
                if (temp.length() < 100_000_000L) throw IllegalStateException("Downloaded model file is incomplete")
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
            } catch (e: Exception) {
                temp.delete()
                throw e
            } finally {
                connection.disconnect()
            }
        }

    suspend fun ask(context: Context, prompt: String): String = mutex.withLock {
        val file = modelFile(context)
        if (!file.exists()) return@withLock basicOfflineReply(prompt)

        var model = loaded
        if (model == null || !model.isLoaded) {
            model = Llama.loadModel(
                file.absolutePath,
                LlamaConfig(
                    contextSize = 512,
                    threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4),
                    gpuLayers = 0,
                    temperature = 0.65f
                )
            )
            loaded = model
        }
        Llama.complete(
            model = model,
            prompt = prompt,
            systemPrompt = "You are ULTRON, a concise and helpful Android assistant. Reply in the same language as the user. You can speak Tamil and English. Do not claim to perform actions you cannot perform.",
            maxTokens = 128
        ).text.trim().ifBlank { "Please try asking in a different way." }
    }

    private fun basicOfflineReply(raw: String): String {
        val q = raw.trim().lowercase(Locale.ROOT)
        return when {
            q in listOf("hi", "hello", "hey", "வணக்கம்", "vanakkam") ->
                "Vanakkam! I am ULTRON. Download the offline AI model to enable local intelligent chat."
            q.contains("time") || q.contains("நேரம்") ->
                "Phone time: " + SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            q == "date" || q.contains("today") || q.contains("தேதி") ->
                "Today: " + SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()).format(Date())
            q == "help" || q.contains("உதவி") ->
                "I can answer basic time and date questions now. Download the on-device model for offline AI chat."
            else ->
                "Offline command mode is active. Download the local AI model (about 400 MB or more) to answer general questions. No API key or subscription is required."
        }
    }

    fun release() {
        loaded?.let { Llama.releaseModel(it) }
        loaded = null
    }
}
