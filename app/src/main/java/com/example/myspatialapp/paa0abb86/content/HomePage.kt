package com.example.myspatialapp.paa0abb86.content

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ListItem
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.LocalSpatialContainerStateManager
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.LocalWindowContainerParamsUpdater

private val books = listOf("透明的红萝卜", "边城", "呼兰河传")

/**
 * Shared flag between the planar home window and the volumetric scene window:
 * true while the scene window is open. When it flips back to false (closed by
 * the back button or the system close control) the planar window is restored.
 */
internal object SceneWindowSession {
    var isOpen by mutableStateOf(false)
}

private data class SceneInfo(
    val name: String,
    val createdAt: String,
    val lastOpenedAt: String,
)

@Composable
fun HomePage() {
    var selectedBook by remember { mutableStateOf<String?>(null) }
    var activeScene by remember { mutableStateOf<String?>(null) }
    var hadOpenScene by remember { mutableStateOf(false) }
    var planarLostFocusWhileSceneOpen by remember { mutableStateOf(false) }
    val navigator = LocalSpatialNavigator.current
    val paramsUpdater = LocalWindowContainerParamsUpdater.current
    val isFocused by LocalSpatialContainerStateManager.current.isFocused

    // When the scene window closes, clear the scene state and restore the
    // planar page window.
    LaunchedEffect(SceneWindowSession.isOpen) {
        if (SceneWindowSession.isOpen) {
            hadOpenScene = true
        } else if (hadOpenScene) {
            hadOpenScene = false
            planarLostFocusWhileSceneOpen = false
            activeScene = null
            runCatching { navigator.restoreWindowContainer() }
        }
    }

    // While the volumetric scene is open, drop the planar window's material
    // backdrop (its content is already an empty Box) so the second-level page
    // does not show behind the 3D scene. Restored as soon as the scene closes.
    LaunchedEffect(activeScene) {
        runCatching { paramsUpdater.toggleMaterialBackground(activeScene == null) }
    }

    // If the hidden planar window regains focus while a scene is open (for
    // example the user taps the area behind the 3D scene), return to the
    // second-level page and close the scene window instead of staying on an
    // empty hidden page.
    LaunchedEffect(activeScene, isFocused) {
        if (activeScene == null) {
            planarLostFocusWhileSceneOpen = false
        } else if (!isFocused) {
            planarLostFocusWhileSceneOpen = true
        } else if (planarLostFocusWhileSceneOpen) {
            planarLostFocusWhileSceneOpen = false
            SceneWindowSession.isOpen = false
            runCatching { navigator.closeWindowContainer(SCENE_WINDOW_ID) }
            activeScene = null
        }
    }

    val book = selectedBook
    if (book == null) {
        FirstLevelPage(onBookDoubleTap = { selectedBook = it })
    } else if (activeScene != null) {
        // The volumetric scene window is open: keep the planar page content
        // empty so the second-level UI does not show behind the 3D scene.
        Box(modifier = Modifier.fillMaxSize())
    } else {
        SecondLevelPage(
            book = book,
            onBack = { selectedBook = null },
            onOpenScene = { sceneName ->
                activeScene = sceneName
                SceneWindowSession.isOpen = true
                navigator.openWindowContainer(
                    id = SCENE_WINDOW_ID,
                    bundle = Bundle().apply {
                        putString(SCENE_ARG_NAME, sceneName)
                        putString(SCENE_ARG_BOOK, book)
                    },
                )
                runCatching { navigator.minimizeWindowContainer() }
            },
        )
    }
}

@Composable
private fun FirstLevelPage(onBookDoubleTap: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxSize()) {
        // Left book shelf: 1/5 of the window width. Double-tap opens the book.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(PicoTheme.colorScheme.fillLight),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            books.forEach { book ->
                ListItem(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(book) {
                            detectTapGestures(onDoubleTap = { _ -> onBookDoubleTap(book) })
                        }
                        // Accessibility action: doubles as the published way to
                        // open a book without relying on the double-tap gesture.
                        .semantics {
                            onClick(label = "打开《$book》") {
                                onBookDoubleTap(book)
                                true
                            }
                        },
                    padding = PaddingValues(16.dp),
                    headlineContent = { Text(text = book) },
                )
            }
        }

        // Right welcome area: 4/5 of the window width.
        Column(
            modifier = Modifier
                .weight(4f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "PICO",
                fontSize = 104.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 16.sp,
                textAlign = TextAlign.Center,
                color = PicoTheme.colorScheme.interaction,
            )
            Text(
                text = "欢迎来到书中境",
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 6.sp,
                textAlign = TextAlign.Center,
                color = PicoTheme.colorScheme.labelPrimary,
            )
            Text(
                text = "翻开一本书,走进一个世界",
                fontSize = 24.sp,
                letterSpacing = 4.sp,
                textAlign = TextAlign.Center,
                color = PicoTheme.colorScheme.labelSecondary,
            )
        }
    }
}

@Composable
private fun SecondLevelPage(
    book: String,
    onBack: () -> Unit,
    onOpenScene: (String) -> Unit,
) {
    val scenes = remember {
        listOf(
            SceneInfo(
                name = "大槐树",
                createdAt = "2026-12-01 09:30",
                lastOpenedAt = "2026-12-10 20:15",
            ),
            SceneInfo(
                name = "村口",
                createdAt = "2026-12-02 14:10",
                lastOpenedAt = "2026-12-11 08:40",
            ),
            SceneInfo(
                name = "民房",
                createdAt = "2026-12-03 16:45",
                lastOpenedAt = "尚未打开",
            ),
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Book title bar: 1/5 of the window height.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.2f),
            contentAlignment = Alignment.Center,
        ) {
            Button(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 16.dp),
            ) {
                Text(text = "返回")
            }
            Text(
                text = book,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = PicoTheme.colorScheme.labelPrimary,
            )
        }

        // Scene area: half of the space left below the title bar.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.5f),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                scenes.forEach { scene ->
                    SceneTile(
                        scene = scene,
                        onClick = { onOpenScene(scene.name) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SceneTile(scene: SceneInfo, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .width(220.dp)
            .clip(shape)
            .background(PicoTheme.colorScheme.fillTertiary)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = scene.name,
            style = PicoTheme.typography.titleMedium,
            color = PicoTheme.colorScheme.labelPrimary,
        )
        Text(
            text = "创建时间：${scene.createdAt}",
            style = PicoTheme.typography.labelSmall,
            color = PicoTheme.colorScheme.labelSecondary,
        )
        Text(
            text = "上次打开时间：${scene.lastOpenedAt}",
            style = PicoTheme.typography.labelSmall,
            color = PicoTheme.colorScheme.labelSecondary,
        )
    }
}
