package com.example.myspatialapp.paa0abb86

import com.example.myspatialapp.paa0abb86.content.fetchSceneResult
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Live DeepSeek connectivity test. It sends one real request using the key
 * injected into BuildConfig from local.properties.
 *
 * The prompt is passed with `-PscenePrompt=...` (scripts/run-llm-live-test.sh
 * prompts for it in the terminal).
 */
class SceneLlmLiveTest {
    @Test
    fun generateSceneFromDeepSeek() = runBlocking {
        val prompt = System.getProperty("scenePrompt")?.takeIf { it.isNotBlank() }
        assumeTrue(
            "Live DeepSeek test skipped: pass -PscenePrompt=... or use scripts/run-llm-live-test.sh.",
            prompt != null,
        )
        val livePrompt = prompt ?: return@runBlocking

        println("=== DeepSeek live scene test ===")
        println("Prompt: $livePrompt")

        val result = fetchSceneResult(livePrompt)
            ?: throw AssertionError(
                "DeepSeek request failed. Check the SceneLlmClient log line for the HTTP status or exception."
            )

        println("=== Raw JSON returned by DeepSeek ===")
        println(result.rawJson)

        val scene = result.scene
            ?: throw AssertionError("The returned JSON could not be parsed into DynamicScene.")

        println("=== Parsed DynamicScene (${scene.elements.size} elements) ===")
        scene.elements.forEachIndexed { index, element ->
            val red = (element.color.red * 255f).roundToInt()
            val green = (element.color.green * 255f).roundToInt()
            val blue = (element.color.blue * 255f).roundToInt()
            println(
                "[$index] shape=${element.shape} color=#%02X%02X%02X x=%.3f y=%.3f z=%.3f scale=%.3f"
                    .format(red, green, blue, element.x, element.y, element.z, element.scale)
            )
        }
    }
}
