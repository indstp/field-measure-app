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
    lateinit var geoPhotos: com.fieldmate.app.data.GeoPhotoStore
        private set
    /** FieldMate Pro (ad-free), bought through Google Play. */
    lateinit var pro: com.fieldmate.app.billing.ProStore
        private set

    /** Files waiting to be previewed on the import screen. */
    val pendingImport = MutableStateFlow<List<Uri>>(emptyList())

    fun requestImport(uris: List<Uri>) {
        if (uris.isNotEmpty()) pendingImport.value = uris
    }

    override fun onCreate() {
        super.onCreate()
        CrashNotes.install(this)
        database = AppDatabase.create(this)
        settings = SettingsStore(this)
        photos = PhotoStore(this)
        geoPhotos = com.fieldmate.app.data.GeoPhotoStore(this)
        transfer = FileTransfer(this, database.dao(), settings, photos)
        fx = FxRates(this)
        pro = com.fieldmate.app.billing.ProStore(this)
        pro.start()
        com.fieldmate.app.ads.Ads.noteFirstUse(this)
        com.fieldmate.app.i18n.I18n.init(this, settings.settings.value.language)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { photos.cleanUp(database.dao()) }
            runCatching { geoPhotos.cleanUpRaw() }
            runCatching { fx.refresh() }
        }
        // Language changes in Settings apply at once.
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            settings.settings.collect { com.fieldmate.app.i18n.I18n.apply(it.language) }
        }
        // Buying Pro turns ads off at once.
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            pro.isPro.collect { if (it) com.fieldmate.app.ads.Ads.onPro() }
        }
    }
}
