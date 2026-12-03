package com.smoothmoves.app.core

import com.smoothmoves.app.testutil.FakeClock
import com.smoothmoves.app.testutil.TestJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class CodesQrIdsAndDebouncerTest {

    private val vectors: Map<String, Any?> = TestJson.loadResourceObject("test-vectors.json")

    @Test
    fun U_CODE_01_newShortCodeUsesAlphabetLength8AvoidsExistingAndDistinctOver10000Draws() {
        val expectedAlphabet = vectors["alphabet"] as String
        assertEquals(expectedAlphabet, Codes.ALPHABET)
        assertEquals(32, Codes.ALPHABET.length)

        val alphabetSet = Codes.ALPHABET.toSet()
        val seededForCollisionCheck = Random(42L)
        val firstCollisionCode = Codes.newShortCode(existing = emptySet(), random = Random(42L))
        val secondDrawSkippingCollision = Codes.newShortCode(
            existing = setOf(firstCollisionCode),
            random = seededForCollisionCheck,
        )
        assertFalse(secondDrawSkippingCollision == firstCollisionCode)

        val seeded = Random(20261202L)
        val generated = HashSet<String>(10_000)
        repeat(10_000) {
            val code = Codes.newShortCode(existing = generated, random = seeded)
            assertEquals(8, code.length)
            assertTrue("All chars must belong to Crockford base32", code.all { it in alphabetSet })
            assertTrue("Duplicate code generated: $code", generated.add(code))
        }
        assertEquals(10_000, generated.size)
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun U_CODE_02_normalisePassesAllVectorsAndFormatRoundTrips() {
        val cases = vectors["normalise"] as List<Map<String, Any?>>
        assertTrue(cases.isNotEmpty())

        cases.forEach { entry ->
            val input = entry["input"] as String
            val length = (entry["length"] as Long).toInt()
            val expected = entry["expected"] as String?
            val actual = Codes.normalise(input, length)
            assertEquals("Input='$input' length=$length", expected, actual)
        }

        // Contract invariant 1: parse(format(code)) == code
        val sampleShort = "K7M2QD4X"
        val formattedShort = Codes.formatShortCode(sampleShort)
        assertEquals("K7M2-QD4X", formattedShort)
        assertEquals(sampleShort, Codes.normalise(formattedShort, Codes.SHORT_CODE_LENGTH))

        val sampleJoin = "AB12CD34XZ"
        val formattedJoin = Codes.formatJoinCode(sampleJoin)
        assertEquals("AB12C-D34XZ", formattedJoin)
        assertEquals(sampleJoin, Codes.normalise(formattedJoin, Codes.JOIN_CODE_LENGTH))

        // Manual entry pasted SM1- payload support (S1)
        assertEquals("K7M2QD4X", Codes.normaliseManualBoxInput("SM1-k7m2-qd4x"))
        assertEquals("01100110", Codes.normaliseManualBoxInput("sm1-oil0-oil0"))
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun U_QR_01_qrPayloadFormatAndParsePassAllVectorsAndNeverThrow() {
        val qrSection = vectors["qrPayload"] as Map<String, Any?>
        val formatCases = qrSection["format"] as List<Map<String, Any?>>
        val parseCases = qrSection["parse"] as List<Map<String, Any?>>
        val regexString = qrSection["regex"] as String
        val contractRegex = Regex(regexString)

        formatCases.forEach { entry ->
            val code = entry["code"] as String
            val expected = entry["expected"] as String
            val actual = QrPayload.format(code)
            assertEquals(expected, actual)
            assertTrue(contractRegex.matches(actual))
            assertEquals(code, QrPayload.parse(actual))
        }

        parseCases.forEach { entry ->
            val input = entry["input"] as String
            val expected = entry["expected"] as String?
            val actual = QrPayload.parse(input)
            assertEquals("QR parse input='$input'", expected, actual)
        }

        assertNull(QrPayload.parse(null))
        assertNull(QrPayload.parse("\u0000\uD83D\uDE00"))
    }

    @Test
    fun U_ID_01_newIdReturnsLowercaseUuidV4DistinctOver10000Draws() {
        val seen = HashSet<String>(10_000)
        repeat(10_000) {
            val id = Ids.newId()
            assertEquals("UUID must be lowercase", id.lowercase(), id)
            assertTrue("UUID '$id' must match v4 format", Ids.isValidUuidV4(id))
            assertTrue("UUID collision detected: $id", seen.add(id))
        }
        assertEquals(10_000, seen.size)

        assertEquals("tpl-notify_post_office", Ids.templateTaskId("notify_post_office"))
        assertEquals("cat-miscellaneous", Ids.CATEGORY_MISCELLANEOUS_ID)
        assertEquals("spc-kitchen", Ids.systemSpaceId("kitchen"))
    }

    @Test
    fun U_SCAN_01_scanDebouncerIgnoresSamePayloadFor1500msAndAcceptsDifferentImmediately() {
        val clock = FakeClock()
        val debouncer = ScanDebouncer(clock)

        assertTrue(debouncer.shouldAccept("SM1-K7M2QD4X"))
        assertFalse(debouncer.shouldAccept("SM1-K7M2QD4X"))

        clock.advanceMillis(1_499L)
        assertFalse("Same payload at 1499ms must still be ignored", debouncer.shouldAccept("SM1-K7M2QD4X"))

        // Different payload is accepted immediately even inside cooldown
        assertTrue(debouncer.shouldAccept("SM1-9BC3TV8Z"))
        assertFalse(debouncer.shouldAccept("SM1-9BC3TV8Z"))

        // After full 1500ms cooldown, same payload is accepted again
        clock.advanceMillis(1_500L)
        assertNotNull(clock.now())
        assertTrue(debouncer.shouldAccept("SM1-9BC3TV8Z"))
    }
}
