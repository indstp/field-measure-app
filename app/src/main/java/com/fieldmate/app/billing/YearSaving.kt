package com.fieldmate.app.billing

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** How much the yearly plan saves against paying monthly for a year, worked out from Google Play's own prices. */
data class YearSaving(val percent: Int, val twelveMonths: String, val perMonth: String) {
    companion object {
        /** Prices are in millionths, as Google Play gives them. Null when there is no real saving to show. */
        fun of(monthMicros: Long, yearMicros: Long, currency: String, locale: Locale = Locale.getDefault()): YearSaving? {
            val twelve = monthMicros * 12
            if (monthMicros <= 0 || yearMicros <= 0 || yearMicros >= twelve) return null
            // Rounded down, so the app never promises more than it gives.
            val percent = ((twelve - yearMicros) * 100 / twelve).toInt()
            if (percent < 5) return null
            fun money(micros: Long, whole: Boolean): String {
                val f = NumberFormat.getCurrencyInstance(locale)
                f.currency = runCatching { Currency.getInstance(currency) }.getOrNull() ?: return "${micros / 1e6} $currency"
                val digits = if (whole) 0 else f.currency!!.defaultFractionDigits.coerceAtLeast(0)
                f.minimumFractionDigits = digits; f.maximumFractionDigits = digits
                return f.format(micros / 1e6)
            }
            val month = yearMicros / 12
            return YearSaving(percent, money(twelve, twelve % 1_000_000 == 0L), money(month, month >= 20_000_000))
        }
    }
}
