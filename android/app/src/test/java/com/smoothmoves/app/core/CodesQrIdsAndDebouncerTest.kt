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
    fun U_CODE_01_sequentialBoxCodesAndNewJoinCodesFollowContractV31() {
        val expectedAlphabet = vectors["alphabet"] as String
        assertEquals(expectedAlphabet, Codes.ALPHABET)
        assertEquals(32, Codes.ALPHABET.length)

        // Sequential per-member box codes: JK-01 .. JK-120
        val batch120 = Codes.nextSequentialBoxCodes("JK", existingShortCodes = emptySet(), count = 120)
        assertEquals(120, batch120.size)
        assertEquals(120, batch120.toSet().size)
        assertEquals("JK-01", batch120[0])
        assertEquals("JK-09", batch120[8])
        assertEquals("JK-10", batch120[9])
        assertEquals("JK-99", batch120[98])
        assertEquals("JK-100", batch120[99])
        assertEquals("JK-120", batch120[119])
        assertTrue(batch120.all(Codes::isValidShortCode))

        // Per-member sequences advance independently after highest existing number for that prefix
        val existing = setOf("JK-01", "JK-04", "AL-09")
        assertEquals("JK-05", Codes.nextSequentialBoxCode("JK", existing))
        assertEquals("AL-10", Codes.nextSequentialBoxCode("AL", existing))
        assertEquals("SM-01", Codes.nextSequentialBoxCode("SM", existing))

        // Join codes use Crockford Base32 length 10 and avoid collisions
        val alphabetSet = Codes.ALPHABET.toSet()
        val firstCollisionCode = Codes.newJoinCode(existing = emptySet(), random = Random(42L))
        val secondDrawSkippingCollision = Codes.newJoinCode(
            existing = setOf(firstCollisionCode),
            random = Random(42L),
        )
        assertFalse(secondDrawSkippingCollision == firstCollisionCode)

        val seeded = Random(20261202L)
        val generated = HashSet<String>(10_000)
        repeat(10_000) {
            val code = Codes.newJoinCode(existing = generated, random = seeded)
            assertEquals(Codes.JOIN_CODE_LENGTH, code.length)
            assertTrue("All chars must belong to Crockford base32", code.all { it in alphabetSet })
            assertTrue("Duplicate join code generated: $code", generated.add(code))
        }
        assertEquals(10_000, generated.size)
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun U_CODE_02_normalisePassesAllJoinAndBoxVectorsAndFormatRoundTrips() {
        val cases = vectors["normalise"] as List<Map<String, Any?>>
        assertTrue(cases.isNotEmpty())

        cases.forEach { entry ->
            val input = entry["input"] as String
            val length = (entry["length"] as Long).toInt()
            val expected = entry["expected"] as String?
            val actual = Codes.normalise(input, length)
            assertEquals("Join normalise Input='$input' length=$length", expected, actual)
        }

        val boxCases = vectors["boxCodeNormalise"] as List<Map<String, Any?>>
        assertTrue(boxCases.isNotEmpty())
        boxCases.forEach { entry ->
            val input = entry["input"] as String
            val expected = entry["expected"] as String?
            val actual = Codes.normaliseBoxCode(input)
            assertEquals("Box normalise Input='$input'", expected, actual)
        }

        // Contract invariant 1: parse(format(code)) == code
        val sampleShort = "JK-01"
        val formattedShort = Codes.formatShortCode(sampleShort)
        assertEquals("JK-01", formattedShort)
        assertEquals(sampleShort, Codes.normaliseBoxCode(formattedShort))

        val sampleJoin = "AB12CD34XZ"
        val formattedJoin = Codes.formatJoinCode(sampleJoin)
        assertEquals("AB12C-D34XZ", formattedJoin)
        assertEquals(sampleJoin, Codes.normalise(formattedJoin, Codes.JOIN_CODE_LENGTH))

        // Manual entry pasted SM1- payload & O/I/L digit tolerance support
        assertEquals("JK-01", Codes.normaliseManualBoxInput("SM1-jk-01"))
        assertEquals("JK-01", Codes.normaliseManualBoxInput("sm1-jk-oi"))
        assertEquals("OIL-10", Codes.normaliseManualBoxInput("oil-lo"))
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

        assertTrue(debouncer.shouldAccept("SM1-JK-01"))
        assertFalse(debouncer.shouldAccept("SM1-JK-01"))

        clock.advanceMillis(1_499L)
        assertFalse("Same payload at 1499ms must still be ignored", debouncer.shouldAccept("SM1-JK-01"))

        // Different payload is accepted immediately even inside cooldown
        assertTrue(debouncer.shouldAccept("SM1-AL-02"))
        assertFalse(debouncer.shouldAccept("SM1-AL-02"))

        // After full 1500ms cooldown, same payload is accepted again
        clock.advanceMillis(1_500L)
        assertNotNull(clock.now())
        assertTrue(debouncer.shouldAccept("SM1-AL-02"))
    }
}
