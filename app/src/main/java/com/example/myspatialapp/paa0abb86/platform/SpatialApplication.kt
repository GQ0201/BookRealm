package com.example.myspatialapp.paa0abb86.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.example.myspatialapp.paa0abb86.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
