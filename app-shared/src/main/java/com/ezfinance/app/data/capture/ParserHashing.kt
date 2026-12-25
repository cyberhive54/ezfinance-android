package com.ezfinance.app.data.capture

import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest

/** Stable transaction hash matching the legacy parser contract. */
object ParserHashing {

    fun md5Hex(value: String): String =
        MessageDigest.getInstance("MD5")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun transactionHash(sender: String, amount: Double, body: String): String {
        val normalizedAmount = BigDecimal.valueOf(amount)
            .setScale(2, RoundingMode.HALF_UP)
            .toPlainString()
        val bodyHash = md5Hex(body).take(16)
        return md5Hex("$sender|$normalizedAmount|$bodyHash")
    }
}
