package com.example.myspatialapp.paa0abb86.content

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ParticleComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.particle.ParticleBlendingMode
import com.pico.spatial.core.ecs.particle.ParticleColorVaryingProperty
import com.pico.spatial.core.ecs.particle.ParticleEmissionLocation
import com.pico.spatial.core.ecs.particle.ParticleEmitterShape
import com.pico.spatial.core.ecs.particle.ParticleEmitterShapeType
import com.pico.spatial.core.ecs.particle.ParticleMaterialType
import com.pico.spatial.core.ecs.particle.ParticleVaryingPropertyType
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material as WindowMaterial
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

internal const val SCENE_WINDOW_ID = "SceneWindow"
internal const val SCENE_ARG_NAME = "sceneName"
internal const val SCENE_ARG_BOOK = "bookName"

// Launcher container id declared in AndroidManifest (pico.spatial.windowcontainer.id).
private const val DEFAULT_WINDOW_ID = "YourPlanarWindowContainer"

// Only this book/scene pair is built so far; every other combination shows
// the "under construction" placeholder.
private const val BUILT_BOOK = "透明的红萝卜"
private const val BUILT_SCENE = "大槐树"

// Oblique diorama look: the grass slab is tilted up toward the viewer while
// the generated elements stay upright.
private const val DIORAMA_PITCH_RAD = 0.96f // ~55 degrees
private const val DIORAMA_YAW_RAD = 0.35f // ~20 degrees
private const val GOLDEN_ANGLE = 2.3999632f

private val SCENE_START_POSITION = Vector3(0f, -0.10f, 0f)
private val SCENE_APPROACH_POSITION = Vector3(0f, -0.08f, 0.10f)
private val SCENE_APPROACH_SCALE = Vector3(1.15f, 1.15f, 1.15f)

enum class SceneElementType {
    SPHERE,
    CONE,
    BOX,
}

data class DynamicSceneData(
    val mainColor: Color4,
    val elementCount: Int,
    val elementType: SceneElementType,
)

private val BASE_SCENE_DATA = DynamicSceneData(
    mainColor = Color4(0.42f, 0.52f, 0.72f, 1f),
    elementCount = 7,
    elementType = SceneElementType.BOX,
)

private val GENERATED_GROUND_COLOR = Color4(0.16f, 0.30f, 0.18f, 1f)

private enum class SceneArchetype {
    BIG_TREE,
    VILLAGE_GATE,
    HOUSE,
}

private fun archetypeFor(sceneName: String?): SceneArchetype = when (sceneName) {
    "村口" -> SceneArchetype.VILLAGE_GATE
    "民房" -> SceneArchetype.HOUSE
    else -> SceneArchetype.BIG_TREE
}

private sealed interface SceneContent {
    data class Structured(val archetype: SceneArchetype) : SceneContent
    data class Mock(val data: DynamicSceneData) : SceneContent
    data class Generated(val scene: DynamicScene) : SceneContent
}

enum class SceneParticleType {
    NONE,
    LEAVES,
    FIREFLIES,
    DUST,
    SMOKE,
}

enum class MaterialStyle {
    PBR,
    UNLIT,
    TRANSLUCENT,
}

/**
 * A small render-rule preset: lighting temperature/direction, shadows,
 * background fog color, particle flavor and the material style applied to
 * generated geometry.
 */
data class RenderPreset(
    val name: String,
    val lightColor: Color4,
    val lightIntensity: Float,
    val lightDirection: EulerAngles,
    val castsShadows: Boolean,
    val fogColor: Color4,
    val fogOpacity: Float,
    val particleType: SceneParticleType,
    val materialStyle: MaterialStyle,
)

private val FOREST_PRESET = RenderPreset(
    name = "forest",
    lightColor = Color4(1.0f, 0.92f, 0.76f, 1f),
    lightIntensity = 1.6f,
    lightDirection = EulerAngles(-0.78f, 0.5f, 0f),
    castsShadows = true,
    fogColor = Color4(0.72f, 0.84f, 0.62f, 1f),
    fogOpacity = 0.14f,
    particleType = SceneParticleType.LEAVES,
    materialStyle = MaterialStyle.PBR,
)

private val WATER_PRESET = RenderPreset(
    name = "water",
    lightColor = Color4(0.72f, 0.86f, 1.0f, 1f),
    lightIntensity = 1.2f,
    lightDirection = EulerAngles(-0.6f, -0.4f, 0f),
    castsShadows = true,
    fogColor = Color4(0.55f, 0.75f, 0.92f, 1f),
    fogOpacity = 0.18f,
    particleType = SceneParticleType.DUST,
    materialStyle = MaterialStyle.TRANSLUCENT,
)

private val NIGHT_PRESET = RenderPreset(
    name = "night",
    lightColor = Color4(0.62f, 0.74f, 1.0f, 1f),
    lightIntensity = 0.8f,
    lightDirection = EulerAngles(-1.0f, 0.3f, 0f),
    castsShadows = true,
    fogColor = Color4(0.05f, 0.07f, 0.16f, 1f),
    fogOpacity = 0.32f,
    particleType = SceneParticleType.FIREFLIES,
    materialStyle = MaterialStyle.PBR,
)

private val FIRE_PRESET = RenderPreset(
    name = "fire",
    lightColor = Color4(1.0f, 0.55f, 0.25f, 1f),
    lightIntensity = 1.8f,
    lightDirection = EulerAngles(-0.9f, 0.2f, 0f),
    castsShadows = true,
    fogColor = Color4(0.35f, 0.12f, 0.06f, 1f),
    fogOpacity = 0.20f,
    particleType = SceneParticleType.DUST,
    materialStyle = MaterialStyle.PBR,
)

private val VILLAGE_PRESET = RenderPreset(
    name = "village",
    lightColor = Color4(1.0f, 0.86f, 0.66f, 1f),
    lightIntensity = 1.5f,
    lightDirection = EulerAngles(-0.7f, 0.6f, 0f),
    castsShadows = true,
    fogColor = Color4(0.86f, 0.78f, 0.65f, 1f),
    fogOpacity = 0.16f,
    particleType = SceneParticleType.SMOKE,
    materialStyle = MaterialStyle.PBR,
)

