package com.ivor.ivormusic.data.proxy

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.ProtocolException
import java.net.SocketException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class ProxyTesterTest {

    @Test
    fun readsCloudflareTrace() {
        val trace = ProxyTester.parseTrace("fl=1\nh=www.cloudflare.com\nip=203.0.113.7\nloc=DE\nwarp=off\n")
        assertEquals("203.0.113.7", trace["ip"])
        assertEquals("DE", trace["loc"])
    }

    @Test
    fun namesWhatWentWrong() {
        assertEquals(ProxyProblem.NOT_FOUND, ProxyTester.classify(UnknownHostException("proxy.example")))
        assertEquals(ProxyProblem.UNREACHABLE, ProxyTester.classify(ConnectException("Connection refused")))
        assertEquals(ProxyProblem.SIGN_IN_REFUSED, ProxyTester.classify(SocketException("SOCKS : authentication failed")))
        assertEquals(ProxyProblem.SIGN_IN_REFUSED, ProxyTester.classify(IOException("Failed to authenticate with proxy")))
        assertEquals(ProxyProblem.NOT_A_PROXY, ProxyTester.classify(SocketException("Malformed reply from SOCKS server")))
        assertEquals(ProxyProblem.DESTINATION_REFUSED, ProxyTester.classify(SocketException("SOCKS: Connection refused")))
        assertEquals(ProxyProblem.DESTINATION_REFUSED, ProxyTester.classify(IOException("Unexpected response code for CONNECT: 403")))
        assertEquals(ProxyProblem.TLS_BROKEN, ProxyTester.classify(SSLHandshakeException("bad cert")))
        assertEquals(ProxyProblem.TIMED_OUT, ProxyTester.classify(InterruptedIOException("timeout")))
        assertEquals(ProxyProblem.NOT_A_PROXY, ProxyTester.classify(ProtocolException("unexpected end of stream")))
        assertEquals(ProxyProblem.UNREACHABLE, ProxyTester.classify(IOException("wrapped", ConnectException("refused"))))
        assertEquals(ProxyProblem.OTHER, ProxyTester.classify(IllegalStateException("?")))
    }
}
