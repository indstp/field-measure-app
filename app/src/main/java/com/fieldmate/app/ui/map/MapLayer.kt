package com.fieldmate.app.ui.map

import com.fieldmate.app.i18n.tr

import com.google.android.gms.maps.GoogleMap

enum class MapLayer(private val english: String, val googleType: Int) {
    SATELLITE("Satellite", GoogleMap.MAP_TYPE_SATELLITE),
    HYBRID("Hybrid", GoogleMap.MAP_TYPE_HYBRID),
    STREET("Normal", GoogleMap.MAP_TYPE_NORMAL),
    TERRAIN("Terrain", GoogleMap.MAP_TYPE_TERRAIN),
    ;

    /** Name in the app's language. */
    val label: String get() = tr(english)
}
