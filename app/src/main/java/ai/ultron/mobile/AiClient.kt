
package ai.ultron.mobile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

object AiClient {

    private const val API_URL =
        "https://api.openai.com/v1/chat/completions"

    // Add your own API key here for private testing only.
    private const val API_KEY = "YOUR_API_KEY_HERE"

    private const val MODEL = "gpt-4o-mini"

    private val client = OkHttpClient()

    suspend fun ask(question: String): String =
        withContext(Dispatchers.IO) {

            require(API_KEY != "YOUR_API_KEY_HERE") {
                "Add your AI API key in AiClient.kt first."
            }

            val requestJson = JSONObject().apply {
                put("model", MODEL)
                put(
                    "messages",
                    org.json.JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", question)
                        }
                    )
                )
            }

            val body = requestJson.toString().toRequestBody(
                "application/json".toMediaType()
            )

            val request = Request.Builder()
                .url(API_URL)
                .addHeader("Authorization", "Bearer $API_KEY")
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->

                val result = response.body?.string().orEmpty()

                if (!response.isSuccessful) {
                    throw Exception("API error ${response.code}: $result")
                }

                JSONObject(result)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }
        }
}

