package com.fieldmate.app

import android.app.Application
import com.fieldmate.app.data.AppDatabase
import com.fieldmate.app.data.SettingsStore
import com.fieldmate.app.kml.FileTransfer
import org.osmdroid.config.Configuration
import java.io.File

class FieldMateApp : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var transfer: FileTransfer
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.create(this)
        settings = SettingsStore(this)
        transfer = FileTransfer(this, database.dao())

        // OpenStreetMap tile servers require a real user agent; keep the tile cache inside the app.
        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(filesDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid-tiles")
        }
    }
}
