package com.yuvraj.messaging.kinpin.domain.pin

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Generates and formats BBM-inspired permanent 8-character PINs.
 * Uses an unambiguous uppercase alphabet (no 0/O/1/I) matching ^[A-HJ-NP-Z2-9]{8}$.
 */
object PinGenerator {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val PIN_LENGTH = 8
    private val PIN_REGEX = Regex("^[A-HJ-NP-Z2-9]{8}$")
    private val random = SecureRandom()

    fun generateRandom(): String {
        val sb = StringBuilder(PIN_LENGTH)
        repeat(PIN_LENGTH) {
            sb.append(ALPHABET[random.nextInt(ALPHABET.length)])
        }
        return sb.toString()
    }

    /**
     * Generates a deterministic candidate PIN from a Firebase UID and attempt index.
     * On collision in pin_directory, increment attempt and try again inside the transaction.
     */
    fun generateCandidateForUid(uid: String, attempt: Int = 0): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("kinpin:$uid:$attempt".toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(PIN_LENGTH)
        for (i in 0 until PIN_LENGTH) {
            val idx = (digest[i].toInt() and 0xFF) % ALPHABET.length
            sb.append(ALPHABET[idx])
        }
        return sb.toString()
    }

    fun normalize(raw: String): String {
        return raw.uppercase().filter { it.isLetterOrDigit() }.take(PIN_LENGTH)
    }

    fun format(pin: String): String {
        val clean = normalize(pin)
        return if (clean.length > 4) {
            "${clean.substring(0, 4)}-${clean.substring(4)}"
        } else {
            clean
        }
    }

    fun isValid(raw: String): Boolean {
        return PIN_REGEX.matches(normalize(raw))
    }
}
