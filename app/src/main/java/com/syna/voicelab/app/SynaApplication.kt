package com.syna.voicelab.app

import android.app.Application

class SynaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.diagnostics.installUncaughtExceptionHandler()
    }
}