private val HOME_PRESET = RenderPreset(
    name = "home",
    lightColor = Color4(1.0f, 0.82f, 0.60f, 1f),
    lightIntensity = 1.4f,
    lightDirection = EulerAngles(-0.75f, -0.5f, 0f),
    castsShadows = true,
    fogColor = Color4(0.90f, 0.80f, 0.64f, 1f),
    fogOpacity = 0.15f,
    particleType = SceneParticleType.SMOKE,
    materialStyle = MaterialStyle.PBR,
)

private val DEFAULT_PRESET = RenderPreset(
    name = "default",
    lightColor = Color4(0.95f, 0.96f, 1.0f, 1f),
    lightIntensity = 1.3f,
    lightDirection = EulerAngles(-0.9f, 0.4f, 0f),
    castsShadows = true,
    fogColor = Color4(0.82f, 0.86f, 0.92f, 1f),
    fogOpacity = 0.12f,
    particleType = SceneParticleType.DUST,
    materialStyle = MaterialStyle.PBR,
)

/**
 * Picks a [RenderPreset] from the user prompt keywords, falling back to the
 * colors of the generated scene content.
 */
private fun selectRenderPreset(
    prompt: String,
    content: SceneContent? = null,
    sceneName: String? = null,
): RenderPreset {
    when (content) {
        is SceneContent.Structured -> return when (content.archetype) {
            SceneArchetype.BIG_TREE -> FOREST_PRESET
            SceneArchetype.VILLAGE_GATE -> VILLAGE_PRESET
            SceneArchetype.HOUSE -> HOME_PRESET
        }
        is SceneContent.Generated -> {
            // User prompt keywords win (night is checked before fire so that
            // "萤火虫" is not mistaken for "火").
            matchPresetKeywords(prompt)?.let { return it }
            val colorHints = buildString {
                content.scene.elements.take(8).forEach { appendColorHint(it.color) }
            }
            matchPresetKeywords(colorHints)?.let { return it }
        }
        is SceneContent.Mock -> {
            matchPresetKeywords(prompt)?.let { return it }
            val colorHints = buildString {
                append(content.data.elementType.name)
                appendColorHint(content.data.mainColor)
            }
            matchPresetKeywords(colorHints)?.let { return it }
        }
        null -> Unit
    }
    if (!sceneName.isNullOrBlank()) {
        matchPresetKeywords(sceneName)?.let { return it }
    }
    return matchPresetKeywords(prompt) ?: DEFAULT_PRESET
}

private fun matchPresetKeywords(text: String): RenderPreset? = when {
    listOf("村口", "村庄", "村子", "炊烟").any { text.contains(it) } -> VILLAGE_PRESET
    listOf("民房", "房屋", "小屋", "房子", "屋顶").any { text.contains(it) } -> HOME_PRESET
    listOf("夜", "星空", "星", "月", "萤火虫", "黑暗", "暗").any { text.contains(it) } ->
        NIGHT_PRESET
    listOf("火", "红", "危险", "焰", "燃烧").any { text.contains(it) } -> FIRE_PRESET
    listOf("河", "水", "湖", "海", "溪", "雨", "浪", "瀑布").any { text.contains(it) } ->
        WATER_PRESET
    listOf("树", "森林", "绿", "春", "木", "叶", "林", "草", "槐").any { text.contains(it) } ->
        FOREST_PRESET
    else -> null
}

private fun StringBuilder.appendColorHint(color: Color4) {
    val r = color.red
    val g = color.green
    val b = color.blue
    when {
        r > g && r > b && r > 0.45f -> append(" 红")
        g > r && g > b -> append(" 绿")
        b > r && b > g -> append(" 蓝 水")
        (r + g + b) < 0.5f -> append(" 暗 夜")
    }
}

/**
 * Local stand-in for the future AI scene parser. Keyword matching decides the
 * main color, element count and element type. Unmatched text keeps the current
 * scene parameters through [fallback].
 */
internal fun mockAIGeneration(
    inputText: String,
    fallback: DynamicSceneData = BASE_SCENE_DATA,
): DynamicSceneData {
    val text = inputText.trim()
    return when {
        listOf("绿色", "春天", "树").any { text.contains(it) } -> DynamicSceneData(
            mainColor = Color4(0.24f, 0.62f, 0.28f, 1f),
            elementCount = 16,
            elementType = SceneElementType.SPHERE,
        )
        listOf("红色", "危险", "火").any { text.contains(it) } -> DynamicSceneData(
            mainColor = Color4(0.85f, 0.22f, 0.10f, 1f),
            elementCount = 10,
            elementType = SceneElementType.CONE,
        )
        else -> fallback
    }
}

/**
 * Content of the scene Volumetric window. Built scenes start with their scene;
 * every scene (built or pending) exposes the chat panel so the user can
 * generate scenery by talking to the model.
 */
@Composable
fun SceneVolumetricContent(sceneName: String?, bookName: String?) {
    val isBuilt = bookName == BUILT_BOOK
    SceneWindow(bookName = bookName, sceneName = sceneName, isBuilt = isBuilt)
}

private data class ChatEntry(val role: String, val text: String)

