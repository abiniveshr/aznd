package com.ashrdev.aznd.platform

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.datetime.DayOfWeek
import platform.Foundation.NSCalendar
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.NSNumberFormatterRoundHalfUp
import platform.Foundation.NSTimeZone
import platform.Foundation.currentLocale
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.decimalSeparator
import platform.Foundation.groupingSeparator
import platform.Foundation.localTimeZone
import platform.Foundation.localeIdentifier

// iOS implementation: NSDateFormatter takes the same Unicode (UTS #35) patterns as SimpleDateFormat; printf formats go
// through [formatPrintf] (Java's String.format rules, in Kotlin) with the locale's separators.

private val formatterLock = SynchronizedObject()
private val formatters = HashMap<String, NSDateFormatter>()

actual fun formatDate(ms: Long, pattern: String): String {
    val locale = NSLocale.currentLocale
    val tz = NSTimeZone.localTimeZone
    val formatter = synchronized(formatterLock) {
        // Rebuilt when the locale or zone changes (the key carries both).
        formatters.getOrPut("${locale.localeIdentifier}|${tz.name}|$pattern") {
            NSDateFormatter().also {
                it.locale = locale
                it.timeZone = tz
                it.dateFormat = pattern
            }
        }
    }
    // NSDateFormatter is thread-safe on iOS 7+.
    return formatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(ms / 1000.0))
}

actual fun formatLocal(format: String, vararg args: Any?): String {
    val locale = NSLocale.currentLocale
    return formatPrintf(format, args, locale.decimalSeparator.firstOrNull() ?: '.', locale.groupingSeparator.firstOrNull() ?: ',')
}

actual fun formatUs(format: String, vararg args: Any?): String = formatPrintf(format, args, '.', ',')

/** NSCalendar.firstWeekday: 1 = Sunday ... 7 = Saturday. */
actual fun firstDayOfWeek(): DayOfWeek = when (NSCalendar.currentCalendar.firstWeekday.toInt()) {
    2 -> DayOfWeek.MONDAY
    3 -> DayOfWeek.TUESDAY
    4 -> DayOfWeek.WEDNESDAY
    5 -> DayOfWeek.THURSDAY
    6 -> DayOfWeek.FRIDAY
    7 -> DayOfWeek.SATURDAY
    else -> DayOfWeek.SUNDAY
}

actual fun formatGrouped(value: Double, maxDecimals: Int): String {
    val f = NSNumberFormatter()
    f.locale = NSLocale.currentLocale
    f.numberStyle = NSNumberFormatterDecimalStyle
    f.usesGroupingSeparator = true
    f.minimumFractionDigits = 0u
    f.maximumFractionDigits = maxDecimals.toULong()
    f.roundingMode = NSNumberFormatterRoundHalfUp
    return f.stringFromNumber(NSNumber(double = value)) ?: value.toString()
}

/**
 * java.util.Formatter for the conversions the app uses: %d %s %f %x %X %% %n with the flags `-` `+` space `0` `,`, a width
 * and a precision. %f rounds HALF_UP on the shortest decimal digits of the value, as Java does (not on the binary
 * expansion, which is what C's printf does).
 */
