package io.github.harshk160.limen.server.users.internal

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal class PasswordHasher(
    private val iterations: Int,
    private val secureRandom: SecureRandom = SecureRandom(),
) {
    init {
        require(iterations in 1..MAX_ITERATIONS) {
            "iterations must be in 1..$MAX_ITERATIONS, got $iterations"
        }
    }

    fun hash(password: String): String {
        val salt = ByteArray(SALT_LENGTH_BYTES)
        secureRandom.nextBytes(salt)
        val derived = deriveKey(password, salt, iterations)
        val saltEncoded = Base64.getEncoder().encodeToString(salt)
        val hashEncoded = Base64.getEncoder().encodeToString(derived)
        return "$SCHEME_PREFIX$$iterations$$saltEncoded$$hashEncoded"
    }

    fun verify(
        password: String,
        storedHash: String,
    ): Boolean {
        val parts = storedHash.split('$')
        if (parts.size != EXPECTED_PARTS) return false
        if (parts[0] != SCHEME_PREFIX) return false

        val storedIterations = parts[1].toIntOrNull() ?: return false
        if (storedIterations !in 1..MAX_ITERATIONS) return false

        val salt = decodeBase64OrNull(parts[2]) ?: return false
        val expectedHash = decodeBase64OrNull(parts[3]) ?: return false
        if (salt.isEmpty() || expectedHash.size != KEY_LENGTH_BYTES) return false

        val actualHash = deriveKey(password, salt, storedIterations)
        return MessageDigest.isEqual(actualHash, expectedHash)
    }

    private fun deriveKey(
        password: String,
        salt: ByteArray,
        iterations: Int,
    ): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun decodeBase64OrNull(encoded: String): ByteArray? =
        try {
            if (encoded.isEmpty()) null else Base64.getDecoder().decode(encoded)
        } catch (_: IllegalArgumentException) {
            null
        }

    companion object {
        private const val SCHEME_PREFIX = "pbkdf2-sha256"
        private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val EXPECTED_PARTS = 4
        private const val SALT_LENGTH_BYTES = 16
        private const val KEY_LENGTH_BITS = 256
        private const val KEY_LENGTH_BYTES = KEY_LENGTH_BITS / 8
        private const val MAX_ITERATIONS = 10_000_000
    }
}
