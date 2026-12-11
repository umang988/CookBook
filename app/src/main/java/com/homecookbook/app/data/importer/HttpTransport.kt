package com.homecookbook.app.data.importer

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A request; [toString] leaves out the headers (the API key) and the body (the recipe file). */
class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String>,
    val body: ByteArray?,
) {
    override fun toString(): String = "HttpRequest($method $url, body=${body?.size ?: 0} bytes)"
}

data class HttpResponse(val code: Int, val body: String)

/** The one place the app touches the network; tests swap in a fake. Throws [IOException] on network failure. */
fun interface HttpTransport {
    suspend fun send(request: HttpRequest): HttpResponse
}

/** Plain HttpURLConnection. Never logs the request (it holds the key and the recipe file). */
class UrlConnectionTransport : HttpTransport {
    override suspend fun send(request: HttpRequest): HttpResponse = withContext(Dispatchers.IO) {
        val connection = URL(request.url).openConnection() as HttpURLConnection
        coroutineScope {
            // HttpURLConnection ignores interruption; disconnecting is what stops a stuck upload or wait.
            val watcher = launch {
                try {
                    awaitCancellation()
                } finally {
                    connection.disconnect()
                }
            }
            try {
                connection.requestMethod = request.method
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                request.headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
                if (request.body != null) {
                    connection.doOutput = true
                    connection.setFixedLengthStreamingMode(request.body.size)
                    connection.outputStream.use { it.write(request.body) }
                }
                val code = connection.responseCode
                val stream = if (code >= 400) connection.errorStream else connection.inputStream
                val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                HttpResponse(code, text)
            } catch (e: IOException) {
                // A disconnect caused by cancel surfaces as an IOException; report the cancel instead.
                ensureActive()
                throw e
            } finally {
                watcher.cancel()
                connection.disconnect()
            }
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 90_000
    }
}
