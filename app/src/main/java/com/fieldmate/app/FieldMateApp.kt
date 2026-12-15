package com.fieldmate.app

import android.app.Application
import com.fieldmate.app.data.AppDatabase
import com.fieldmate.app.data.SettingsStore
import com.fieldmate.app.kml.FileTransfer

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
    }
}