@Composable
private fun SceneWindow(bookName: String?, sceneName: String?, isBuilt: Boolean) {
    // Keep the shared session flag in sync with this window's lifecycle: when
    // the volumetric window closes (back button or system close) the planar
    // page window is restored and its content becomes visible again.
    DisposableEffect(sceneName, bookName) {
        SceneWindowSession.isOpen = true
        onDispose {
            SceneWindowSession.isOpen = false
        }
    }

    var sceneContent by remember {
        mutableStateOf<SceneContent?>(
            if (isBuilt) SceneContent.Structured(archetypeFor(sceneName)) else null
        )
    }
    var lastPrompt by remember {
        mutableStateOf(sceneName.orEmpty().ifBlank { BUILT_SCENE })
    }
    var inputText by remember { mutableStateOf("") }
    var messages by remember {
        mutableStateOf(
            listOf(
                ChatEntry(
                    role = "assistant",
                    text = if (isBuilt) {
                        "你好,我是书中境生成助手。描述你想要的场景,我来生成。"
                    } else {
                        "这个场景还没有建设。描述你想象中的画面,我来生成。"
                    },
                )
            )
        )
    }
    var isLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun sendMessage() {
        val text = inputText.trim()
        if (text.isEmpty() || isLoading) return
        inputText = ""
        lastPrompt = text
        messages = messages + ChatEntry(role = "user", text = text)
        isLoading = true
        scope.launch {
            try {
                val result = fetchSceneFromLLM(text)
                if (result != null) {
                    sceneContent = SceneContent.Generated(result)
                    messages = messages + ChatEntry(
                        role = "assistant",
                        text = "已生成 ${result.elements.size} 个元素的场景。",
                    )
                } else {
                    sceneContent = SceneContent.Structured(archetypeFor(sceneName))
                    messages = messages + ChatEntry(
                        role = "assistant",
                        text = "模型暂时不可用,已展示本地预设场景。",
                    )
                }
            } finally {
                isLoading = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val content = sceneContent
        if (content == null) {
            PendingSceneInfo(bookName = bookName, sceneName = sceneName)
        } else {
            // Rebuilding the keyed subtree swaps the whole generated scene.
            key(content) {
                DynamicSceneView(
                    content = content,
                    prompt = lastPrompt,
                    sceneName = sceneName,
                )
            }
        }

        SceneBackButton(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp)
                .clip(RoundedCornerShape(16.dp))
                .backgroundMaterial(style = WindowMaterial.Regular)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            messages.takeLast(4).forEach { entry ->
                Text(
                    text = if (entry.role == "user") "你:${entry.text}" else "助手:${entry.text}",
                    fontSize = 18.sp,
                    color = if (entry.role == "user") {
                        PicoTheme.colorScheme.labelPrimary
                    } else {
                        PicoTheme.colorScheme.labelSecondary
                    },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("描述你想要的场景...") },
                )
                Button(
                    onClick = { sendMessage() },
                    enabled = !isLoading,
                ) {
                    Text(if (isLoading) "生成中..." else "发送")
                }
            }
        }
    }
}

/**
 * Placeholder for books/scenes that have not been built yet.
 */
@Composable
private fun PendingSceneInfo(bookName: String?, sceneName: String?) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .backgroundMaterial(style = WindowMaterial.Regular)
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "场景待建设",
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = PicoTheme.colorScheme.labelPrimary,
            )
            Text(
                text = "《${bookName.orEmpty()}》· ${sceneName.orEmpty()}",
                fontSize = 20.sp,
                color = PicoTheme.colorScheme.labelSecondary,
            )
            Text(
                text = "在下方告诉助手你想要的画面",
                fontSize = 16.sp,
                color = PicoTheme.colorScheme.labelTertiary,
            )
        }
    }
}

@Composable
private fun SceneBackButton(modifier: Modifier = Modifier) {
    val navigator = LocalSpatialNavigator.current
    Button(
        onClick = {
            SceneWindowSession.isOpen = false
            // Explicit restore of the planar page window as a fallback in case
            // the default window's composition is paused while minimized.
            runCatching { navigator.restoreWindowContainer(DEFAULT_WINDOW_ID) }
            navigator.closeWindowContainer(SCENE_WINDOW_ID)
        },
        modifier = modifier,
    ) {
        Text("返回")
    }
}

@Composable
private fun DynamicSceneView(content: SceneContent, prompt: String, sceneName: String?) {
    val context = LocalContext.current
    val preset = remember(content, prompt, sceneName) {
        selectRenderPreset(prompt, content, sceneName)
    }
    val built = remember(content, preset) { buildScene(content, preset) }
    val root = built.root
    var approached by remember { mutableStateOf(false) }
    var yaw by remember { mutableStateOf(0f) }
    var pitch by remember { mutableStateOf(0f) }
    val approachProgress by animateFloatAsState(
        targetValue = if (approached) 1f else 0f,
        animationSpec = tween(
            durationMillis = 600,
            easing = FastOutSlowInEasing,
        ),
        label = "dynamic_scene_approach",
    )

    DisposableEffect(root) {
        onDispose { root.destroy() }
    }

    SpatialView(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(root) {
                detectSpatialTapGesture(
                    context = context,
                    targetedToEntity = TargetEntity.hit(root),
                ) { _ ->
                    // First tap walks closer; the second tap walks back.
                    approached = !approached
                }
            }
            // Separate pointerInput block: spatial recognizers must not share one.
            .pointerInput(root) {
                detectSpatialDragGesture(
                    context = context,
                    targetedToEntity = TargetEntity.hit(root),
                ) { drag ->
                    val amount = drag.dragAmount
                    yaw = (yaw + amount.x * ROTATE_YAW_PER_PX) % TWO_PI
                    pitch = (pitch + amount.y * ROTATE_PITCH_PER_PX)
                        .coerceIn(-MAX_PITCH_RAD, MAX_PITCH_RAD)
                }
            },
        update = { _, _ ->
            applySceneTransform(root, approachProgress, yaw, pitch)
            animateSceneFlow(built)
        },
        initial = { content, _ ->
            content.addEntity(root)
        },
    )
}

private const val TWO_PI = 6.2831855f
private const val ROTATE_YAW_PER_PX = 0.005f
private const val ROTATE_PITCH_PER_PX = 0.003f
private const val MAX_PITCH_RAD = 0.35f // ~20 degrees of tilt, avoids dizziness

private class BuiltScene(
    val root: Entity,
    val floaters: List<Floater> = emptyList(),
)

private class Floater(
    val entity: Entity,
    val basePosition: Vector3,
    val phase: Float,
)

/** Gentle bobbing for translucent ("flowing water") elements. */
private fun animateSceneFlow(built: BuiltScene) {
    if (built.floaters.isEmpty()) return
    val t = (System.nanoTime() % 8_000_000_000L) / 1_000_000_000f
    built.floaters.forEach { floater ->
        val dy = 0.012f * sin(t * 1.8f + floater.phase)
        floater.entity.components[TransformComponent::class.java]?.setPosition(
            Vector3(
                floater.basePosition.x,
                floater.basePosition.y + dy,
                floater.basePosition.z,
            )
        )
    }
}

