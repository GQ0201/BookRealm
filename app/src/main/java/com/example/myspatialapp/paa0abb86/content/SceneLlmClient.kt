package com.example.myspatialapp.paa0abb86.content

import android.util.Log
import com.example.myspatialapp.paa0abb86.BuildConfig
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.pico.spatial.core.math.Color4
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private const val TAG = "SceneLlmClient"

// DeepSeek official OpenAI-compatible chat completions endpoint.
private const val LLM_ENDPOINT = "https://api.deepseek.com/chat/completions"
private const val LLM_MODEL = "deepseek-chat"

// The key is injected from local.properties via BuildConfig (see app/build.gradle.kts).
private const val MAX_ELEMENTS = 24

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
}

private val gson = Gson()

enum class SceneShape {
    SPHERE,
    CONE,
    BOX,
    CYLINDER,
}

data class DynamicSceneElement(
    val shape: SceneShape,
    val color: Color4,
    val x: Float,
    val y: Float,
    val z: Float,
    val scale: Float,
)

data class DynamicScene(
    val elements: List<DynamicSceneElement>,
)

private data class ChatMessage(val role: String, val content: String)

private data class ChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Float,
    @SerializedName("max_tokens") val maxTokens: Int,
    val stream: Boolean,
    @SerializedName("response_format") val responseFormat: ResponseFormat,
)

private data class ResponseFormat(val type: String)

private data class ChatChoice(val message: ChatMessageResponse?)

private data class ChatMessageResponse(val content: String?)

private data class ChatCompletionResponse(val choices: List<ChatChoice>?)

private data class SceneDto(val elements: List<ElementDto>?)

private data class ElementDto(
    val shape: String?,
    val color: String?,
    val x: Float?,
    val y: Float?,
    val z: Float?,
    val scale: Float?,
)

private val SYSTEM_PROMPT = """
    You generate small 3D scenes for a children's book app.
    Reply with ONLY a JSON object, no markdown fences and no explanations.
    Required JSON shape:
    {"elements":[{"shape":"sphere|cone|box|cylinder","color":"#RRGGBB","x":0.0,"y":0.1,"z":0.0,"scale":1.0}]}
    Rules:
    - 1 to $MAX_ELEMENTS elements.
    - Coordinates are meters, +Y is up, and the scene is centered at the origin.
    - x and z must be between -0.4 and 0.4; y must be between 0 and 0.8.
    - scale must be between 0.5 and 2.0.
    - color must be a hex RGB string such as "#4CAF50".
    - Choose shapes and colors that match the user's description.
""".trimIndent()

internal data class LlmSceneResult(
    val rawJson: String,
    val scene: DynamicScene?,
)

/**
 * Calls an OpenAI-compatible chat completions endpoint and parses the returned
 * JSON into [DynamicScene].
 *
 * Runs on [Dispatchers.IO]. Returns null on any network, HTTP or JSON parsing
 * failure so the caller can fall back to [mockAIGeneration] without crashing.
 */
suspend fun fetchSceneFromLLM(prompt: String): DynamicScene? =
    fetchSceneResult(prompt)?.scene

/**
 * Same request as [fetchSceneFromLLM], but also returns the raw model JSON so
 * the live unit test can print it next to the parsed [DynamicScene].
 */
internal suspend fun fetchSceneResult(prompt: String): LlmSceneResult? =
    withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.DEEPSEEK_API_KEY
        if (apiKey.isBlank()) {
            Log.w(TAG, "DEEPSEEK_API_KEY is missing in local.properties")
            return@withContext null
        }

        try {
            val requestJson = gson.toJson(
                ChatRequest(
                    model = LLM_MODEL,
                    messages = listOf(
                        ChatMessage(role = "system", content = SYSTEM_PROMPT),
                        ChatMessage(role = "user", content = prompt),
                    ),
                    temperature = 0.4f,
                    maxTokens = 1024,
                    stream = false,
                    responseFormat = ResponseFormat(type = "json_object"),
                )
            )
            val request = Request.Builder()
                .url(LLM_ENDPOINT)
                .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
                .addHeader("Authorization", "Bearer $apiKey")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "LLM request failed with HTTP ${response.code}")
                    return@withContext null
                }
                val body = response.body?.string() ?: return@withContext null
                val rawJson = extractCompletionContent(body) ?: return@withContext null
                LlmSceneResult(
                    rawJson = rawJson,
                    scene = parseSceneJson(rawJson),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "LLM request failed: ${e.message}")
            null
        }
    }

private fun extractCompletionContent(body: String): String? {
    val completion = runCatching {
        gson.fromJson(body, ChatCompletionResponse::class.java)
    }.getOrNull() ?: return null
    return completion.choices?.firstOrNull()?.message?.content
}

private fun parseSceneJson(raw: String): DynamicScene? {
    val json = stripCodeFence(raw)
    val dto = runCatching {
        gson.fromJson(json, SceneDto::class.java)
    }.getOrNull() ?: return null
    val elements = dto.elements.orEmpty()
        .mapNotNull { it.toElement() }
        .take(MAX_ELEMENTS)
    if (elements.isEmpty()) return null
    return DynamicScene(elements)
}

private fun ElementDto.toElement(): DynamicSceneElement? {
    val elementColor = parseHexColor(color ?: return null) ?: return null
    val elementShape = parseShape(shape ?: return null) ?: return null
    val px = x?.takeIf { it.isFinite() } ?: return null
    val py = y?.takeIf { it.isFinite() } ?: return null
    val pz = z?.takeIf { it.isFinite() } ?: return null
    val elementScale = (scale ?: 1f).takeIf { it.isFinite() } ?: 1f

    return DynamicSceneElement(
        shape = elementShape,
        color = elementColor,
        x = px.coerceIn(-2f, 2f),
        y = py.coerceIn(-1f, 2f),
        z = pz.coerceIn(-2f, 2f),
        scale = elementScale.coerceIn(0.2f, 3f),
    )
}

private fun parseShape(value: String): SceneShape? =
    when (value.trim().lowercase()) {
        "sphere" -> SceneShape.SPHERE
        "cone" -> SceneShape.CONE
        "box", "cube" -> SceneShape.BOX
        "cylinder" -> SceneShape.CYLINDER
        else -> null
    }

private fun parseHexColor(value: String): Color4? {
    val hex = value.trim().removePrefix("#")
    if (hex.length != 6 && hex.length != 8) return null
    val argb = hex.toLongOrNull(16) ?: return null
    val red = ((argb shr 16) and 0xFF) / 255f
    val green = ((argb shr 8) and 0xFF) / 255f
    val blue = (argb and 0xFF) / 255f
    val alpha = if (hex.length == 8) ((argb shr 24) and 0xFF) / 255f else 1f
    return Color4(red, green, blue, alpha)
}

private fun stripCodeFence(raw: String): String =
    raw.trim()
        .removePrefix("```json")
        .removePrefix("```JSON")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()
