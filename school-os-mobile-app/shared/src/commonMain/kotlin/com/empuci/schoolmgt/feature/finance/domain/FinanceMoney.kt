package com.empuci.schoolmgt.feature.finance.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** Canonical decimal text; never converted through binary floating point. No silent rounding. */
data class FinanceMoney private constructor(val number: String) : Comparable<FinanceMoney> {
    companion object {
        fun parse(raw: String): FinanceMoney? {
            val s = raw.trim()
            if (s.length > 512) return null
            val m = Regex("([+-]?)([0-9]+)(?:\\.([0-9]+))?(?:[eE]([+-]?[0-9]+))?").matchEntire(s) ?: return null
            val exponent = m.groupValues[4].ifEmpty { "0" }.toIntOrNull() ?: return null
            if (exponent !in -256..256) return null
            val whole = m.groupValues[2]; val fraction = m.groupValues[3]
            val digits = whole + fraction; val point = whole.length + exponent
            val expanded = when {
                point <= 0 -> "0." + "0".repeat(-point) + digits
                point >= digits.length -> digits + "0".repeat(point - digits.length)
                else -> digits.take(point) + "." + digits.drop(point)
            }
            val w = expanded.substringBefore('.').trimStart('0').ifEmpty { "0" }
            val f = expanded.substringAfter('.', "").trimEnd('0')
            val n = w + if (f.isEmpty()) "" else ".$f"
            return FinanceMoney((if (m.groupValues[1] == "-" && n != "0") "-" else "") + n)
        }
        fun input(raw: String): FinanceMoney? = raw.trim().takeIf { Regex("[0-9]+(?:\\.[0-9]{1,2})?").matches(it) }
            ?.let(::parse)?.takeIf { it > zero }
        val zero = FinanceMoney("0")
    }
    override fun compareTo(other: FinanceMoney): Int {
        val aNegative = number.startsWith('-'); val bNegative = other.number.startsWith('-')
        if (aNegative != bNegative) return if (aNegative) -1 else 1
        val a = number.removePrefix("-").split('.'); val b = other.number.removePrefix("-").split('.')
        val scale = maxOf(a.getOrElse(1){""}.length, b.getOrElse(1){""}.length)
        val result = when {
            a[0].length != b[0].length -> a[0].length.compareTo(b[0].length)
            a[0] != b[0] -> a[0].compareTo(b[0])
            else -> a.getOrElse(1){""}.padEnd(scale,'0').compareTo(b.getOrElse(1){""}.padEnd(scale,'0'))
        }
        return if (aNegative) -result else result
    }
    fun jsonNumber(): JsonElement = Json.parseToJsonElement(number)
    fun display(): String {
        val sign = if (number.startsWith('-')) "-" else ""
        val n = number.removePrefix("-"); val whole = n.substringBefore('.')
        return sign + whole.reversed().chunked(3).joinToString(",").reversed() + "." + n.substringAfter('.', "").padEnd(2,'0')
    }

    operator fun minus(other: FinanceMoney): FinanceMoney = decimalOp(this.number, other.number, subtract = true)
    operator fun plus(other: FinanceMoney): FinanceMoney = decimalOp(this.number, other.number, subtract = false)
}

private fun decimalOp(aRaw: String, bRaw: String, subtract: Boolean): FinanceMoney {
    fun split(v: String): Pair<Boolean, String> {
        val neg = v.startsWith('-'); val n = v.removePrefix("-")
        val whole = n.substringBefore('.')
        val frac = n.substringAfter('.', "")
        return neg to (whole + "." + frac)
    }
    val (aNeg0, aNum) = split(aRaw)
    val (bNeg0, bNum) = split(bRaw)
    val bNeg = if (subtract) !bNeg0 else bNeg0
    val aParts = aNum.split('.'); val bParts = bNum.split('.')
    val scale = maxOf(aParts[1].length, bParts[1].length)
    val aMag = aParts[0] + aParts[1].padEnd(scale, '0')
    val bMag = bParts[0] + bParts[1].padEnd(scale, '0')
    val len = maxOf(aMag.length, bMag.length)
    val ai = aMag.padStart(len, '0')
    val bi = bMag.padStart(len, '0')

    fun cmp(x: String, y: String): Int = when {
        x.length != y.length -> x.length.compareTo(y.length)
        else -> x.compareTo(y)
    }
    fun sub(x: String, y: String): String { // x >= y
        val sb = StringBuilder()
        var borrow = 0
        for (i in x.indices.reversed()) {
            var d = (x[i] - '0') - (y[i] - '0') - borrow
            if (d < 0) { d += 10; borrow = 1 } else borrow = 0
            sb.append(('0' + d))
        }
        return sb.reverse().toString().trimStart('0').ifEmpty { "0" }
    }
    fun add(x: String, y: String): String {
        val sb = StringBuilder()
        var carry = 0
        for (i in x.indices.reversed()) {
            val d = (x[i] - '0') + (y[i] - '0') + carry
            sb.append(('0' + (d % 10))); carry = d / 10
        }
        if (carry > 0) sb.append(('0' + carry))
        return sb.reverse().toString().trimStart('0').ifEmpty { "0" }
    }

    val sameSign = aNeg0 == bNeg
    val mag: String
    val neg: Boolean
    if (sameSign) {
        mag = add(ai, bi); neg = aNeg0 && mag != "0".padStart(1,'0')
    } else {
        val c = cmp(ai, bi)
        if (c == 0) { mag = "0"; neg = false }
        else if (c > 0) { mag = sub(ai, bi); neg = aNeg0 }
        else { mag = sub(bi, ai); neg = bNeg }
    }
    val padded = mag.padStart(scale + 1, '0')
    val whole = padded.dropLast(scale).ifEmpty { "0" }.trimStart('0').ifEmpty { "0" }
    val frac = if (scale == 0) "" else padded.takeLast(scale).trimEnd('0')
    val out = (if (neg && (whole != "0" || frac.isNotEmpty())) "-" else "") + whole + if (frac.isEmpty()) "" else ".$frac"
    return FinanceMoney.parse(out) ?: FinanceMoney.zero
}
