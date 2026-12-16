package com.fieldmate.app.geo

import com.fieldmate.app.data.LandValueEntity
import kotlin.math.pow

/** Sums and growth figures for land value history. */
object ValueMath {
    private const val YEAR_MS = 365.25 * 24 * 3600 * 1000

    fun unitOf(e: LandValueEntity): AreaUnit = runCatching { AreaUnit.valueOf(e.rateUnit) }.getOrDefault(AreaUnit.ACRE)

    /** Value of the whole field for one entry. */
    /** [rateOf] lets callers convert the stored price, for example into another currency. */
    fun total(e: LandValueEntity, areaSqM: Double, bighaSqFt: Double, rateOf: (LandValueEntity) -> Double = { it.rate }): Double =
        Money.value(areaSqM, rateOf(e), unitOf(e), bighaSqFt)

    data class Summary(
        val first: Double,
        val latest: Double,
        val change: Double,
        /** Change as a fraction (0.25 = +25 %), null when the first value is 0. */
        val changePct: Double?,
        /** Compound growth per year, null when the entries span less than about a month. */
        val perYear: Double?,
        val years: Double,
    )

    fun summary(
        entries: List<LandValueEntity>,
        areaSqM: Double,
        bighaSqFt: Double,
        rateOf: (LandValueEntity) -> Double = { it.rate },
    ): Summary? {
        if (entries.isEmpty()) return null
        val sorted = entries.sortedWith(compareBy({ it.date }, { it.id }))
        val first = total(sorted.first(), areaSqM, bighaSqFt, rateOf)
        val latest = total(sorted.last(), areaSqM, bighaSqFt, rateOf)
        val years = (sorted.last().date - sorted.first().date) / YEAR_MS
        val pct = if (first > 0) (latest - first) / first else null
        val perYear = if (first > 0 && latest > 0 && years >= 0.08) (latest / first).pow(1 / years) - 1 else null
        return Summary(first, latest, latest - first, pct, perYear, years)
    }

    /**
     * Total value of several fields over time: at each date where any field has an entry, the sum of
     * every field's most recent value up to that date. Fields count from their first entry on.
     */
    fun portfolio(
        entries: List<LandValueEntity>,
        areaOf: (Long) -> Double?,
        bighaSqFt: Double,
        rateOf: (LandValueEntity) -> Double = { it.rate },
    ): List<Pair<Long, Double>> {
        val sorted = entries.sortedWith(compareBy({ it.date }, { it.id }))
        val latestByField = HashMap<Long, Double>()
        val out = ArrayList<Pair<Long, Double>>()
        for (e in sorted) {
            val area = areaOf(e.shapeId) ?: continue
            latestByField[e.shapeId] = total(e, area, bighaSqFt, rateOf)
            val sum = latestByField.values.sum()
            if (out.isNotEmpty() && out.last().first == e.date) out[out.size - 1] = e.date to sum else out += e.date to sum
        }
        return out
    }

    fun percent(f: Double): String = (if (f >= 0) "+" else "") + String.format(java.util.Locale.US, "%.1f%%", f * 100)
}
