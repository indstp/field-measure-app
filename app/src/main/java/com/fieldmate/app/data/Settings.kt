package com.fieldmate.app.data

import android.content.Context
import com.fieldmate.app.geo.AreaUnit
import com.fieldmate.app.geo.DistanceUnit
import com.fieldmate.app.geo.Money
import com.fieldmate.app.geo.Units
import com.fieldmate.app.ui.map.MapLayer
import com.fieldmate.app.ui.map.TapSensitivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserSettings(
    val areaUnit: AreaUnit = AreaUnit.ACRE,
    val distanceUnit: DistanceUnit = DistanceUnit.METRE,
    val bighaSqFt: Double = 27000.0,
    val mapLayer: MapLayer = MapLayer.HYBRID,
    /** Put a numbered placemark on every corner when a field is saved, and tick "number every corner" on export. */
    val autoCornerNumbers: Boolean = false,
    /** Land price per [rateUnit]; 0 hides the value estimate. */
    val rate: Double = 0.0,
    val rateUnit: AreaUnit = AreaUnit.ACRE,
    val currency: String = Money.defaultSymbol(),
    /** ISO code of [currency], used to convert values recorded in other currencies. */
    val currencyCode: String = Money.defaultCode(),
    /** Look of the app: follow the phone, or always light or dark. */
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** App language code ("hi", "es", …), or "" to follow the phone. */
    val language: String = "",
    /** How near a corner a tap still adds a new corner while measuring. */
    val tapSensitivity: TapSensitivity = TapSensitivity.NORMAL,
)

enum class ThemeMode(val label: String) { SYSTEM("Same as phone"), LIGHT("Light"), DARK("Dark") }

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private fun load() = UserSettings(
        areaUnit = runCatching { AreaUnit.valueOf(prefs.getString("areaUnit", null)!!) }.getOrDefault(Units.defaultAreaUnit(java.util.Locale.getDefault().country)),
        distanceUnit = runCatching { DistanceUnit.valueOf(prefs.getString("distanceUnit", null)!!) }.getOrDefault(DistanceUnit.METRE),
        bighaSqFt = prefs.getFloat("bighaSqFt", 27000f).toDouble(),
        // Version 0.5 made Hybrid (satellite with roads and names) the starting map for everyone.
        mapLayer = if (prefs.getInt("layerDefaultsVersion", 0) < 1) {
            prefs.edit().putInt("layerDefaultsVersion", 1).putString("mapLayer", MapLayer.HYBRID.name).apply()
            MapLayer.HYBRID
        } else runCatching { MapLayer.valueOf(prefs.getString("mapLayer", null)!!) }.getOrDefault(MapLayer.HYBRID),
        autoCornerNumbers = prefs.getBoolean("autoCornerNumbers", false),
        rate = prefs.getFloat("rate", 0f).toDouble(),
        rateUnit = runCatching { AreaUnit.valueOf(prefs.getString("rateUnit", null)!!) }.getOrDefault(AreaUnit.ACRE),
        currency = prefs.getString("currency", null) ?: Money.defaultSymbol(),
        currencyCode = prefs.getString("currencyCode", null)
            ?: prefs.getString("currency", null)?.let { Money.codeFor(it) } ?: Money.defaultCode(),
        theme = runCatching { ThemeMode.valueOf(prefs.getString("theme", null)!!) }.getOrDefault(ThemeMode.SYSTEM),
        language = prefs.getString("language", "") ?: "",
        tapSensitivity = runCatching { TapSensitivity.valueOf(prefs.getString("tapSensitivity", null)!!) }.getOrDefault(TapSensitivity.NORMAL),
    )

    fun update(transform: (UserSettings) -> UserSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putString("areaUnit", next.areaUnit.name)
            .putString("distanceUnit", next.distanceUnit.name)
            .putFloat("bighaSqFt", next.bighaSqFt.toFloat())
            .putString("mapLayer", next.mapLayer.name)
            .putBoolean("autoCornerNumbers", next.autoCornerNumbers)
            .putFloat("rate", next.rate.toFloat())
            .putString("rateUnit", next.rateUnit.name)
            .putString("currency", next.currency)
            .putString("currencyCode", next.currencyCode)
            .putString("theme", next.theme.name)
            .putString("language", next.language)
            .putString("tapSensitivity", next.tapSensitivity.name)
            .apply()
        _settings.value = next
    }
}
