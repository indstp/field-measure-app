package com.fieldmate.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Exchange rates against one US dollar, with the time they were published. */
data class Rates(val perUsd: Map<String, Double> = emptyMap(), val updatedAt: Long = 0L) {
    /** Converts [amount] from one currency code to another, or null when a rate is missing. */
    fun convert(amount: Double, from: String, to: String): Double? {
        if (from == to) return amount
        val f = perUsd[from] ?: return null
        val t = perUsd[to] ?: return null
        return amount / f * t
    }

    /**
     * A price converter into [toCode] for stored value entries. Entries saved in another currency are
     * converted when rates are known; otherwise the stored number is used as it is.
     */
    fun rateIn(toCode: String): (LandValueEntity) -> Double = { e ->
        convert(e.rate, com.fieldmate.app.geo.Money.codeFor(e.currency), toCode) ?: e.rate
    }

    /** True when any entry was saved in a currency other than [toCode]. */
    fun needsConversion(entries: List<LandValueEntity>, toCode: String): Boolean =
        entries.any { com.fieldmate.app.geo.Money.codeFor(it.currency) != toCode }
}

/**
 * Daily exchange rates from the free ExchangeRate-API open endpoint (no key needed).
 * The last rates are kept on the phone so conversion also works offline.
 */
class FxRates(context: Context) {
    private val prefs = context.getSharedPreferences("fx", Context.MODE_PRIVATE)
    private val _rates = MutableStateFlow(load())
    val rates: StateFlow<Rates> = _rates.asStateFlow()

    private fun load(): Rates = runCatching {
        val json = prefs.getString("json", null) ?: return Rates()
        parse(JSONObject(json))
    }.getOrDefault(Rates())

    private fun parse(o: JSONObject): Rates {
        val r = o.getJSONObject("rates")
        val map = HashMap<String, Double>()
        r.keys().forEach { k -> map[k] = r.getDouble(k) }
        return Rates(map, o.optLong("time_last_update_unix") * 1000)
    }

    /** Downloads new rates when the saved ones are older than 12 hours. Fails quietly when offline. */
    suspend fun refresh(force: Boolean = false) = withContext(Dispatchers.IO) {
        val last = prefs.getLong("fetchedAt", 0L)
        if (!force && System.currentTimeMillis() - last < 12 * 3600 * 1000L && _rates.value.perUsd.isNotEmpty()) return@withContext
        runCatching {
            val conn = URL("https://open.er-api.com/v6/latest/USD").openConnection() as HttpURLConnection
            conn.connectTimeout = 8000; conn.readTimeout = 8000
            conn.inputStream.bufferedReader().use { it.readText() }.also { conn.disconnect() }
        }.mapCatching { text ->
            val o = JSONObject(text)
            require(o.optString("result") == "success")
            val parsed = parse(o)
            prefs.edit().putString("json", text).putLong("fetchedAt", System.currentTimeMillis()).apply()
            _rates.value = parsed
        }
    }

    companion object {
        const val ATTRIBUTION = "Rates By Exchange Rate API"
        const val ATTRIBUTION_URL = "https://www.exchangerate-api.com"
    }
}
