package org.schabi.newpipe.account

import org.junit.Assert.assertEquals
import org.junit.Test

class YoutubeAccountTest {
    @Test
    fun parsesCookieHeader() {
        assertEquals(
            mapOf("SID" to "abc", "SAPISID" to "x/y=z", "LOGIN_INFO" to "q"),
            YoutubeAccount.parseCookies("SID=abc; SAPISID=x/y=z;LOGIN_INFO=q; broken")
        )
    }

    @Test
    fun sapisidHashMatchesTheWebFormula() {
        // sha1("1700000000 abc https://www.youtube.com")
        assertEquals(
            "1700000000_" + sha1Hex("1700000000 abc https://www.youtube.com"),
            YoutubeAccount.hash(1700000000, "abc")
        )
    }

    private fun sha1Hex(text: String) = java.security.MessageDigest.getInstance("SHA-1")
        .digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
