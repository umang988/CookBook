package com.homecookbook.app.data.importer

import java.io.IOException

/** Records requests and answers from a queue; a queued exception is thrown instead. */
class FakeTransport : HttpTransport {
    val requests = mutableListOf<HttpRequest>()
    private val queue = ArrayDeque<Any>()

    fun respond(code: Int, body: String) = queue.addLast(HttpResponse(code, body))
    fun fail(error: IOException) = queue.addLast(error)

    override suspend fun send(request: HttpRequest): HttpResponse {
        requests += request
        return when (val next = queue.removeFirst()) {
            is IOException -> throw next
            else -> next as HttpResponse
        }
    }
}

/** The request body as text (it is sent as bytes). */
fun HttpRequest.bodyText(): String = String(body!!, Charsets.UTF_8)
