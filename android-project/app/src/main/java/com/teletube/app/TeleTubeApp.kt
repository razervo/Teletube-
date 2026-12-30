package com.teletube.app

import android.app.Application
import com.teletube.app.engine.DownloadEngine
import com.teletube.app.engine.DownloadQueueManager
import com.teletube.app.engine.TdLibManager

/**
 * Custom Application entry point that warms the extraction engine and Telegram client
 * early on background threads so first screen and login respond immediately.
 */
class TeleTubeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DownloadQueueManager.ensureContext(this)
        TdLibManager.initializeAsync(this)
        DownloadEngine.warmUpAsync(this)
    }
}