internal fun formatPrintf(format: String, args: Array<out Any?>, decimal: Char, group: Char): String {
    val out = StringBuilder()
    var i = 0
    var next = 0
    while (i < format.length) {
        val c = format[i]
        if (c != '%') {
            out.append(c)
            i++
            continue
        }
        i++
        var minus = false
        var plus = false
        var space = false
        var zero = false
        var comma = false
        flags@ while (i < format.length) {
            when (format[i]) {
                '-' -> minus = true
                '+' -> plus = true
                ' ' -> space = true
                '0' -> zero = true
                ',' -> comma = true
                else -> break@flags
            }
            i++
        }
        var width = 0
        while (i < format.length && format[i].isDigit()) width = width * 10 + (format[i++] - '0')
        var precision = -1
        if (i < format.length && format[i] == '.') {
            i++
            precision = 0
            while (i < format.length && format[i].isDigit()) precision = precision * 10 + (format[i++] - '0')
        }
        val conv = format.getOrNull(i++) ?: throw IllegalArgumentException("Bad format: $format")
        if (conv == '%') { out.append('%'); continue }
        if (conv == 'n') { out.append('\n'); continue }
        val arg = args.getOrNull(next++)
        var body: String
        var sign = ""
        var numeric = true
        when (conv) {
            'd' -> {
                val v = (arg as? Number)?.toLong() ?: throw IllegalArgumentException("%d needs an integer: $arg")
                val digits = if (v < 0) v.toString().drop(1) else v.toString()
                sign = if (v < 0) "-" else if (plus) "+" else if (space) " " else ""
                body = if (comma) groupDigits(digits, group) else digits
            }
            'f' -> {
                val v = (arg as? Number)?.toDouble() ?: throw IllegalArgumentException("%f needs a number: $arg")
                if (v.isNaN() || v.isInfinite()) {
                    numeric = false
                    body = if (v.isNaN()) "NaN" else if (v > 0) (if (plus) "+Infinity" else "Infinity") else "-Infinity"
                } else {
                    val (neg, digits) = fixedDecimal(v, if (precision < 0) 6 else precision)
                    sign = if (neg) "-" else if (plus) "+" else if (space) " " else ""
                    val whole = digits.substringBefore('.')
                    val frac = digits.substringAfter('.', "")
                    body = (if (comma) groupDigits(whole, group) else whole) + (if (frac.isEmpty()) "" else decimal + frac)
                }
            }
            'x', 'X' -> {
                body = when (arg) {
                    is Long -> arg.toULong().toString(16)
                    is Int -> arg.toUInt().toString(16)
                    is Short -> (arg.toInt() and 0xFFFF).toString(16)
                    is Byte -> (arg.toInt() and 0xFF).toString(16)
                    else -> throw IllegalArgumentException("%x needs an integer: $arg")
                }
                if (conv == 'X') body = body.uppercase()
            }
            's', 'S' -> {
                numeric = false
                body = arg.toString()
                if (precision >= 0 && body.length > precision) body = body.substring(0, precision)
                if (conv == 'S') body = body.uppercase()
            }
            else -> throw IllegalArgumentException("Unsupported conversion %$conv in: $format")
        }
        val len = sign.length + body.length
        when {
            len >= width -> out.append(sign).append(body)
            minus -> out.append(sign).append(body).append(" ".repeat(width - len))
            zero && (numeric || conv == 'x' || conv == 'X') -> out.append(sign).append("0".repeat(width - len)).append(body)
            else -> out.append(" ".repeat(width - len)).append(sign).append(body)
        }
    }
    return out.toString()
}

private fun groupDigits(digits: String, group: Char): String {
    if (digits.length <= 3) return digits
    val sb = StringBuilder()
    for ((n, ch) in digits.withIndex()) {
        if (n > 0 && (digits.length - n) % 3 == 0) sb.append(group)
        sb.append(ch)
    }
    return sb.toString()
}

/** |[v]| as plain decimal text with exactly [places] decimals, rounded half up from its shortest digits (Java's %f); with its sign. */
private fun fixedDecimal(v: Double, places: Int): Pair<Boolean, String> {
    val neg = v < 0.0 || (v == 0.0 && 1.0 / v < 0)
    // Shortest round-trip digits and the decimal exponent: value = 0.d1d2d3... * 10^pointPos.
    val text = kotlin.math.abs(v).toString() // "123.45", "1.0E-5", "1.234E10"
    val mantissa = text.substringBefore('E')
    val exp = text.substringAfter('E', "0").toInt()
    var digits = mantissa.replace(".", "")
    var pointPos = mantissa.indexOf('.').let { if (it < 0) mantissa.length else it } + exp
    val lead = digits.indexOfFirst { it != '0' }
    if (lead < 0) return neg to (if (places == 0) "0" else "0." + "0".repeat(places))
    digits = digits.substring(lead)
    pointPos -= lead
    // Digits to keep: those before the point plus [places].
    val keep = pointPos + places
    var kept: String
    if (keep < 0) {
        kept = ""
    } else if (keep >= digits.length) {
        kept = digits + "0".repeat(keep - digits.length)
    } else {
        kept = digits.substring(0, keep)
        if (digits[keep] >= '5') {
            // Round up: increment the decimal digit string.
            val arr = kept.toCharArray()
            var p = arr.size - 1
            while (p >= 0) {
                if (arr[p] == '9') { arr[p] = '0'; p-- } else { arr[p] = arr[p] + 1; break }
            }
            kept = if (p < 0) { pointPos++; "1" + arr.concatToString() } else arr.concatToString()
        }
    }
    // Place the point: [pointPos] digits before it (none when the value is below 1: then zeros come first).
    val intPart: String
    val fracPart: String
    if (pointPos <= 0) {
        intPart = "0"
        fracPart = ("0".repeat(-pointPos) + kept).take(places).padEnd(places, '0')
    } else {
        val full = kept.padStart(pointPos + places, '0')
        intPart = full.substring(0, pointPos)
        fracPart = full.substring(pointPos)
    }
    return neg to (if (places == 0) intPart else "$intPart.$fracPart")
}
