package com.example.data

import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

object FormatUtils {
    private val monthNames = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val shortMonthNames = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    /**
     * Format whole rupees the Indian way: ₹1,25,000 or −₹1,900
     */
    fun formatRupees(amount: Int): String {
        val isNeg = amount < 0
        val digits = abs(amount.toLong()).toString()
        val formatted = if (digits.length <= 3) {
            digits
        } else {
            val lastThree = digits.takeLast(3)
            val rest = digits.dropLast(3)
            val groupedRest = rest.reversed().chunked(2).joinToString(",").reversed()
            "$groupedRest,$lastThree"
        }
        return if (isNeg) "−₹$formatted" else "₹$formatted"
    }

    fun currentMonth(): String {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        return String.format(Locale.US, "%04d-%02d", year, month)
    }

    fun todayDate(): String {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    fun todayShortDay(): String {
        val cal = Calendar.getInstance()
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "Mon"
            Calendar.TUESDAY -> "Tue"
            Calendar.WEDNESDAY -> "Wed"
            Calendar.THURSDAY -> "Thu"
            Calendar.FRIDAY -> "Fri"
            Calendar.SATURDAY -> "Sat"
            Calendar.SUNDAY -> "Sun"
            else -> "Mon"
        }
    }

    fun makeMonth(year: Int, month1to12: Int): String =
        String.format(Locale.US, "%04d-%02d", year, month1to12.coerceIn(1, 12))

    fun parseYear(month: String): Int =
        month.substringBefore("-").toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)

    fun parseMonthIndex(month: String): Int =
        month.substringAfter("-").toIntOrNull()?.coerceIn(1, 12) ?: 1

    fun formatMonthLabel(month: String): String {
        val y = parseYear(month)
        val m = parseMonthIndex(month)
        return "${monthNames[m - 1]} $y"
    }

    fun shortMonthName(month1to12: Int): String = shortMonthNames[(month1to12 - 1).coerceIn(0, 11)]

    fun fullMonthName(month1to12: Int): String = monthNames[(month1to12 - 1).coerceIn(0, 11)]

    fun monthsInYear(year: Int): List<String> = (1..12).map { makeMonth(year, it) }

    fun nextMonth(month: String): String {
        var y = parseYear(month)
        var m = parseMonthIndex(month) + 1
        if (m > 12) {
            m = 1
            y += 1
        }
        return makeMonth(y, m)
    }

    fun prevMonth(month: String): String {
        var y = parseYear(month)
        var m = parseMonthIndex(month) - 1
        if (m < 1) {
            m = 12
            y -= 1
        }
        return makeMonth(y, m)
    }

    fun monthsRangeInclusive(startMonth: String, endMonth: String): List<String> {
        if (startMonth > endMonth) return emptyList()
        val result = mutableListOf<String>()
        var cur = startMonth
        var safety = 0
        while (cur <= endMonth && safety < 240) {
            result.add(cur)
            cur = nextMonth(cur)
            safety++
        }
        return result
    }

    fun formatTime12Hour(hhmm: String): String {
        val parts = hhmm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return hhmm
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val suffix = if (h >= 12) "PM" else "AM"
        val h12 = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, suffix)
    }

    fun timeToMinutes(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun normalizeDay(raw: String): String? {
        val k = raw.trim().lowercase(Locale.ROOT)
        return when {
            k == "mon" || k == "monday" -> "Mon"
            k == "tue" || k == "tues" || k == "tuesday" -> "Tue"
            k == "wed" || k == "wednesday" -> "Wed"
            k == "thu" || k == "thur" || k == "thurs" || k == "thursday" -> "Thu"
            k == "fri" || k == "friday" -> "Fri"
            k == "sat" || k == "saturday" -> "Sat"
            k == "sun" || k == "sunday" -> "Sun"
            else -> null
        }
    }

    /**
     * Accept "17:00", "9:30", "5:00 PM", "5 PM", "05:15am", etc. -> returns "HH:mm"
     */
    fun normalizeTime(raw: String): String? {
        val cleaned = raw.trim().uppercase(Locale.ROOT).replace(".", "")
        val isPm = cleaned.endsWith("PM")
        val isAm = cleaned.endsWith("AM")
        val timePart = cleaned.removeSuffix("PM").removeSuffix("AM").trim()
        val parts = timePart.split(":")
        val hRaw = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
        val mRaw = if (parts.size > 1) parts[1].trim().toIntOrNull() ?: return null else 0
        if (mRaw !in 0..59) return null
        val h24 = when {
            isPm -> {
                if (hRaw !in 1..12) return null
                if (hRaw == 12) 12 else hRaw + 12
            }
            isAm -> {
                if (hRaw !in 1..12) return null
                if (hRaw == 12) 0 else hRaw
            }
            else -> {
                if (hRaw !in 0..23) return null
                hRaw
            }
        }
        return String.format(Locale.US, "%02d:%02d", h24, mRaw)
    }

    fun isValidPhone10(raw: String): Boolean {
        val digits = raw.filter { it.isDigit() }
        return digits.length == 10
    }

    fun cleanPhone10(raw: String): String = raw.filter { it.isDigit() }.takeLast(10)

    fun suggestTeacherShare(fee: Int): Int = ((fee * 60) + 50) / 100

    fun hashPin(pin: String, salt: String = "GyanMukutSalt_v1"): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun monthOfDate(dateYmd: String?): String? {
        if (dateYmd.isNullOrBlank() || dateYmd.length < 7) return null
        return dateYmd.take(7)
    }
}