private fun applySceneTransform(root: Entity, progress: Float, yaw: Float, pitch: Float) {
    val transform = root.components[TransformComponent::class.java] ?: return
    transform.setPosition(
        SCENE_START_POSITION +
            (SCENE_APPROACH_POSITION - SCENE_START_POSITION) * progress
    )
    transform.setScaleVector(
        Vector3.ONE + (SCENE_APPROACH_SCALE - Vector3.ONE) * progress
    )
    transform.setEulerAngles(EulerAngles(pitch, yaw, 0f))
}

private fun buildScene(content: SceneContent, preset: RenderPreset): BuiltScene =
    when (content) {
        is SceneContent.Structured -> buildStructuredScene(content.archetype, preset)
        is SceneContent.Mock -> buildDynamicScene(content.data, preset)
        is SceneContent.Generated -> buildGeneratedScene(content.scene, preset)
    }

// ---------------------------------------------------------------------------
// Semantic scenes: big tree / village gate / house built from primitives with
// logical positions, distinct PBR colours, roughness and opacity.
// ---------------------------------------------------------------------------

private fun buildStructuredScene(archetype: SceneArchetype, preset: RenderPreset): BuiltScene {
    val root = createSceneRoot()
    addRenderEnvironment(root, preset)
    when (archetype) {
        SceneArchetype.BIG_TREE -> addBigTree(root)
        SceneArchetype.VILLAGE_GATE -> addVillageGate(root)
        SceneArchetype.HOUSE -> addHouse(root)
    }
    return BuiltScene(root = root)
}

private fun pbrMaterial(
    color: Color4,
    roughness: Float,
    metallic: Float = 0f,
    opacity: Float = 1f,
    emissive: Color4? = null,
    texturePath: String? = null,
): Material {
    val transparent = opacity < 0.999f
    val material = PhysicallyBasedMaterial.create(
        if (transparent) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE
    )
    material.setBaseColor(color)
    material.setRoughness(roughness)
    material.setMetallic(metallic)
    if (transparent) material.setOpacity(opacity)
    if (emissive != null) material.setEmissiveColor(emissive)
    if (texturePath != null) {
        loadAssetTextureOrNull(texturePath)?.let { material.setBaseColorTexture(it) }
    }
    return material
}

private fun addModelChild(
    root: Entity,
    name: String,
    mesh: MeshResource,
    material: Material,
    position: Vector3,
    rotation: EulerAngles? = null,
    scale: Vector3? = null,
) {
    val entity = Entity().apply {
        setName(name)
        components.set(ModelComponent(mesh, material))
        components[TransformComponent::class.java]?.apply {
            setPosition(position)
            if (rotation != null) setEulerAngles(rotation)
            if (scale != null) setScaleVector(scale)
        }
    }
    root.addChild(entity)
}

private class LeafCluster(
    val position: Vector3,
    val radius: Float,
    val material: Material,
    val flatten: Float = 1f,
)

