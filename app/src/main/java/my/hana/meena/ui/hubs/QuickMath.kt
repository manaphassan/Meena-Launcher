package my.hana.meena.ui.hubs

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import my.hana.meena.data.finance.ExchangeRatesData

internal const val MAX_MATH_LENGTH = 128
private val precision = MathContext.DECIMAL128
private const val NUMBER = """(?:[0-9]+(?:\.[0-9]*)?|\.[0-9]+)"""
private val literal = Regex(NUMBER)
private val conversion = Regex("""([+-]?$NUMBER)\s*(°?[a-z]+)\s+(?:in|to)\s+(°?[a-z]+)""")
private val percent = Regex("""($NUMBER)\s*%\s*(of|off)\s*($NUMBER)""")
private val adjustment = Regex("""($NUMBER)\s+(tax|off)\s+($NUMBER)\s*%?""")
private val split = Regex("""($NUMBER)\s+split(?:\s+by)?\s+([0-9]+)""")
private val splitFirst = Regex("""split\s+($NUMBER)\s+(?:by|among|between)\s+([0-9]+)""")
private val distances = mapOf(
    "mm" to "0.001", "cm" to "0.01", "m" to "1", "km" to "1000",
    "in" to "0.0254", "ft" to "0.3048", "yd" to "0.9144", "mi" to "1609.344"
)
private val masses = mapOf(
    "mg" to "0.001", "g" to "1", "kg" to "1000", "lb" to "453.59237", "oz" to "28.349523125"
)
private val temperatures = setOf("c", "f", "k")
private val areas = mapOf("sqm" to "1", "sqft" to "0.09290304", "ha" to "10000", "acre" to "4046.8564224")
private val volumes = mapOf("ml" to "0.001", "l" to "1")
private val ringgit = mapOf("myr" to "1", "sen" to "0.01")
private val scales = listOf(distances, masses, areas, volumes, ringgit)
internal val mathUnits = scales.flatMap { it.keys } + temperatures

internal fun unitFamily(code: String) = when (code) {
    in distances -> my.hana.meena.R.string.math_distance
    in masses -> my.hana.meena.R.string.math_weight
    in areas -> my.hana.meena.R.string.math_area
    in volumes -> my.hana.meena.R.string.math_volume
    in temperatures -> my.hana.meena.R.string.math_temperature
    else -> my.hana.meena.R.string.math_currency
}

private fun unitCode(raw: String) = when (raw) {
    "°f", "°c" -> raw.drop(1)
    "mile", "miles" -> "mi"
    "meter", "meters", "metre", "metres" -> "m"
    "kilometer", "kilometers", "kilometre", "kilometres" -> "km"
    "feet", "foot" -> "ft"
    "inch", "inches" -> "in"
    "gram", "grams" -> "g"
    "kilogram", "kilograms" -> "kg"
    "pound", "pounds", "lbs" -> "lb"
    "celsius" -> "c"
    "fahrenheit" -> "f"
    "kelvin" -> "k"
    "hectare", "hectares" -> "ha"
    "acres" -> "acre"
    "litre", "litres", "liter", "liters" -> "l"
    "millilitre", "millilitres", "milliliter", "milliliters" -> "ml"
    "ringgit", "rm" -> "myr"
    else -> raw
}

private fun String.isCurrencyCode() = length == 3 && all { it in 'a'..'z' } && (this == "myr" || this !in mathUnits)

internal fun conversionTargets(from: String, currencies: List<String>): List<String> {
    val local = if (from in temperatures) temperatures else scales.firstOrNull { from in it }?.keys.orEmpty()
    val foreign = if (from in currencies) currencies else emptyList()
    return (local + foreign).filterNot { it == from }
}

