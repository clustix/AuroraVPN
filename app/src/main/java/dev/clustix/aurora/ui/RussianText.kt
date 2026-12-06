package dev.clustix.aurora.ui

internal fun ruCount(number: Number, one: String, few: String, many: String): String {
    val n = number.toLong(); val last = (n % 10).let { if (it < 0) -it else it }; val lastTwo = (n % 100).let { if (it < 0) -it else it }
    return "$n ${when { lastTwo in 11..14 -> many; last == 1L -> one; last in 2..4 -> few; else -> many }}"
}
