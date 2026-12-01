package com.locstudio.autoreup

import android.app.Application
import com.locstudio.autoreup.data.network.TikTokDownloader
import com.locstudio.autoreup.data.prefs.SettingsRepository
import com.locstudio.autoreup.media.VideoProcessor
import com.locstudio.autoreup.publish.SharePublisher
import com.locstudio.autoreup.update.AppUpdater

class AutoReupApp : Application() {
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var downloader: TikTokDownloader
        private set
    lateinit var videoProcessor: VideoProcessor
        private set
    lateinit var sharePublisher: SharePublisher
        private set
    lateinit var appUpdater: AppUpdater
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        downloader = TikTokDownloader(this)
        videoProcessor = VideoProcessor(this)
        sharePublisher = SharePublisher(this)
        appUpdater = AppUpdater(this)
    }
}
