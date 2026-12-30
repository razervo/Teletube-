package com.teletube.app

import android.app.Application
import com.teletube.app.engine.DownloadEngine
import com.teletube.app.engine.DownloadQueueManager

/**
 * Custom Application entry point that warms the extraction engine early on launch
 * and registers the application context for safe lazy initialization from any component.
 */
class TeleTubeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DownloadQueueManager.ensureContext(this)
        DownloadEngine.warmUpAsync(this)
    }
}
