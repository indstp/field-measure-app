package com.fieldmate.app

import android.app.Application
import com.fieldmate.app.data.AppDatabase
import com.fieldmate.app.data.FxRates
import com.fieldmate.app.data.PhotoStore
import com.fieldmate.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import android.net.Uri
import com.fieldmate.app.formats.FileTransfer
import kotlinx.coroutines.flow.MutableStateFlow

class FieldMateApp : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var transfer: FileTransfer
        private set
    lateinit var photos: PhotoStore
        private set
    lateinit var fx: FxRates
        private set

    /** Files waiting to be previewed on the import screen. */
    val pendingImport = MutableStateFlow<List<Uri>>(emptyList())

    fun requestImport(uris: List<Uri>) {
        if (uris.isNotEmpty()) pendingImport.value = uris
    }

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.create(this)
        settings = SettingsStore(this)
        photos = PhotoStore(this)
        transfer = FileTransfer(this, database.dao(), settings, photos)
        fx = FxRates(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { photos.cleanUp(database.dao()) }
            runCatching { fx.refresh() }
        }
    }
}
