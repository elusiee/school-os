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
}