private fun addBigTree(root: Entity) {
    // Grass ground.
    root.addChild(
        createTiltedGrass(
            size = 0.90f,
            material = pbrMaterial(
                color = Color4(0.24f, 0.42f, 0.20f, 1f),
                roughness = 0.92f,
                texturePath = "textures/ground.png",
            ),
        )
    )

    // Trunk in segments: base flare, main trunk, upper trunk and two branches,
    // each with a slightly different brown / roughness so the bark is not one
    // flat colour.
    addModelChild(
        root, "tree_trunk_base",
        MeshResource.createCylinder(0.06f, 0.075f),
        pbrMaterial(Color4(0.34f, 0.20f, 0.10f, 1f), 0.90f, texturePath = "textures/bark.png"),
        Vector3(0f, 0.036f, 0f),
    )
    addModelChild(
        root, "tree_trunk_main",
        MeshResource.createCylinder(0.26f, 0.045f),
        pbrMaterial(Color4(0.42f, 0.26f, 0.14f, 1f), 0.85f, texturePath = "textures/bark.png"),
        Vector3(0f, 0.14f, 0f),
    )
    addModelChild(
        root, "tree_trunk_upper",
        MeshResource.createCylinder(0.16f, 0.030f),
        pbrMaterial(Color4(0.37f, 0.22f, 0.12f, 1f), 0.90f, texturePath = "textures/bark.png"),
        Vector3(0f, 0.32f, 0f),
    )
    addModelChild(
        root, "tree_branch_left",
        MeshResource.createCylinder(0.15f, 0.022f),
        pbrMaterial(Color4(0.38f, 0.23f, 0.12f, 1f), 0.88f, texturePath = "textures/bark.png"),
        Vector3(-0.075f, 0.345f, 0.02f),
        rotation = EulerAngles(0f, 0f, 0.8f),
    )
    addModelChild(
        root, "tree_branch_right",
        MeshResource.createCylinder(0.13f, 0.020f),
        pbrMaterial(Color4(0.40f, 0.25f, 0.13f, 1f), 0.86f, texturePath = "textures/bark.png"),
        Vector3(0.07f, 0.355f, -0.015f),
        rotation = EulerAngles(0f, 0f, -0.75f),
    )

    // Canopy: many small / flattened leaf clusters in three stacked layers
    // instead of a few big spheres, using several greens and roughness values.
    val deepGreen = pbrMaterial(
        Color4(0.13f, 0.35f, 0.17f, 1f), 0.93f, texturePath = "textures/foliage.png"
    )
    val midGreen = pbrMaterial(
        Color4(0.20f, 0.49f, 0.22f, 1f), 0.86f, texturePath = "textures/foliage.png"
    )
    val lightGreen = pbrMaterial(
        Color4(0.30f, 0.60f, 0.27f, 1f), 0.78f, texturePath = "textures/foliage.png"
    )
    val sunGreen = pbrMaterial(
        Color4(0.40f, 0.68f, 0.30f, 1f), 0.72f, texturePath = "textures/foliage.png"
    )
    val thinGreen = pbrMaterial(
        color = Color4(0.32f, 0.64f, 0.30f, 1f),
        roughness = 0.75f,
        opacity = 0.90f,
        texturePath = "textures/foliage.png",
    )

    val canopy = listOf(
        // Lower canopy layer around the branch tips
        LeafCluster(Vector3(-0.13f, 0.34f, 0.04f), 0.070f, deepGreen),
        LeafCluster(Vector3(0.12f, 0.33f, 0.06f), 0.066f, midGreen),
        LeafCluster(Vector3(0.03f, 0.35f, -0.12f), 0.070f, deepGreen),
        LeafCluster(Vector3(-0.05f, 0.37f, 0.12f), 0.060f, midGreen),
        LeafCluster(Vector3(-0.12f, 0.38f, -0.07f), 0.064f, lightGreen),
        // Middle canopy layer
        LeafCluster(Vector3(0f, 0.44f, 0f), 0.090f, midGreen),
        LeafCluster(Vector3(-0.10f, 0.44f, 0.07f), 0.070f, lightGreen),
        LeafCluster(Vector3(0.10f, 0.43f, -0.05f), 0.072f, midGreen),
        LeafCluster(Vector3(0.06f, 0.46f, 0.09f), 0.062f, sunGreen),
        LeafCluster(Vector3(-0.08f, 0.47f, -0.08f), 0.060f, deepGreen),
        LeafCluster(Vector3(0.12f, 0.46f, 0.05f), 0.056f, lightGreen),
        // Top canopy layer
        LeafCluster(Vector3(0f, 0.55f, 0f), 0.078f, sunGreen),
        LeafCluster(Vector3(-0.06f, 0.53f, 0.04f), 0.056f, lightGreen),
        LeafCluster(Vector3(0.07f, 0.54f, -0.03f), 0.060f, midGreen),
        LeafCluster(Vector3(0.01f, 0.60f, 0.02f), 0.048f, sunGreen, flatten = 0.8f),
        // Outer fluffy tufts, flattened and a few slightly translucent
        LeafCluster(Vector3(-0.185f, 0.40f, 0.02f), 0.040f, thinGreen, flatten = 0.55f),
        LeafCluster(Vector3(0.17f, 0.38f, 0.06f), 0.038f, lightGreen, flatten = 0.55f),
        LeafCluster(Vector3(0.05f, 0.37f, 0.16f), 0.040f, thinGreen, flatten = 0.55f),
        LeafCluster(Vector3(-0.06f, 0.41f, -0.16f), 0.038f, midGreen, flatten = 0.55f),
        LeafCluster(Vector3(0.15f, 0.48f, -0.09f), 0.036f, sunGreen, flatten = 0.55f),
        LeafCluster(Vector3(-0.15f, 0.49f, 0.06f), 0.036f, thinGreen, flatten = 0.55f),
        LeafCluster(Vector3(0.03f, 0.52f, 0.13f), 0.034f, lightGreen, flatten = 0.55f),
        LeafCluster(Vector3(-0.03f, 0.52f, -0.13f), 0.034f, sunGreen, flatten = 0.55f),
    )

    val leafMeshes = mutableMapOf<Float, MeshResource>()
    canopy.forEachIndexed { index, cluster ->
        val mesh = leafMeshes.getOrPut(cluster.radius) { MeshResource.createSphere(cluster.radius) }
        addModelChild(
            root = root,
            name = "tree_leaf_$index",
            mesh = mesh,
            material = cluster.material,
            position = cluster.position,
            scale = if (cluster.flatten < 1f) Vector3(1f, cluster.flatten, 1f) else null,
        )
    }

    // Small bushes on the grass for depth.
    addModelChild(
        root, "tree_bush_left",
        MeshResource.createSphere(0.055f),
        deepGreen,
        Vector3(-0.30f, 0.05f, 0.16f),
        scale = Vector3(1f, 0.7f, 1f),
    )
    addModelChild(
        root, "tree_bush_right",
        MeshResource.createSphere(0.045f),
        lightGreen,
        Vector3(0.29f, 0.045f, -0.14f),
        scale = Vector3(1f, 0.65f, 1f),
    )
}

private fun addHouse(root: Entity) {
    // Grass ground.
    root.addChild(
        createTiltedGrass(
            size = 0.85f,
            material = pbrMaterial(
                color = Color4(0.26f, 0.42f, 0.22f, 1f),
                roughness = 0.92f,
                texturePath = "textures/ground.png",
            ),
        )
    )

    // Box walls.
    addModelChild(
        root, "house_body",
        MeshResource.createBox(Vector3(0.30f, 0.20f, 0.24f), 0.01f),
        pbrMaterial(
            Color4(0.82f, 0.74f, 0.60f, 1f),
            roughness = 0.85f,
            texturePath = "textures/wall.png",
        ),
        Vector3(0f, 0.105f, 0f),
    )

    // Cone roof.
    addModelChild(
        root, "house_roof",
        MeshResource.createCone(0.16f, 0.25f),
        pbrMaterial(
            Color4(0.52f, 0.22f, 0.15f, 1f),
            roughness = 0.62f,
            metallic = 0.05f,
            texturePath = "textures/roof.png",
        ),
        Vector3(0f, 0.29f, 0f),
    )

    // Door panel on the front face.
    addModelChild(
        root, "house_door",
        MeshResource.createBox(Vector3(0.075f, 0.12f, 0.014f), 0.005f),
        pbrMaterial(
            Color4(0.28f, 0.17f, 0.09f, 1f),
            roughness = 0.72f,
            texturePath = "textures/wood.png",
        ),
        Vector3(0f, 0.07f, 0.127f),
    )

    // Small window with a warm glow.
    addModelChild(
        root, "house_window",
        MeshResource.createBox(Vector3(0.055f, 0.055f, 0.012f), 0.004f),
        pbrMaterial(
            color = Color4(0.95f, 0.84f, 0.52f, 1f),
            roughness = 0.35f,
            emissive = Color4(0.85f, 0.62f, 0.22f, 1f),
            texturePath = "textures/wood.png",
        ),
        Vector3(0.085f, 0.13f, 0.127f),
    )

    // Chimney.
    addModelChild(
        root, "house_chimney",
        MeshResource.createBox(Vector3(0.045f, 0.10f, 0.045f), 0.005f),
        pbrMaterial(
            Color4(0.48f, 0.36f, 0.28f, 1f),
            roughness = 0.88f,
            texturePath = "textures/wall.png",
        ),
        Vector3(-0.09f, 0.33f, -0.06f),
    )
}