internal fun conversionParts(query: String): Pair<String, Pair<String, String>>? {
    if (query.length > MAX_MATH_LENGTH) return null
    val (amount, a, b) = conversion.matchEntire(query.trim().lowercase())?.destructured ?: return null
    val from = unitCode(a)
    val to = unitCode(b)
    if (from == to || (to !in conversionTargets(from, emptyList()) && !isCurrencyQuery(query))) return null
    return amount to Pair(from, to)
}

/** Round only at the UI boundary. Tiny nonzero quantities must not turn into zero. */
internal fun mathDisplay(raw: String): String {
    val unit = raw.substringAfter(' ', "")
    val number = raw.substringBefore(' ').toBigDecimalOrNull() ?: return raw
    val currency = unit.isCurrencyCode()
    val decimals = when {
        currency -> my.hana.meena.data.finance.currencyDecimals(unit)
        unit.isNotEmpty() -> 4
        else -> 8
    }
    val rounded = number.setScale(decimals, RoundingMode.HALF_UP)
    val display = when {
        rounded.signum() == 0 && number.signum() != 0 -> number.round(MathContext(4)).stripTrailingZeros()
        currency -> rounded
        else -> rounded.stripTrailingZeros()
    }
    return display.toPlainString() + if (unit.isEmpty()) "" else " $unit"
}

/** Recognizes the query shape even before exchange rates arrive. */
internal fun isCurrencyQuery(query: String): Boolean {
    if (query.length > MAX_MATH_LENGTH) return false
    val (_, from, to) = conversion.matchEntire(query.trim().lowercase())?.destructured ?: return false
    return unitCode(from).isCurrencyCode() && unitCode(to).isCurrencyCode()
}

internal fun quickMath(query: String, rates: ExchangeRatesData?): String? {
    if (query.length > MAX_MATH_LENGTH) return null
    val text = query.trim().lowercase()
    return try {
        conversion.matchEntire(text)?.let {
            val (amount, source, target) = it.destructured
            val to = unitCode(target)
            val value = convert(amount.toBigDecimal(), unitCode(source), to, rates) ?: return null
            return "${value.display()} $to"
        }
        adjustment.matchEntire(text)?.let {
            val (total, mode, rate) = it.destructured
            val fraction = rate.toBigDecimal().movePointLeft(2)
            if (mode == "off" && fraction > BigDecimal.ONE) return null
            val multiplier = if (mode == "tax") BigDecimal.ONE + fraction else BigDecimal.ONE - fraction
            return (total.toBigDecimal() * multiplier).display()
        }
        percent.matchEntire(text)?.let {
            val (amount, mode, total) = it.destructured
            val fraction = amount.toBigDecimal().movePointLeft(2)
            val factor = if (mode == "off") {
                if (fraction > BigDecimal.ONE) return null
                BigDecimal.ONE - fraction
            } else fraction
            return (total.toBigDecimal() * factor).display()
        }
        (split.matchEntire(text) ?: splitFirst.matchEntire(text))?.let {
            val (total, count) = it.destructured
            return total.toBigDecimal().divide(count.toBigDecimal(), 2, RoundingMode.HALF_UP).display()
        }
        Arithmetic(text).parse().display()
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: ArithmeticException) {
        null
    }
}

private fun BigDecimal.display(): String {
    val result = round(precision).stripTrailingZeros()
    require(result.scale() in -MAX_MATH_LENGTH..MAX_MATH_LENGTH)
    return result.toPlainString().also { require(it.length <= MAX_MATH_LENGTH) }
}

