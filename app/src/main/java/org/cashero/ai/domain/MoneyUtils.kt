package org.cashero.ai.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

object MoneyUtils {
    private val MONTH_NAMES = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )
    private val POW10 = doubleArrayOf(1.0, 10.0, 100.0, 1000.0, 10_000.0)
    private val CURRENCY_CACHE = java.util.concurrent.ConcurrentHashMap<String, java.util.Currency>()
    private val CURRENCY_FORMATTERS = object : ThreadLocal<MutableMap<String, NumberFormat>>() {
        override fun initialValue(): MutableMap<String, NumberFormat> = HashMap(8)
    }
    private val PLAIN_TWO_DECIMAL_FORMATTER = object : ThreadLocal<NumberFormat>() {
        override fun initialValue(): NumberFormat = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
    }

    private fun pow10(digits: Int): Double =
        if (digits in POW10.indices) POW10[digits] else 10.0.pow(digits)

    private fun currencyFormatter(currency: SupportedCurrency): NumberFormat {
        val cache = CURRENCY_FORMATTERS.get() ?: HashMap<String, NumberFormat>(8).also {
            CURRENCY_FORMATTERS.set(it)
        }
        return cache.getOrPut(currency.code) {
            NumberFormat.getCurrencyInstance(localeForCurrency(currency.code)).apply {
                runCatching {
                    this.currency = CURRENCY_CACHE.getOrPut(currency.code) {
                        java.util.Currency.getInstance(currency.code)
                    }
                }
                minimumFractionDigits = currency.fractionDigits
                maximumFractionDigits = currency.fractionDigits
            }
        }
    }

    fun localeForCurrency(code: String): Locale = when (code.uppercase(Locale.US)) {
        "NGN" -> Locale("en", "NG")
        "INR" -> Locale("en", "IN")
        "GBP" -> Locale.UK
        "EUR" -> Locale.GERMANY
        "JPY" -> Locale.JAPAN
        else -> Locale.US
    }

    fun formatMinor(minorUnits: Long, currencyCode: String = "USD"): String {
        val currency = SupportedCurrency.fromCode(currencyCode)
        val value = fromMinorUnits(minorUnits, currency.code)
        val formatted = currencyFormatter(currency).format(value)
        // Ensure NGN always displays crisp ₦ symbol on all Android versions
        return if (currency == SupportedCurrency.NGN && !formatted.contains("₦")) {
            val sign = if (minorUnits < 0) "-" else ""
            val plain = (PLAIN_TWO_DECIMAL_FORMATTER.get() ?: NumberFormat.getNumberInstance(Locale.US).apply {
                minimumFractionDigits = 2
                maximumFractionDigits = 2
            }).format(abs(value))
            "$sign₦$plain"
        } else {
            formatted
        }
    }

    fun formatShort(minorUnits: Long, currencyCode: String = "USD"): String {
        val currency = SupportedCurrency.fromCode(currencyCode)
        val value = fromMinorUnits(minorUnits, currency.code)
        val absVal = abs(value)
        val sign = if (value < 0) "-" else ""
        return when {
            absVal >= 1_000_000 -> "$sign${currency.symbol}${String.format(Locale.US, "%.1fM", absVal / 1_000_000.0)}"
            absVal >= 1_000 -> "$sign${currency.symbol}${String.format(Locale.US, "%.1fk", absVal / 1_000.0)}"
            else -> "$sign${currency.symbol}${String.format(Locale.US, "%.0f", absVal)}"
        }
    }

    fun formatOrMask(minorUnits: Long, currencyCode: String = "USD", hidden: Boolean): String =
        if (hidden) "${SupportedCurrency.fromCode(currencyCode).symbol}••••" else formatMinor(minorUnits, currencyCode)

    fun shortOrMask(minorUnits: Long, currencyCode: String = "USD", hidden: Boolean): String =
        if (hidden) "${SupportedCurrency.fromCode(currencyCode).symbol}•••" else formatShort(minorUnits, currencyCode)

    fun toMinorUnits(input: String, currencyCode: String = "USD"): Long? {
        val cleaned = input.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        val currency = SupportedCurrency.fromCode(currencyCode)
        return bd.movePointRight(currency.fractionDigits)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun doubleToMinorUnits(value: Double, currencyCode: String = "USD"): Long {
        if (!value.isFinite()) return 0L
        val currency = SupportedCurrency.fromCode(currencyCode)
        return BigDecimal.valueOf(value)
            .movePointRight(currency.fractionDigits)
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()
    }

    fun fromMinorUnits(minorUnits: Long, currencyCode: String = "USD"): Double {
        val currency = SupportedCurrency.fromCode(currencyCode)
        return minorUnits.toDouble() / pow10(currency.fractionDigits)
    }

    fun minorToPlainInput(minorUnits: Long, currencyCode: String = "USD"): String {
        val currency = SupportedCurrency.fromCode(currencyCode)
        if (currency.fractionDigits == 0) return minorUnits.toString()
        return BigDecimal.valueOf(minorUnits).movePointLeft(currency.fractionDigits).toPlainString()
    }

    fun convertMinor(
        amountMinor: Long,
        fromCurrency: String,
        toCurrency: String,
        exchangeRate: Double
    ): Long {
        val fromDigits = SupportedCurrency.fromCode(fromCurrency).fractionDigits
        val toDigits = SupportedCurrency.fromCode(toCurrency).fractionDigits
        val major = amountMinor.toDouble() / pow10(fromDigits)
        return kotlin.math.round(major * exchangeRate * pow10(toDigits)).toLong()
    }

    fun todayIso(): String = LocalDate.now().toString()

    fun currentMonthKey(): String {
        val now = LocalDate.now()
        return formatMonthKey(now.year, now.monthValue - 1)
    }

    fun formatMonthKey(year: Int, zeroBasedMonth: Int): String =
        String.format(Locale.US, "%04d-%02d", year, zeroBasedMonth + 1)

    fun parseMonthKey(monthKey: String): Pair<Int, Int> {
        val parts = monthKey.split("-")
        if (parts.size != 2) {
            val now = LocalDate.now()
            return now.year to (now.monthValue - 1)
        }
        val year = parts[0].toIntOrNull() ?: LocalDate.now().year
        val monthZero = ((parts[1].toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
        return year to monthZero
    }

    fun monthLabel(monthKey: String): String {
        val (year, zeroMonth) = parseMonthKey(monthKey)
        return "${MONTH_NAMES[zeroMonth]} $year"
    }

    fun monthShortName(zeroBasedMonth: Int): String = MONTH_NAMES[zeroBasedMonth.coerceIn(0, 11)]

    fun offsetMonthKey(monthKey: String, offsetMonths: Int): String {
        val (year, zeroMonth) = parseMonthKey(monthKey)
        val ym = YearMonth.of(year, zeroMonth + 1).plusMonths(offsetMonths.toLong())
        return formatMonthKey(ym.year, ym.monthValue - 1)
    }

    fun recentMonthKeys(count: Int, endMonthKey: String = currentMonthKey()): List<String> =
        (count - 1 downTo 0).map { offsetMonthKey(endMonthKey, -it) }

    fun expenseMonthKey(dateIso: String): String =
        if (dateIso.length >= 7) dateIso.substring(0, 7) else currentMonthKey()

    fun isValidIsoDate(value: String): Boolean =
        runCatching { LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE) }.isSuccess
}
