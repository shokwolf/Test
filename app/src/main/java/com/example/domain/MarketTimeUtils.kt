package com.example.domain

import com.example.model.MarketSessionInfo
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.pow
import kotlin.math.round

object MarketTimeUtils {
  private val baghdadTz: TimeZone = TimeZone.getTimeZone("Asia/Baghdad")
  private val utcTz: TimeZone = TimeZone.getTimeZone("UTC")
  private val arabicIraqLocale = Locale("ar", "IQ")

  fun normalizeDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      when (ch) {
        in '\u0660'..'\u0669' -> sb.append((ch.code - 0x0660 + '0'.code).toChar())
        in '\u06F0'..'\u06F9' -> sb.append((ch.code - 0x06F0 + '0'.code).toChar())
        '\u066C', '\u060C' -> sb.append(',')
        '\u066B' -> sb.append('.')
        else -> if (!ch.isWhitespace()) sb.append(ch)
      }
    }
    var s = sb.toString()
    val lc = s.lastIndexOf(',')
    val ld = s.lastIndexOf('.')
    s = when {
      lc > -1 && ld > -1 -> if (lc > ld) s.replace(".", "").replace(',', '.') else s.replace(",", "")
      lc > -1 -> if (Regex("^\\d{1,3}(,\\d{3})+$").matches(s)) s.replace(",", "") else s.replace(',', '.')
      Regex("^\\d{1,3}(\\.\\d{3}){2,}$").matches(s) -> s.replace(".", "")
      else -> s
    }
    return s
  }

  private val numericRegex = Regex("^[+-]?(\\d+\\.?\\d*|\\.\\d+)$")

  fun parsePositive(input: String?): Double? {
    if (input.isNullOrBlank()) return null
    val s = normalizeDigits(input)
    if (!numericRegex.matches(s)) return null
    val n = s.toDoubleOrNull() ?: return null
    return if (n.isFinite() && n > 0.0) n else null
  }

  fun parseNonNegative(input: String?): Double? {
    if (input.isNullOrBlank()) return null
    val s = normalizeDigits(input)
    if (!numericRegex.matches(s)) return null
    val n = s.toDoubleOrNull() ?: return null
    return if (n.isFinite() && n >= 0.0) n else null
  }

  fun roundTo(value: Double, decimals: Int = 2): Double {
    if (!value.isFinite()) return value
    val factor = 10.0.pow(decimals)
    return round(value * factor) / factor
  }

  fun formatNumber(value: Double?, decimals: Int = 2): String {
    if (value == null || !value.isFinite()) return "—"
    val rounded = roundTo(value, decimals)
    val pattern = if (decimals <= 0) "#,##0" else "#,##0." + "0".repeat(decimals)
    val df = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US))
    return df.format(rounded)
  }

  fun formatFixedInput(value: Double, decimals: Int = 2): String {
    return String.format(Locale.US, "%.${decimals}f", roundTo(value, decimals))
  }

  /**
   * Global metals trading day rolls over at 22:00 UTC (01:00 AM Baghdad).
   */
  fun getTradingSessionKey(nowMs: Long = System.currentTimeMillis()): String {
    val cal = Calendar.getInstance(utcTz)
    cal.timeInMillis = nowMs + 2L * 3600_000L
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH) + 1
    val day = cal.get(Calendar.DAY_OF_MONTH)
    return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
  }

  fun formatIraqClock(timeMs: Long, includeSeconds: Boolean = false): String {
    val pattern = if (includeSeconds) "hh:mm:ss a" else "hh:mm a"
    val sdf = SimpleDateFormat(pattern, arabicIraqLocale)
    sdf.timeZone = baghdadTz
    return sdf.format(Date(timeMs))
  }

  fun formatIraqTimestamp(nowMs: Long = System.currentTimeMillis()): String {
    val clock = formatIraqClock(nowMs, includeSeconds = true)
    val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    dateFmt.timeZone = baghdadTz
    return "$clock — ${dateFmt.format(Date(nowMs))}"
  }

  /**
   * Global 24/5 precious metals market schedule:
   * Opens Sunday 22:00 UTC (Monday 01:00 AM Baghdad)
   * Closes Friday 22:00 UTC (Saturday 01:00 AM Baghdad)
   */
  fun getMarketSessionInfo(nowMs: Long = System.currentTimeMillis()): MarketSessionInfo {
    val utcCal = Calendar.getInstance(utcTz)
    utcCal.timeInMillis = nowMs
    val dayOfWeek = utcCal.get(Calendar.DAY_OF_WEEK) // Sun=1 .. Sat=7
    val mins = utcCal.get(Calendar.HOUR_OF_DAY) * 60 + utcCal.get(Calendar.MINUTE)
    val rolloverMins = 22 * 60

    val isOpen = when (dayOfWeek) {
      Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY -> true
      Calendar.SUNDAY -> mins >= rolloverMins
      Calendar.FRIDAY -> mins < rolloverMins
      else -> false
    }

    val phase = when {
      !isOpen -> "عطلة نهاية الأسبوع للبورصة العالمية"
      mins >= rolloverMins || mins < 7 * 60 -> "جلسة آسيا / أوقيانوسيا (سيدني وطوكيو)"
      mins < 13 * 60 -> "جلسة لندن / أوروبا"
      mins < 21 * 60 -> "جلسة نيويورك / أمريكا (ذروة السيولة)"
      else -> "تصفية الجلسة الأمريكية (ما قبل الإغلاق اليومي)"
    }

    return MarketSessionInfo(
      isOpen = isOpen,
      badgeText = if (isOpen) "السوق مفتوح" else "السوق مغلق",
      phaseDescription = phase,
      iraqClockText = "${formatIraqClock(nowMs, includeSeconds = true)} • بغداد (+03)",
    )
  }

  fun formatRelativeAgeArabic(fetchedAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (fetchedAtMs <= 0L) return "غير متوفر"
    val diffSec = ((nowMs - fetchedAtMs) / 1000L).coerceAtLeast(0L)
    return when {
      diffSec < 10L -> "الآن"
      diffSec < 60L -> "منذ $diffSec ثانية"
      diffSec < 3600L -> {
        val mins = diffSec / 60L
        when (mins) {
          1L -> "منذ دقيقة"
          2L -> "منذ دقيقتين"
          in 3L..10L -> "منذ $mins دقائق"
          else -> "منذ $mins دقيقة"
        }
      }
      diffSec < 86400L -> {
        val hrs = diffSec / 3600L
        when (hrs) {
          1L -> "منذ ساعة"
          2L -> "منذ ساعتين"
          in 3L..10L -> "منذ $hrs ساعات"
          else -> "منذ $hrs ساعة"
        }
      }
      else -> {
        val days = diffSec / 86400L
        when (days) {
          1L -> "منذ يوم"
          2L -> "منذ يومين"
          in 3L..10L -> "منذ $days أيام"
          else -> "منذ $days يوماً"
        }
      }
    }
  }
}