private fun addVillageGate(root: Entity) {
    // Grass ground.
    root.addChild(
        createTiltedGrass(
            size = 0.90f,
            material = pbrMaterial(
                color = Color4(0.26f, 0.40f, 0.22f, 1f),
                roughness = 0.92f,
                texturePath = "textures/ground.png",
            ),
        )
    )

    // Road lying on the tilted grass slab.
    val slabRotation = EulerAngles(DIORAMA_PITCH_RAD, DIORAMA_YAW_RAD, 0f)
    val slabNormal = slabRotation.toQuat().rotateVector(Vector3.UP)
    addModelChild(
        root, "village_road",
        MeshResource.createBox(Vector3(0.18f, 0.012f, 0.62f), 0.004f),
        pbrMaterial(
            Color4(0.56f, 0.48f, 0.38f, 1f),
            roughness = 0.95f,
            texturePath = "textures/road.png",
        ),
        position = slabNormal * 0.02f,
        rotation = slabRotation,
    )

    val earth = pbrMaterial(
        Color4(0.55f, 0.40f, 0.26f, 1f),
        roughness = 0.92f,
        texturePath = "textures/earth.png",
    )
    val wood = pbrMaterial(
        Color4(0.42f, 0.28f, 0.17f, 1f),
        roughness = 0.80f,
        texturePath = "textures/wood.png",
    )

    // Low earthen walls.
    addModelChild(
        root, "village_wall_left",
        MeshResource.createBox(Vector3(0.055f, 0.16f, 0.34f), 0.01f),
        earth,
        Vector3(-0.23f, 0.085f, -0.02f),
    )
    addModelChild(
        root, "village_wall_right",
        MeshResource.createBox(Vector3(0.055f, 0.16f, 0.34f), 0.01f),
        earth,
        Vector3(0.23f, 0.085f, -0.02f),
    )
    addModelChild(
        root, "village_wall_back",
        MeshResource.createBox(Vector3(0.50f, 0.16f, 0.055f), 0.01f),
        earth,
        Vector3(0f, 0.085f, -0.19f),
    )

    // Gate posts and lintel.
    addModelChild(
        root, "village_gate_post_left",
        MeshResource.createBox(Vector3(0.065f, 0.24f, 0.065f), 0.008f),
        wood,
        Vector3(-0.23f, 0.125f, 0.15f),
    )
    addModelChild(
        root, "village_gate_post_right",
        MeshResource.createBox(Vector3(0.065f, 0.24f, 0.065f), 0.008f),
        wood,
        Vector3(0.23f, 0.125f, 0.15f),
    )
    addModelChild(
        root, "village_gate_lintel",
        MeshResource.createBox(Vector3(0.54f, 0.055f, 0.075f), 0.008f),
        wood,
        Vector3(0f, 0.27f, 0.15f),
    )
}

private fun buildGeneratedScene(scene: DynamicScene, preset: RenderPreset): BuiltScene {
    val root = createSceneRoot()
    addRenderEnvironment(root, preset)
    root.addChild(createTiltedGrass(0.80f, groundMaterial(preset, GENERATED_GROUND_COLOR)))

    // Reuse a mesh per shape and a material per (color, shape) pair.
    val meshCache = mutableMapOf<SceneShape, MeshResource>()
    val materialCache = mutableMapOf<Pair<Color4, SceneShape>, Material>()
    val textureCache = mutableMapOf<String, TextureResource?>()
    val floaters = mutableListOf<Floater>()
    scene.elements.forEachIndexed { index, element ->
        val mesh = meshCache.getOrPut(element.shape) { createMeshForShape(element.shape) }
        val material = materialCache.getOrPut(element.color to element.shape) {
            val texturePath = when (element.shape) {
                SceneShape.SPHERE -> "textures/foliage.png"
                SceneShape.CONE -> "textures/roof.png"
                SceneShape.BOX -> "textures/wood.png"
                SceneShape.CYLINDER -> "textures/bark.png"
            }
            val texture = textureCache.getOrPut(texturePath) {
                loadAssetTextureOrNull(texturePath)
            }
            mainMaterial(preset, element.color, pbrProfile(element.shape), texture)
        }
        val base = Vector3(element.x, element.y, element.z)
        val entity = Entity().apply {
            setName("llm_element_$index")
            components.set(ModelComponent(mesh, material))
            components[TransformComponent::class.java]?.apply {
                setPosition(base)
                setScaleVector(Vector3(element.scale, element.scale, element.scale))
            }
        }
        root.addChild(entity)
        if (preset.materialStyle == MaterialStyle.TRANSLUCENT) {
            floaters += Floater(entity, base, index * 0.7f)
        }
    }
    return BuiltScene(root = root, floaters = floaters)
}

private fun createMeshForShape(shape: SceneShape): MeshResource =
    when (shape) {
        SceneShape.SPHERE -> MeshResource.createSphere(0.08f)
        SceneShape.CONE -> MeshResource.createCone(0.16f, 0.07f)
        SceneShape.BOX -> MeshResource.createBox(Vector3(0.12f, 0.12f, 0.12f), 0.01f)
        SceneShape.CYLINDER -> MeshResource.createCylinder(0.16f, 0.05f)
    }

private fun createSceneRoot(): Entity = Entity().apply {
    setName("dynamic_scene")
    components[TransformComponent::class.java]?.apply {
        setPosition(SCENE_START_POSITION)
        setScaleVector(Vector3.ONE)
    }

    // Tap target covering the generated scene.
    val hitShape = ShapeResource.createBox(Vector3(0.70f, 0.50f, 0.70f))
        .offsetByTranslation(Vector3(0f, 0.20f, 0f))
    components.set(
        CollisionComponent(
            collisionShape = listOf(hitShape),
            physicsMaterial = PhysicsMaterialResource(),
        )
    )
    components.set(InteractableComponent())
}

