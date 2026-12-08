package com.compass.app

import android.app.Application

/**
 * Application entry point owning the single process-wide [AppContainer]
 * holding shared repositories, sensors, location pipeline, clock, and factories.
 */
class CompassApplication : Application() {

    val container: AppContainer by lazy {
        AppContainer.getInstance(applicationContext)
    }

    override fun onCreate() {
        super.onCreate()
        // Initialize the application-scoped container lazily on first access.
        container
    }
}
