package io.github.harshk160.limen.core.money

private const val MAX_RUPEE_DIGITS: Int = 9
private const val PAISE_PER_RUPEE: Long = 100L

fun parseRupeesToPaise(text: String): Money? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null

    val dotIndex = trimmed.indexOf('.')
    val rupeesPart: String
    val paisePart: String
    if (dotIndex == -1) {
        rupeesPart = trimmed
        paisePart = ""
    } else {
        if (trimmed.indexOf('.', dotIndex + 1) != -1) return null
        rupeesPart = trimmed.substring(0, dotIndex)
        paisePart = trimmed.substring(dotIndex + 1)
        if (paisePart.isEmpty() || paisePart.length > 2) return null
    }

    if (rupeesPart.isEmpty() || rupeesPart.length > MAX_RUPEE_DIGITS) return null
    if (rupeesPart.any { it !in '0'..'9' }) return null
    if (paisePart.any { it !in '0'..'9' }) return null

    var rupees = 0L
    for (ch in rupeesPart) {
        rupees = rupees * 10L + (ch - '0')
    }

    val paise =
        when (paisePart.length) {
            0 -> 0L
            1 -> (paisePart[0] - '0') * 10L
            else -> (paisePart[0] - '0') * 10L + (paisePart[1] - '0')
        }

    return Money(rupees * PAISE_PER_RUPEE + paise)
}

fun Money.toRupeesInputString(): String {
    val rupees = paise / PAISE_PER_RUPEE
    val remPaise = paise % PAISE_PER_RUPEE
    return if (remPaise == 0L) {
        rupees.toString()
    } else {
        "$rupees.${remPaise.toString().padStart(2, '0')}"
    }
}
