package com.fieldmate.app.data

import android.content.Context
import com.fieldmate.app.geo.AreaUnit
import com.fieldmate.app.geo.DistanceUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserSettings(
    val areaUnit: AreaUnit = AreaUnit.ACRE,
    val distanceUnit: DistanceUnit = DistanceUnit.METRE,
    val bighaSqFt: Double = 27000.0,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private fun load() = UserSettings(
        areaUnit = runCatching { AreaUnit.valueOf(prefs.getString("areaUnit", null)!!) }.getOrDefault(AreaUnit.ACRE),
        distanceUnit = runCatching { DistanceUnit.valueOf(prefs.getString("distanceUnit", null)!!) }.getOrDefault(DistanceUnit.METRE),
        bighaSqFt = prefs.getFloat("bighaSqFt", 27000f).toDouble(),
    )

    fun update(transform: (UserSettings) -> UserSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putString("areaUnit", next.areaUnit.name)
            .putString("distanceUnit", next.distanceUnit.name)
            .putFloat("bighaSqFt", next.bighaSqFt.toFloat())
            .apply()
        _settings.value = next
    }
}