private fun buildDynamicScene(data: DynamicSceneData, preset: RenderPreset): BuiltScene {
    val root = createSceneRoot()
    addRenderEnvironment(root, preset)

    // One mesh + material for every element of this generation.
    val elementTexture = when (data.elementType) {
        SceneElementType.SPHERE -> loadAssetTextureOrNull("textures/foliage.png")
        SceneElementType.CONE -> loadAssetTextureOrNull("textures/roof.png")
        SceneElementType.BOX -> loadAssetTextureOrNull("textures/wood.png")
    }
    val elementMaterial = mainMaterial(
        preset = preset,
        color = data.mainColor,
        profile = pbrProfile(data.elementType),
        texture = elementTexture,
    )
    val elementMesh = when (data.elementType) {
        SceneElementType.SPHERE -> MeshResource.createSphere(0.06f)
        SceneElementType.CONE -> MeshResource.createCone(0.14f, 0.06f)
        SceneElementType.BOX -> MeshResource.createBox(Vector3(0.09f, 0.09f, 0.09f), 0.01f)
    }

    // Ground tinted from the main color so the palette reads as one scene.
    root.addChild(
        createTiltedGrass(
            size = 0.72f,
            material = groundMaterial(preset, darkened(data.mainColor, 0.40f)),
        )
    )

    val floaters = mutableListOf<Floater>()
    val count = data.elementCount.coerceIn(1, 64)
    repeat(count) { index ->
        val angle = index * GOLDEN_ANGLE
        val normalized = if (count == 1) 0f else index / (count - 1f)
        val radius = 0.05f + 0.20f * sqrt(normalized)
        val x = cos(angle) * radius
        val z = sin(angle) * radius
        val scale = 0.75f + (index % 4) * 0.12f
        val y = when (data.elementType) {
            SceneElementType.SPHERE -> 0.10f + (index % 5) * 0.05f
            SceneElementType.CONE -> 0.07f
            SceneElementType.BOX -> 0.045f
        }
        val base = Vector3(x, y, z)
        val element = Entity().apply {
            setName("dynamic_element_$index")
            components.set(ModelComponent(elementMesh, elementMaterial))
            components[TransformComponent::class.java]?.apply {
                setPosition(base)
                setScaleVector(Vector3(scale, scale, scale))
            }
        }
        root.addChild(element)
        if (preset.materialStyle == MaterialStyle.TRANSLUCENT) {
            floaters += Floater(element, base, index * 0.7f)
        }
    }

    return BuiltScene(root = root, floaters = floaters)
}

private fun createTiltedGrass(size: Float, material: Material): Entity =
    Entity().apply {
        setName("dynamic_grass")
        components.set(
            ModelComponent(
                MeshResource.createBox(Vector3(size, 0.025f, size), 0.01f),
                material,
            )
        )
        components[TransformComponent::class.java]?.setEulerAngles(
            EulerAngles(DIORAMA_PITCH_RAD, DIORAMA_YAW_RAD, 0f)
        )
    }

private fun unlitMaterial(color: Color4): UnlitMaterial =
    UnlitMaterial.create().apply {
        setBaseColor(color)
    }

private fun darkened(color: Color4, factor: Float): Color4 =
    Color4(
        color.red * factor,
        color.green * factor,
        color.blue * factor,
        1f,
    )

// ---------------------------------------------------------------------------
// Render rule engine: light, fog approximation, material style and particles.
// ---------------------------------------------------------------------------

private fun addRenderEnvironment(root: Entity, preset: RenderPreset) {
    root.addChild(createDirectionalLight(preset))
    root.addChild(createFogBackdrop(preset))
    createParticleEmitter(preset)?.let { root.addChild(it) }
}

private fun createDirectionalLight(preset: RenderPreset): Entity =
    Entity().apply {
        setName("scene_directional_light")
        components.set(
            DirectionalLightComponent(
                preset.lightColor,
                preset.lightIntensity,
                preset.castsShadows,
            )
        )
        // A directional light shines along the entity's -Z axis, so the
        // entity rotation defines the light direction.
        components[TransformComponent::class.java]?.setEulerAngles(preset.lightDirection)
    }

// SDK 6.3.4 exposes no public scene-fog component, so a low-opacity Unlit
// sphere behind the diorama approximates the preset's background fog color.
private fun createFogBackdrop(preset: RenderPreset): Entity =
    Entity().apply {
        setName("scene_fog_backdrop")
        val fogMaterial = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(preset.fogColor)
            setOpacity(preset.fogOpacity)
            setDepthWrite(false)
        }
        components.set(ModelComponent(MeshResource.createSphere(0.9f), fogMaterial))
        components[TransformComponent::class.java]?.setPosition(Vector3(0f, 0.1f, -0.55f))
    }

/**
 * Optional texture assets (PNG files under app/src/main/assets/textures/):
 * when a file is missing the loader returns null and the PBR parameters/colors
 * below are used.
 */
private fun loadAssetTextureOrNull(assetPath: String): TextureResource? =
    runCatching {
        TextureResource.load("asset://$assetPath", LoadType.FROM_ASSETS)
    }.getOrNull()

/** Distinct roughness / metallic / opacity profiles so materials are not uniform. */
private data class PbrProfile(
    val roughness: Float,
    val metallic: Float,
    val opacity: Float,
)

private fun pbrProfile(shape: SceneShape): PbrProfile = when (shape) {
    SceneShape.SPHERE -> PbrProfile(roughness = 0.85f, metallic = 0f, opacity = 0.78f)
    SceneShape.CONE -> PbrProfile(roughness = 0.65f, metallic = 0.05f, opacity = 0.68f)
    SceneShape.BOX -> PbrProfile(roughness = 0.55f, metallic = 0.12f, opacity = 0.74f)
    SceneShape.CYLINDER -> PbrProfile(roughness = 0.80f, metallic = 0.02f, opacity = 0.70f)
}

