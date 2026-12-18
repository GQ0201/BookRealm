package com.example.myspatialapp.paa0abb86

import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.example.myspatialapp.paa0abb86.content.HomePage
import com.example.myspatialapp.paa0abb86.content.SCENE_ARG_BOOK
import com.example.myspatialapp.paa0abb86.content.SCENE_ARG_NAME
import com.example.myspatialapp.paa0abb86.content.SCENE_WINDOW_ID
import com.example.myspatialapp.paa0abb86.content.SceneVolumetricContent

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme {
                HomePage()
            }
        }

        // Scene volumetric window. Opened from the second-level page with the
        // selected scene name carried in the launch Bundle.
        WindowContainer(
            id = SCENE_WINDOW_ID,
            form = Form.Volumetric,
            defaultSize = WindowContainerSize(
                width = 1000.dp,
                height = 1000.dp,
                depth = 1000.dp,
            ),
            // The 3D scene floats directly in the room; the chat panel and
            // back button carry their own glass surface.
            enableMaterialBackground = false,
        ) {
            val sceneName = bundle?.getString(SCENE_ARG_NAME)
            val bookName = bundle?.getString(SCENE_ARG_BOOK)
            PicoTheme {
                SceneVolumetricContent(sceneName = sceneName, bookName = bookName)
            }
        }
    }
