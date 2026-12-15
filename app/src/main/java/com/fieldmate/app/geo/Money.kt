package com.fieldmate.app.geo

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Land value estimates: area × price per unit, shown in the user's currency. */
object Money {
    /** The currency of the phone's region (₹ in India, $ in the US, € in Germany…). */
    fun defaultSymbol(locale: Locale = Locale.getDefault()): String {
        val c = runCatching { Currency.getInstance(locale) }.getOrNull() ?: return "$"
        val sym = c.getSymbol(locale)
        return if (sym.isNotBlank() && sym != c.currencyCode) sym else c.currencyCode + " "
    }

    /** Value of [areaSqM] at [rate] per [rateUnit]. */
    fun value(areaSqM: Double, rate: Double, rateUnit: AreaUnit, bighaSqFt: Double): Double =
        Units.convertArea(areaSqM, rateUnit, bighaSqFt) * rate

    /** Groups digits the Indian way (12,34,567) for ₹ and the international way otherwise. */
    fun format(amount: Double, symbol: String): String {
        // Indian grouping (12,34,567) for South Asian rupees, the phone's own grouping otherwise.
        val locale = if (symbol == "₹" || symbol == "Rs" || symbol == "रु") Locale("en", "IN") else Locale.getDefault()
        val nf = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = if (amount < 100) 2 else 0 }
        return symbol + nf.format(amount)
    }

    /** Short form for chart labels: ₹12.5 L, ₹1.2 Cr in India, 12.5K / 1.2M elsewhere. */
    fun compact(amount: Double, symbol: String): String {
        val a = kotlin.math.abs(amount)
        val indian = symbol == "₹" || symbol == "Rs" || symbol == "रु"
        val (v, suffix) = when {
            indian && a >= 1e7 -> a / 1e7 to " Cr"
            indian && a >= 1e5 -> a / 1e5 to " L"
            !indian && a >= 1e9 -> a / 1e9 to "B"
            !indian && a >= 1e6 -> a / 1e6 to "M"
            a >= 1e3 -> a / 1e3 to "K"
            else -> a to ""
        }
        val num = if (v >= 100 || suffix.isEmpty()) String.format(Locale.US, "%.0f", v) else String.format(Locale.US, "%.1f", v)
        return (if (amount < 0) "-" else "") + symbol + num + suffix
    }
}
