package com.example.graphapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceInputTest {

    @Test
    fun `garde une URL complete`() {
        assertEquals("http://192.168.1.170:3000/api/latest", normalizeUrl("http://192.168.1.170:3000/api/latest"))
        assertEquals("https://api.example.com/v1?a=1&b=2", normalizeUrl("  https://api.example.com/v1?a=1&b=2 "))
        assertEquals("HTTPS://Example.com", normalizeUrl("HTTPS://Example.com"))
    }

    @Test
    fun `sans schema, http pour une adresse locale`() {
        assertEquals("http://192.168.1.170:3000/api/latest", normalizeUrl("192.168.1.170:3000/api/latest"))
        assertEquals("http://raspberrypi:8080/data", normalizeUrl("raspberrypi:8080/data"))
        assertEquals("http://nas.local/api", normalizeUrl("nas.local/api"))
        assertEquals("http://localhost:3000", normalizeUrl("localhost:3000"))
    }

    @Test
    fun `sans schema, https pour une adresse publique`() {
        assertEquals("https://api.example.com/v1", normalizeUrl("api.example.com/v1"))
        assertEquals("https://8.8.8.8/x", normalizeUrl("8.8.8.8/x"))
    }

    @Test
    fun `refuse les adresses invalides`() {
        listOf(
            "", "   ", "ftp://example.com", "http://", "http:///api", "exemple .com", "http://a b",
            // Port non numérique : trouvé en test sur l'émulateur.
            "http://192.168.1.170:300RDC", "192.168.1.170:abc/api",
        )
            .forEach { assertNull("« $it » devrait être refusée", normalizeUrl(it)) }
    }

    @Test
    fun `reconnait les adresses du reseau local`() {
        listOf("10.0.0.2", "172.16.0.1", "172.31.255.255", "192.168.1.170", "127.0.0.1", "169.254.1.1", "box.home.arpa", "pi.lan")
            .forEach { assertTrue(it, isLocalHost(it)) }
        listOf("172.32.0.1", "192.169.1.1", "8.8.8.8", "example.com", "300.168.1.1")
            .forEach { assertFalse(it, isLocalHost(it)) }
    }

    @Test
    fun `lit les en-tetes ligne par ligne`() {
        val input = "Authorization: Bearer abc123\n\n  X-Api-Key:k\nX-Time: 12:30"
        assertEquals(
            HeadersInput.Valid(
                listOf(
                    Header("Authorization", "Bearer abc123"),
                    Header("X-Api-Key", "k"),
                    Header("X-Time", "12:30"),
                ),
            ),
            parseHeaders(input),
        )
        assertEquals(HeadersInput.Valid(emptyList()), parseHeaders("  \n"))
    }

    @Test
    fun `signale la premiere ligne invalide`() {
        assertEquals(HeadersInput.InvalidLine(1), parseHeaders("Bearer abc123"))
        assertEquals(HeadersInput.InvalidLine(2), parseHeaders("A: 1\n: sans nom"))
        assertEquals(HeadersInput.InvalidLine(1), parseHeaders("Mon en-tete: x"))
    }

    @Test
    fun `la forme texte des en-tetes se relit`() {
        val headers = listOf(Header("Authorization", "Bearer abc"), Header("Accept-Language", "fr"))
        assertEquals(HeadersInput.Valid(headers), parseHeaders(formatHeaders(headers)))
    }
}
