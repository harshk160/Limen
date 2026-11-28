package io.github.harshk160.limen.server.users

import io.github.harshk160.limen.server.users.internal.PasswordHasher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PasswordHasherTest {
    private val hasher = PasswordHasher(iterations = 1_000)

    @Test
    fun hashRoundTripSucceedsAndEncodesIterations() {
        val encoded = hasher.hash("limen-demo-1234")
        val parts = encoded.split('$')

        assertEquals(4, parts.size)
        assertEquals("pbkdf2-sha256", parts[0])
        assertEquals("1000", parts[1])
        assertTrue(parts[2].isNotBlank())
        assertTrue(parts[3].isNotBlank())
        assertTrue(hasher.verify("limen-demo-1234", encoded))
    }

    @Test
    fun twoHashesOfSamePasswordDifferBecauseOfRandomSalt() {
        val first = hasher.hash("same-password")
        val second = hasher.hash("same-password")

        assertNotEquals(first, second)
        assertTrue(hasher.verify("same-password", first))
        assertTrue(hasher.verify("same-password", second))
    }

    @Test
    fun wrongPasswordFailsVerification() {
        val encoded = hasher.hash("correct-password")
        assertFalse(hasher.verify("wrong-password", encoded))
        assertFalse(hasher.verify("", encoded))
    }

    @Test
    fun malformedStoredHashesReturnFalseWithoutThrowing() {
        val malformed =
            listOf(
                "",
                "not-a-hash",
                "pbkdf2-sha256\$1000\$onlythree",
                "bcrypt\$1000\$AAAA\$BBBB",
                "pbkdf2-sha256\$abc\$AAAA\$BBBB",
                "pbkdf2-sha256\$0\$AAAA\$BBBB",
                "pbkdf2-sha256\$-10\$AAAA\$BBBB",
                "pbkdf2-sha256\$1000\$not*base64\$AAAA",
                "pbkdf2-sha256\$1000\$AAAA\$short",
                "pbkdf2-sha256\$1000\$\$AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
            )

        for (candidate in malformed) {
            assertFalse(hasher.verify("anything", candidate), "Expected false for malformed hash: $candidate")
        }
    }
}
