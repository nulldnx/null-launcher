package com.nulldnx.launcher

import com.nulldnx.launcher.util.ClickToChatHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClickToChatHelperTest {

    @Test
    fun testIsPossiblePhoneNumber() {
        assertTrue(ClickToChatHelper.isPossiblePhoneNumber("04120000000"))
        assertTrue(ClickToChatHelper.isPossiblePhoneNumber("+58 414 123 4567"))
        assertTrue(ClickToChatHelper.isPossiblePhoneNumber("(0424) 555-1234"))
        assertTrue(ClickToChatHelper.isPossiblePhoneNumber("+14155552671"))

        assertFalse(ClickToChatHelper.isPossiblePhoneNumber("whatsapp"))
        assertFalse(ClickToChatHelper.isPossiblePhoneNumber("5*6"))
        assertFalse(ClickToChatHelper.isPossiblePhoneNumber("12")) // too short
        assertFalse(ClickToChatHelper.isPossiblePhoneNumber(""))
    }

    @Test
    fun testVenezuelanLeadingZeroParsing() {
        val parsed = ClickToChatHelper.parsePhoneNumber("04120000000")
        assertEquals("584120000000", parsed.internationalDigits)
        assertEquals("+58 412 000 0000", parsed.formattedDisplay)
        assertEquals("VENEZUELA", parsed.country)
    }

    @Test
    fun testVenezuelanCountryCodeParsing() {
        val parsed = ClickToChatHelper.parsePhoneNumber("584141234567")
        assertEquals("584141234567", parsed.internationalDigits)
        assertEquals("+58 414 123 4567", parsed.formattedDisplay)
        assertEquals("VENEZUELA", parsed.country)
    }

    @Test
    fun testVenezuelanShortFormatParsing() {
        val parsed = ClickToChatHelper.parsePhoneNumber("4249876543")
        assertEquals("584249876543", parsed.internationalDigits)
        assertEquals("+58 424 987 6543", parsed.formattedDisplay)
        assertEquals("VENEZUELA", parsed.country)
    }

    @Test
    fun testInternationalWithPlusParsing() {
        val parsed = ClickToChatHelper.parsePhoneNumber("+1 415 555 2671")
        assertEquals("14155552671", parsed.internationalDigits)
        assertEquals("+14155552671", parsed.formattedDisplay)
        assertEquals("INTERNACIONAL", parsed.country)
    }
}
