package io.github.harshk160.limen.core.payment

import io.github.harshk160.limen.core.money.Money

private const val PAISE_PER_RUPEE: Long = 100L
private const val HEX_CHARS: String = "0123456789ABCDEF"

fun buildUpiPayUri(
    payeeUpiId: String,
    payeeName: String,
    amount: Money,
    note: String,
): String {
    val rupees = amount.paise / PAISE_PER_RUPEE
    val remPaise = (amount.paise % PAISE_PER_RUPEE).toString().padStart(2, '0')
    val formattedAmount = "$rupees.$remPaise"
    return "upi://pay?pa=${percentEncodeUtf8(payeeUpiId, allowAtSign = true)}" +
        "&pn=${percentEncodeUtf8(payeeName)}" +
        "&am=$formattedAmount" +
        "&cu=INR" +
        "&tn=${percentEncodeUtf8(note)}"
}

private fun percentEncodeUtf8(
    value: String,
    allowAtSign: Boolean = false,
): String {
    val bytes = value.encodeToByteArray()
    val out = StringBuilder(bytes.size)
    for (b in bytes) {
        val unsigned = b.toInt() and 0xFF
        if (isUnreservedByte(unsigned) || (allowAtSign && unsigned == '@'.code)) {
            out.append(unsigned.toChar())
        } else {
            out.append('%')
            out.append(HEX_CHARS[unsigned ushr 4])
            out.append(HEX_CHARS[unsigned and 0x0F])
        }
    }
    return out.toString()
}

private fun isUnreservedByte(b: Int): Boolean = (b in 'A'.code..'Z'.code) ||
    (b in 'a'.code..'z'.code) ||
    (b in '0'.code..'9'.code) ||
    b == '-'.code ||
    b == '.'.code ||
    b == '_'.code ||
    b == '~'.code
