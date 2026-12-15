package com.fieldmate.app.geo

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Land value estimates: area × price per unit, shown in the user's currency. */
object Money {
    fun defaultSymbol(locale: Locale = Locale.getDefault()): String =
        runCatching { Currency.getInstance(locale).getSymbol(locale) }.getOrNull()?.takeIf { it.isNotBlank() } ?: "₹"

    /** Value of [areaSqM] at [rate] per [rateUnit]. */
    fun value(areaSqM: Double, rate: Double, rateUnit: AreaUnit, bighaSqFt: Double): Double =
        Units.convertArea(areaSqM, rateUnit, bighaSqFt) * rate

    /** Groups digits the Indian way (12,34,567) for ₹ and the international way otherwise. */
    fun format(amount: Double, symbol: String): String {
        val locale = if (symbol == "₹" || symbol == "Rs" || symbol == "रु") Locale("en", "IN") else Locale.US
        val nf = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = if (amount < 100) 2 else 0 }
        return symbol + nf.format(amount)
    }
}