private fun convert(value: BigDecimal, from: String, to: String, rates: ExchangeRatesData?): BigDecimal? {
    for (units in scales) {
        if (units === ringgit && from == "myr" && to !in ringgit) continue
        val factor = units[from] ?: continue
        val divisor = units[to] ?: return null
        return (value * factor.toBigDecimal()).divide(divisor.toBigDecimal(), precision)
    }
    if (from in temperatures && to in temperatures) {
        if (from == to) return value
        val offset = BigDecimal("273.15")
        val ratio = BigDecimal("1.8")
        val freezing = BigDecimal(32)
        val celsius = when (from) {
            "f" -> (value - freezing).divide(ratio, precision)
            "k" -> value - offset
            else -> value
        }
        return when (to) {
            "f" -> celsius * ratio + freezing
            "k" -> celsius + offset
            else -> celsius
        }
    }
    if (rates == null || !from.isCurrencyCode() || !to.isCurrencyCode()) return null
    fun rate(code: String, intoBase: Boolean): BigDecimal? {
        if (code.equals(rates.baseCurrency, ignoreCase = true)) return BigDecimal.ONE
        val item = rates.rates.firstOrNull { code.equals(it.currency, ignoreCase = true) } ?: return null
        val factor = if (intoBase) item.rateToBase else item.baseToCurrency
        return factor.takeIf { it.isFinite() && it > 0 }?.toBigDecimal()
    }
    val source = rate(from, true) ?: return null
    val target = rate(to, false) ?: return null
    return if (from == to) value else (value * source * target).round(MathContext.DECIMAL64)
}

/** Keep cancellation exact until the final decimal conversion. Reduce after each operation
 * so repeated subtotal percentages don't keep squaring a shared denominator. */
private class Fraction(n: BigInteger, d: BigInteger = BigInteger.ONE) {
    private val numerator: BigInteger
    private val denominator: BigInteger

    init {
        require(d.signum() != 0)
        val gcd = n.gcd(d)
        numerator = n / gcd
        denominator = d / gcd
        require(numerator.bitLength() <= 2048 && denominator.bitLength() <= 2048)
    }

    constructor(value: BigDecimal) : this(value.unscaledValue(), BigInteger.TEN.pow(value.scale()))

    operator fun unaryMinus() = Fraction(-numerator, denominator)
    operator fun plus(other: Fraction) = Fraction(
        numerator * other.denominator + other.numerator * denominator, denominator * other.denominator
    )
    operator fun times(other: Fraction) = Fraction(numerator * other.numerator, denominator * other.denominator)
    operator fun div(other: Fraction) = Fraction(numerator * other.denominator, denominator * other.numerator)
    fun decimal() = numerator.toBigDecimal().divide(denominator.toBigDecimal(), precision)

    companion object {
        val ONE = Fraction(BigInteger.ONE)
        val HUNDRED = Fraction(BigInteger.valueOf(100))
    }
}

private class Arithmetic(private val text: String) {
    private var pos = 0

    fun parse(): BigDecimal {
        val value = sum(0)
        require(pos == text.length)
        return value.decimal()
    }

    private fun take(token: Char): Boolean {
        while (text.getOrNull(pos)?.isWhitespace() == true) pos++
        if (text.getOrNull(pos) != token) return false
        pos++
        return true
    }

    private fun sum(depth: Int): Fraction {
        require(depth <= 16)
        var value = product(depth)
        while (true) {
            val subtract = when {
                take('+') -> false
                take('-') || take('−') -> true
                else -> return value
            }
            val term = product(depth, value)
            value += if (subtract) -term else term
        }
    }

    private fun product(depth: Int, base: Fraction = Fraction.ONE): Fraction {
        var value = factor(depth, base)
        while (true) {
            value = when {
                take('*') || take('\u00d7') -> value * factor(depth, Fraction.ONE)
                take('/') || take('÷') -> value / factor(depth, Fraction.ONE)
                else -> return value
            }
        }
    }

    private fun factor(depth: Int, base: Fraction): Fraction {
        val negative = take('-') || take('−')
        val value = if (take('(')) {
            sum(depth + 1).also { require(take(')')) }
        } else {
            val number = requireNotNull(literal.matchAt(text, pos)).value
            pos += number.length
            Fraction(number.toBigDecimal())
        }
        val signed = if (negative) -value else value
        // Additive percentages use the running subtotal; multiplication uses a fraction.
        return if (take('%')) base * signed / Fraction.HUNDRED else signed
    }

}