private fun pbrProfile(type: SceneElementType): PbrProfile = when (type) {
    SceneElementType.SPHERE -> PbrProfile(roughness = 0.85f, metallic = 0f, opacity = 0.78f)
    SceneElementType.CONE -> PbrProfile(roughness = 0.65f, metallic = 0.05f, opacity = 0.68f)
    SceneElementType.BOX -> PbrProfile(roughness = 0.55f, metallic = 0.12f, opacity = 0.74f)
}

private fun mainMaterial(
    preset: RenderPreset,
    color: Color4,
    profile: PbrProfile,
    texture: TextureResource? = null,
): Material =
    when (preset.materialStyle) {
        MaterialStyle.PBR -> PhysicallyBasedMaterial.create().apply {
            setBaseColor(color)
            setRoughness(profile.roughness)
            setMetallic(profile.metallic)
            texture?.let { setBaseColorTexture(it) }
        }
        MaterialStyle.UNLIT -> unlitMaterial(color)
        MaterialStyle.TRANSLUCENT -> PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(color)
            setRoughness(0.15f)
            setMetallic(profile.metallic)
            setOpacity(profile.opacity)
            setEmissiveColor(
                Color4(color.red * 0.25f, color.green * 0.25f, color.blue * 0.25f, 1f)
            )
            texture?.let { setBaseColorTexture(it) }
        }
    }

private fun groundMaterial(preset: RenderPreset, color: Color4): Material =
    when (preset.materialStyle) {
        MaterialStyle.UNLIT -> unlitMaterial(color)
        else -> PhysicallyBasedMaterial.create().apply {
            setBaseColor(color)
            setRoughness(0.92f)
            setMetallic(0f)
            loadAssetTextureOrNull("textures/ground.png")?.let { setBaseColorTexture(it) }
        }
    }

private class ParticleSpec(
    val color: Color4,
    val birthRate: Float,
    val lifetime: Float,
    val startSize: Float,
    val startSpeed: Float,
    val acceleration: Vector3,
    val blending: ParticleBlendingMode,
    val shape: ParticleEmitterShapeType,
    val size: Vector3,
    val noise: Boolean,
)

@Suppress("DEPRECATION")
private fun createParticleEmitter(preset: RenderPreset): Entity? {
    val spec = when (preset.particleType) {
        SceneParticleType.NONE -> return null
        SceneParticleType.LEAVES -> ParticleSpec(
            color = Color4(0.55f, 0.78f, 0.30f, 1f),
            birthRate = 4f,
            lifetime = 4.5f,
            startSize = 0.035f,
            startSpeed = 0.03f,
            acceleration = Vector3(0f, -0.06f, 0f),
            blending = ParticleBlendingMode.ALPHA,
            shape = ParticleEmitterShapeType.BOX,
            size = Vector3(0.34f, 0.08f, 0.34f),
            noise = false,
        )
        SceneParticleType.FIREFLIES -> ParticleSpec(
            color = Color4(1.0f, 0.90f, 0.35f, 1f),
            birthRate = 2f,
            lifetime = 6f,
            startSize = 0.02f,
            startSpeed = 0.01f,
            acceleration = Vector3.ZERO,
            blending = ParticleBlendingMode.ADDITIVE,
            shape = ParticleEmitterShapeType.SPHERE,
            size = Vector3(0.9f, 0.6f, 0.9f),
            noise = true,
        )
        SceneParticleType.DUST -> ParticleSpec(
            color = Color4(0.92f, 0.88f, 0.80f, 1f),
            birthRate = 3f,
            lifetime = 5f,
            startSize = 0.018f,
            startSpeed = 0.02f,
            acceleration = Vector3(0f, 0.01f, 0f),
            blending = ParticleBlendingMode.ALPHA,
            shape = ParticleEmitterShapeType.BOX,
            size = Vector3(0.8f, 0.5f, 0.8f),
            noise = true,
        )
        SceneParticleType.SMOKE -> ParticleSpec(
            color = Color4(0.86f, 0.86f, 0.84f, 1f),
            birthRate = 3f,
            lifetime = 5f,
            startSize = 0.05f,
            startSpeed = 0.03f,
            acceleration = Vector3(0f, 0.05f, 0f),
            blending = ParticleBlendingMode.ALPHA,
            shape = ParticleEmitterShapeType.SPHERE,
            size = Vector3(0.3f, 0.2f, 0.3f),
            noise = true,
        )
    }
    val particles = ParticleComponent().apply {
        isEmitting = true
        isLoop = true
        birthRate = spec.birthRate
        lifetime = spec.lifetime
        startSize = spec.startSize
        startSpeed = spec.startSpeed
        emitSpreadingAngle = 1.2f
        startColor = ParticleColorVaryingProperty(
            ParticleVaryingPropertyType.CONSTANT,
            spec.color,
            spec.color,
        )
        emitterShape = ParticleEmitterShape(
            spec.shape,
            spec.size,
            ParticleEmissionLocation.VOLUME,
            0f,
            0f,
        )
        mainSimulation.maxParticleCount = 40
        mainSimulation.isMotionEnabled = true
        mainSimulation.acceleration = spec.acceleration
        mainSimulation.material.blendingMode = spec.blending
        mainSimulation.material.materialType = ParticleMaterialType.DEFAULT_UNLIT
        mainSimulation.material.baseColor = spec.color
        if (spec.noise) {
            mainSimulation.isNoiseEnabled = true
            mainSimulation.noiseStrength = 0.06f
            mainSimulation.noiseScale = 0.5f
            mainSimulation.noiseAnimationSpeed = 0.4f
        }
    }
    val origin = when (preset.particleType) {
        SceneParticleType.LEAVES -> Vector3(0f, 0.50f, 0f)
        SceneParticleType.SMOKE -> Vector3(-0.09f, 0.40f, -0.06f)
        else -> Vector3(0f, 0.30f, 0f)
    }
    return Entity().apply {
        setName("scene_particles")
        components.set(particles)
        components[TransformComponent::class.java]?.setPosition(origin)
    }
}
