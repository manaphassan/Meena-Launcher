package my.hana.meena.data.model

import java.util.Locale

/**
 * Detects the user's likely currency from the phone's locale.
 * Used once on first run so the currency picker starts sensible.
 */
object LocaleCurrency {

    data class CurrencyInfo(val code: String, val symbol: String)

    private val SYMBOL_MAP = mapOf(
        "MYR" to "rm", "USD" to "$", "EUR" to "\u20ac", "GBP" to "\u00a3",
        "SGD" to "s$", "AUD" to "a$", "CAD" to "c$", "JPY" to "\u00a5",
        "INR" to "\u20b9", "IDR" to "rp", "THB" to "\u0e3f", "PHP" to "\u20b1",
        "KRW" to "\u20a9", "CNY" to "\u00a5", "HKD" to "hk$", "TWD" to "nt$",
        "NZD" to "nz$", "CHF" to "chf", "SEK" to "kr", "NOK" to "kr",
        "DKK" to "kr", "AED" to "aed", "SAR" to "sar", "QAR" to "qar",
        "BRL" to "r$", "ZAR" to "r", "TRY" to "\u20ba", "PLN" to "z\u0142"
    )

    /** Best guess from the phone's locale, falling back to USD. */
    fun detect(): CurrencyInfo {
        val code = try {
            java.util.Currency.getInstance(Locale.getDefault()).currencyCode
        } catch (_: Exception) {
            "USD"
        }
        val symbol = SYMBOL_MAP[code] ?: code.lowercase(Locale.ROOT)
        return CurrencyInfo(code, symbol)
    }

    /** Look up the display symbol for a code, or lowercase the code itself. */
    fun symbolFor(code: String): String =
        SYMBOL_MAP[code] ?: code.lowercase(Locale.ROOT)
}
