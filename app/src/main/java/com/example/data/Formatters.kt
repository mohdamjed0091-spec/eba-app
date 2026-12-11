package com.example.data

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object Formatters {
    private val indianLocale = Locale("en", "IN")

    fun formatInr(amount: Long): String {
        val formatter = NumberFormat.getIntegerInstance(indianLocale)
        return if (amount < 0) "-₹${formatter.format(abs(amount))}" else "₹${formatter.format(amount)}"
    }

    fun formatSignedInr(amount: Long): String {
        val formatter = NumberFormat.getIntegerInstance(indianLocale)
        return if (amount >= 0) "+₹${formatter.format(amount)}" else "-₹${formatter.format(abs(amount))}"
    }

    fun roundTo2Decimals(value: Double): Double =
        kotlin.math.round(value * 100.0) / 100.0

    fun formatInrDecimal(amount: Double): String {
        val rounded = roundTo2Decimals(amount)
        val absVal = abs(rounded)
        val isWhole = abs(absVal - kotlin.math.round(absVal)) < 0.005
        val formatted = if (isWhole) {
            NumberFormat.getIntegerInstance(indianLocale).format(kotlin.math.round(absVal).toLong())
        } else {
            val nf = NumberFormat.getNumberInstance(indianLocale).apply {
                minimumFractionDigits = 2
                maximumFractionDigits = 2
            }
            nf.format(absVal)
        }
        return if (rounded < -0.004) "-₹$formatted" else "₹$formatted"
    }

    fun formatSignedInrDecimal(amount: Double): String {
        val rounded = roundTo2Decimals(amount)
        val absStr = formatInrDecimal(abs(rounded))
        return if (rounded >= -0.004) "+$absStr" else "-$absStr"
    }

    fun todayIsoDate(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun yesterdayIsoDate(): String = shiftIsoDate(todayIsoDate(), -1)

    fun shiftIsoDate(isoDate: String, deltaDays: Int): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = sdf.parse(isoDate) ?: Date()
            val cal = Calendar.getInstance()
            cal.time = parsed
            cal.add(Calendar.DAY_OF_YEAR, deltaDays)
            sdf.format(cal.time)
        } catch (_: Exception) {
            todayIsoDate()
        }
    }

    fun shiftYearMonth(yearMonth: String, deltaMonths: Int): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
            val parsed = sdf.parse(yearMonth) ?: Date()
            val cal = Calendar.getInstance()
            cal.time = parsed
            cal.add(Calendar.MONTH, deltaMonths)
            sdf.format(cal.time)
        } catch (_: Exception) {
            currentMonthPrefix()
        }
    }

    fun formatMonthYear(yearMonth: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = parser.parse(yearMonth) ?: return yearMonth
            SimpleDateFormat("MMM yyyy", Locale.US).format(date)
        } catch (_: Exception) {
            yearMonth
        }
    }

    fun formatFullMonthYear(yearMonth: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = parser.parse(yearMonth) ?: return yearMonth
            SimpleDateFormat("MMMM yyyy", Locale.US).format(date)
        } catch (_: Exception) {
            yearMonth
        }
    }

    fun monthRangeIso(yearMonth: String): Pair<String, String> {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = parser.parse(yearMonth) ?: Date()
            val cal = Calendar.getInstance()
            cal.time = date
            cal.set(Calendar.DAY_OF_MONTH, 1)
            val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val start = iso.format(cal.time)
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, maxDay)
            val end = iso.format(cal.time)
            start to end
        } catch (_: Exception) {
            val today = todayIsoDate()
            today to today
        }
    }

    fun weekRangeEndingOn(endIsoDate: String): Pair<String, String> {
        val start = shiftIsoDate(endIsoDate, -6)
        return start to endIsoDate
    }

    fun formatRangeLabel(startIso: String, endIso: String): String {
        val (s, e) = if (startIso <= endIso) startIso to endIso else endIso to startIso
        if (s == e) return formatFullDate(s)
        val sameYear = s.take(4) == e.take(4)
        return if (sameYear) {
            "${formatShortDate(s)} – ${formatFullDate(e)}"
        } else {
            "${formatFullDate(s)} – ${formatFullDate(e)}"
        }
    }

    fun daysBetweenInclusive(startIso: String, endIso: String): Int {
        val sMillis = isoDateToUtcMillis(startIso)
        val eMillis = isoDateToUtcMillis(endIso)
        val diffDays = abs(eMillis - sMillis) / 86_400_000L
        return (diffDays + 1L).toInt().coerceAtLeast(1)
    }

    fun isoDateToUtcMillis(isoDate: String): Long {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            sdf.parse(isoDate)?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    fun utcMillisToIsoDate(utcMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(utcMillis))
    }

    fun formatFullDate(isoDate: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(isoDate) ?: return isoDate
            SimpleDateFormat("dd MMM yyyy", Locale.US).format(date)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun daysAgoIsoDate(daysAgo: Int): String {
        val cal = Calendar.getInstance()
        val currentDay = cal.get(Calendar.DAY_OF_MONTH)
        val targetDay = (currentDay - daysAgo).coerceAtLeast(1)
        cal.set(Calendar.DAY_OF_MONTH, targetDay)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(cal.time)
    }

    fun dayOfMonthIsoDate(dayOfMonth: Int): String {
        val cal = Calendar.getInstance()
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, maxDay))
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(cal.time)
    }

    fun currentMonthPrefix(): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        return sdf.format(Date())
    }

    fun currentMonthName(): String {
        val sdf = SimpleDateFormat("MMMM", Locale.US)
        return sdf.format(Date())
    }

    fun todayShortDate(): String {
        val sdf = SimpleDateFormat("dd MMM", Locale.US)
        return sdf.format(Date())
    }

    fun currentTimeLabel(): String {
        val sdf = SimpleDateFormat("hh:mm a", Locale.US)
        return sdf.format(Date())
    }

    fun formatShortDate(isoDate: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(isoDate) ?: return isoDate
            SimpleDateFormat("dd MMM", Locale.US).format(date)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun formatDateTime(date: Date?): String {
        if (date == null) return "Just now"
        val sdf = SimpleDateFormat("dd MMM • hh:mm a", Locale.US)
        return sdf.format(date)
    }

    fun formatTimeOnly(date: Date?): String {
        if (date == null) return currentTimeLabel()
        val sdf = SimpleDateFormat("hh:mm a", Locale.US)
        return sdf.format(date)
    }

    fun lastNDaysIsoDates(days: Int = 7): List<String> {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return ((days - 1) downTo 0).map { offset ->
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -offset)
            sdf.format(cal.time)
        }
    }

    fun shortWeekdayLabel(isoDate: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(isoDate) ?: return isoDate.takeLast(2)
            SimpleDateFormat("EEE", Locale.US).format(date)
        } catch (_: Exception) {
            isoDate.takeLast(2)
        }
    }
}
