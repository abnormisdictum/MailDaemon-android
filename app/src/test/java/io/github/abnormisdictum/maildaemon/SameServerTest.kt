package io.github.abnormisdictum.maildaemon

import io.github.abnormisdictum.maildaemon.data.sameServer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SameServerTest {
    private val server = "https://md.example.org"

    @Test
    fun pagesOfTheServerAreAllowed() {
        assertTrue(sameServer("https://md.example.org/api/v1/mail/messages/1/html?scroll=1", server))
        assertTrue(sameServer("https://MD.example.org/x", server))
        assertTrue(sameServer("https://md.example.org:443/x", server))
        assertTrue(sameServer("https://md.example.org/x", "https://md.example.org:443/"))
    }

    @Test
    fun otherHostsPortsAndSchemesAreRefused() {
        assertFalse(sameServer("https://evil.example.com/x", server))
        assertFalse(sameServer("https://md.example.org:8443/x", server))
        assertFalse(sameServer("http://md.example.org/x", server))
        assertFalse(sameServer("https://md.example.org.evil.com/x", server))
        assertFalse(sameServer("not a url", server))
    }
}
