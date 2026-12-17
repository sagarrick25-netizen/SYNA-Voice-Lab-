package com.syna.voicelab.app

import android.app.Application
import android.content.ComponentCallbacks2
import kotlinx.coroutines.launch

class SynaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.diagnostics.installUncaughtExceptionHandler()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW && ::container.isInitialized) {
            // Drop the loaded native model before Android kills the process.
            container.applicationScope.launch {
                runCatching { container.engine.unload() }
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        container.applicationScope.launch {
            runCatching { container.engine.unload() }
        }
    }
}
