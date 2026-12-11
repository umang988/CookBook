package com.homecookbook.app.data.importer

import java.net.ServerSocket
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlConnectionTransportTest {
    @Test
    fun `cancelling stops a request the server never answers`() = runBlocking {
        ServerSocket(0).use { server ->
            val accepted = async(Dispatchers.IO) { server.accept() }
            val call = async(start = CoroutineStart.DEFAULT) {
                UrlConnectionTransport().send(
                    HttpRequest("GET", "http://127.0.0.1:${server.localPort}/", emptyMap(), null),
                )
            }
            val socket = withTimeout(5_000) { accepted.await() }
            val started = System.nanoTime()
            // The server has the connection and stays silent; the transport is now waiting for a reply.
            withTimeout(5_000) { call.cancelAndJoin() }
            val tookMs = (System.nanoTime() - started) / 1_000_000
            socket.close()
            assertTrue("cancel took ${tookMs} ms", tookMs < 3_000)
        }
    }
}
