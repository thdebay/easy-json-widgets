package com.example.graphapp.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkTest {

    @Test
    fun `reconnait les adresses du reseau local`() {
        // Adresses littérales et noms .local : aucune résolution DNS, test hors ligne.
        listOf(
            "192.168.1.170", "10.0.0.2", "172.16.5.4", "172.31.255.1", "169.254.10.1",
            "fe80::1", "[fd12:3456::1]", "fc00::1",
            "raspberrypi.local", "NAS.LOCAL", "nas.local.",
        ).forEach { assertTrue(it, isOnLocalNetwork(it)) }
    }

    @Test
    fun `ne prend pas pour locales les adresses publiques ni le telephone lui-meme`() {
        listOf("8.8.8.8", "172.32.0.1", "100.64.0.1", "2001:db8::1", "127.0.0.1", "::1")
            .forEach { assertFalse(it, isOnLocalNetwork(it)) }
    }

    @Test
    fun `sans autorisation, une adresse locale echoue aussitot`() = runBlocking {
        // Sans ce contrôle, la connexion attendrait 10 s avant d'expirer.
        listOf("http://192.168.1.170:3000/api/latest", "http://domotique.local/api").forEach {
            assertEquals(it, FetchResult.Failure(FetchError.LocalNetworkDenied), JsonFetcher.fetch(it, emptyList(), localNetworkAllowed = false))
        }
    }

    @Test
    fun `une URL malformee est signalee comme invalide`() = runBlocking {
        assertEquals(FetchResult.Failure(FetchError.InvalidUrl), JsonFetcher.fetch("http://a b/", emptyList()))
    }
}
