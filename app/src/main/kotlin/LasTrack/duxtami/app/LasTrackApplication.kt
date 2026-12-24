package LasTrack.duxtami.app

import LasTrack.duxtami.app.ui.logs.AppLogger
import android.app.Application
import android.content.Context
import dagger.hilt.android.HiltAndroidApp
import org.osmdroid.config.Configuration
import java.io.File

@HiltAndroidApp
class LasTrackApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLogger.install(this)
        val config = Configuration.getInstance()
        config.load(this, getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        config.osmdroidBasePath = File(cacheDir, "osmdroid")
        config.osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        config.userAgentValue = "LastTrack/1.0 (Android; LasTrack.duxtami.app)"
    }
}
