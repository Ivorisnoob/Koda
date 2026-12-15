package com.ivor.ivormusic.data

import com.ivor.ivormusic.data.lossless.LosslessTransport
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.InetAddress

class LosslessTransportTest {
    @Test fun privateAndLocalDestinations() {
        for (host in listOf("127.0.0.1", "::1", "fc00::1", "169.254.169.254", "192.168.1.2", "100.64.0.1")) {
            assertFalse(LosslessTransport.publicAddress(InetAddress.getByName(host)))
        }
        assertTrue(LosslessTransport.publicAddress(InetAddress.getByName("8.8.8.8")))
    }

    @Test fun unapprovedDestinationsFailBeforeDial() {
        val transport = LosslessTransport(NetworkPolicy.builder("Fixture").build()) { emptyList() }
        for (url in listOf("https://127.0.0.1/", "http://example.com/", "https://a:b@example.com/")) {
            assertThrows(IOException::class.java) {
                transport.newCall(Request.Builder().url(url).build()).execute().close()
            }
        }
    }
}
