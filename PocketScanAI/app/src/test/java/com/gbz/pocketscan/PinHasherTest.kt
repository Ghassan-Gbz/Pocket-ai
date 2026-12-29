package com.gbz.pocketscan

import com.gbz.pocketscan.domain.security.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {
    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    @Test fun matchesPublishedPbkdf2Sha256Vectors() {
        // Well-known PBKDF2-HMAC-SHA256 test vectors (password="password", salt="salt")
        assertEquals(
            "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b",
            PinHasher.pbkdf2("password".toByteArray(), "salt".toByteArray(), 1).hex()
        )
        assertEquals(
            "ae4d0c95af6b46d32d0adff928f06dd02a303f8ef3c251dfd6e2d85a95474c43",
            PinHasher.pbkdf2("password".toByteArray(), "salt".toByteArray(), 2).hex()
        )
    }

    @Test fun correctPinVerifies() {
        val stored = PinHasher.create("4821", iterations = 1_000)
        assertTrue(PinHasher.verify("4821", stored))
    }

    @Test fun wrongPinFails() {
        val stored = PinHasher.create("4821", iterations = 1_000)
        assertFalse(PinHasher.verify("4822", stored))
        assertFalse(PinHasher.verify("", stored))
    }

    @Test fun saltIsRandomPerCall() {
        assertNotEquals(PinHasher.create("1234", iterations = 1_000), PinHasher.create("1234", iterations = 1_000))
    }

    @Test fun malformedVerifierNeverVerifies() {
        assertFalse(PinHasher.verify("1234", null))
        assertFalse(PinHasher.verify("1234", "garbage"))
        assertFalse(PinHasher.verify("1234", "pbkdf2-sha256\$x\$00\$00"))
    }

    @Test fun pinValidation() {
        assertTrue(PinHasher.isValidPin("1234"))
        assertTrue(PinHasher.isValidPin("123456"))
        assertFalse(PinHasher.isValidPin("123"))
        assertFalse(PinHasher.isValidPin("1234567"))
        assertFalse(PinHasher.isValidPin("12a4"))
    }
}
