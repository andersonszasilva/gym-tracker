package dev.gymtracker.app.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkHostTest {

    @Test
    fun `enderecos locais exigem a permissao`() {
        listOf(
            "http://10.0.2.2:8081/",       // host visto pelo emulador
            "http://localhost:8081/",      // adb reverse
            "http://127.0.0.1:8081/",
            "http://192.168.0.10/",
            "http://172.16.5.4/",
            "http://172.31.255.1/",
        ).forEach { assertTrue(it, isLocalNetworkHost(it)) }
    }

    @Test
    fun `enderecos publicos e nomes de dominio nao exigem`() {
        listOf(
            "http://20.201.10.5/",         // IP público (ingress do AKS)
            "http://172.32.0.1/",
            "https://api.gymtracker.dev/",
            "https://change.me/",
            "nao-e-url",
        ).forEach { assertFalse(it, isLocalNetworkHost(it)) }
    }
}
