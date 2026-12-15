package com.homecookbook.app.data.importer

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Base64
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiRecipeReaderTest {
    private val file = ImportFile("image/jpeg", byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, -1, -2))

    private val plumCake = """
        {"found":true,"name":"Plum Cake","description":"A cake","servings":8,
         "steps":["Mix","Bake"],"notes":"Nice","hasHeadings":false,
         "ingredientLines":["a","b","c","d","e","f","g"],
         "ingredients":[
          {"written":"1 cup Refined flour","name":"Refined flour","listName":"Flour","quantity":1,"unit":"cup","prep":[],"extra":"","part":"Dough"},
          {"written":"2","name":"b","listName":"","quantity":2,"unit":"pcs","prep":["softened"],"extra":""},
          {"written":"3","name":"c","listName":"","quantity":3,"unit":"g","prep":[],"extra":""},
          {"written":"4","name":"d","listName":"","quantity":4,"unit":"g","prep":[],"extra":""},
          {"written":"5","name":"e","listName":"","quantity":5,"unit":"g","prep":[],"extra":""},
          {"written":"6","name":"f","listName":"","quantity":6,"unit":"g","prep":[],"extra":""},
          {"written":"7","name":"g","listName":"","quantity":7,"unit":"g","prep":[],"extra":""}]}
    """.trimIndent()

    private fun wrap(text: String, finish: String? = null): String {
        val escaped = kotlinx.serialization.json.JsonPrimitive(text).toString()
        val fin = if (finish == null) "" else ""","finishReason":"$finish""""
        return """{"candidates":[{"content":{"parts":[{"text":$escaped}]}$fin}]}"""
    }

    private fun reader(t: FakeTransport, key: String? = "k") = GeminiRecipeReader(t) { key }

    private suspend fun GeminiRecipeReader.go(reworded: Boolean = false) =
        read(file, listOf("Refined flour"), listOf("softened"), reworded)

    @Test
    fun `request has the key header, model url, inline file and schema`() = runTest {
        val t = FakeTransport().apply { respond(200, wrap(plumCake)) }
        reader(t, "secret").go()
        val r = t.requests.single()
        assertEquals("POST", r.method)
        assertTrue(r.url.endsWith("models/gemini-flash-latest:generateContent"))
        assertEquals("secret", r.headers["x-goog-api-key"])
        val body = Json.parseToJsonElement(r.bodyText()).jsonObject
        val parts = body["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray
        val inline = parts[0].jsonObject["inlineData"]!!.jsonObject
        assertEquals("image/jpeg", inline["mimeType"]!!.jsonPrimitive.content)
        val data = inline["data"]!!.jsonPrimitive.content
        assertFalse(data.contains("\n"))
        assertEquals(Base64.getEncoder().encodeToString(file.bytes), data)
        val text = parts[1].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(text.contains("Refined flour"))
        assertTrue(text.contains("softened"))
        val fmt = body["generationConfig"]!!.jsonObject["responseFormat"]!!.jsonObject["text"]!!.jsonObject
        assertEquals("APPLICATION_JSON", fmt["mimeType"]!!.jsonPrimitive.content)
        assertEquals(ImportPrompt.schema, fmt["schema"])
    }

    @Test
    fun `answer text is read`() = runTest {
        val t = FakeTransport().apply { respond(200, wrap(plumCake)) }
        val out = reader(t).go() as ReadOutcome.Answer
        assertEquals(7, out.answer.ingredients.size)
        assertEquals("Plum Cake", out.answer.name)
        assertEquals("Dough", out.answer.ingredients[0].part) // the old hasHeadings/ingredientLines keys are ignored
    }

    @Test
    fun `answer in code fences with extra and missing fields is read`() = runTest {
        val text = "```json\n{\"found\":true,\"name\":\"X\",\"unknownField\":5,\"ingredients\":[]}\n```"
        val t = FakeTransport().apply { respond(200, wrap(text)) }
        val out = reader(t).go() as ReadOutcome.Answer
        assertEquals("", out.answer.notes)
        assertEquals("X", out.answer.name)
    }

    @Test
    fun `recitation is reported`() = runTest {
        val t = FakeTransport().apply { respond(200, """{"candidates":[{"finishReason":"RECITATION"}]}""") }
        assertEquals(ReadOutcome.Recitation, reader(t).go())
    }

    @Test
    fun `blocked prompt is refused`() = runTest {
        val t = FakeTransport().apply { respond(200, """{"promptFeedback":{"blockReason":"OTHER"}}""") }
        assertEquals(ReadOutcome.Failed(ImportFailure.REFUSED), reader(t).go())
    }

    @Test
    fun `found false is no recipe`() = runTest {
        val t = FakeTransport().apply { respond(200, wrap("""{"found":false}""")) }
        assertEquals(ReadOutcome.Failed(ImportFailure.NO_RECIPE), reader(t).go())
    }

    @Test
    fun `http errors map to failures`() = runTest {
        suspend fun codeToFailure(code: Int, body: String = "{}"): ImportFailure {
            val t = FakeTransport().apply { respond(code, body) }
            return (reader(t).go() as ReadOutcome.Failed).failure
        }
        assertEquals(ImportFailure.KEY_REFUSED, codeToFailure(400, """{"error":{"details":[{"reason":"API_KEY_INVALID"}]}}"""))
        assertEquals(ImportFailure.OTHER, codeToFailure(400))
        assertEquals(ImportFailure.KEY_REFUSED, codeToFailure(401))
        assertEquals(ImportFailure.KEY_REFUSED, codeToFailure(403))
        assertEquals(ImportFailure.LIMIT, codeToFailure(429))
        assertEquals(ImportFailure.LIMIT, codeToFailure(402))
        assertEquals(ImportFailure.NEEDS_UPDATE, codeToFailure(404))
        assertEquals(ImportFailure.OTHER, codeToFailure(500))
        assertEquals(ImportFailure.OTHER, codeToFailure(200, "not json"))
        assertEquals(ImportFailure.OTHER, codeToFailure(200, "{}"))
        assertEquals(ImportFailure.OTHER, codeToFailure(200, wrap("not json at all")))
    }

    @Test
    fun `network errors map to failures`() = runTest {
        suspend fun fails(e: java.io.IOException): ImportFailure {
            val t = FakeTransport().apply { fail(e) }
            return (reader(t).go() as ReadOutcome.Failed).failure
        }
        assertEquals(ImportFailure.NO_INTERNET, fails(UnknownHostException()))
        assertEquals(ImportFailure.NO_INTERNET, fails(ConnectException()))
        assertEquals(ImportFailure.OTHER, fails(SocketTimeoutException()))
    }

    @Test
    fun `missing key fails without a request`() = runTest {
        val t = FakeTransport()
        assertEquals(ReadOutcome.Failed(ImportFailure.NO_KEY), reader(t, null).go())
        assertTrue(t.requests.isEmpty())
    }

    @Test
    fun `reworded asks for own words`() = runTest {
        val t = FakeTransport().apply { respond(200, wrap(plumCake)); respond(200, wrap(plumCake)) }
        reader(t).go(reworded = true)
        reader(t).go(reworded = false)
        val texts = t.requests.map { it.bodyText() }
        assertTrue(texts[0].contains("own words"))
        assertFalse(texts[1].contains("own words"))
    }

    @Test
    fun `key check uses the models endpoint`() = runTest {
        val t = FakeTransport().apply {
            respond(200, "{}")
            respond(400, """{"error":{"message":"API key not valid","details":[{"reason":"API_KEY_INVALID"}]}}""")
            fail(UnknownHostException())
        }
        val r = reader(t)
        assertNull(r.checkKey("k"))
        val req = t.requests[0]
        assertEquals("GET", req.method)
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest", req.url)
        assertEquals("k", req.headers["x-goog-api-key"])
        assertEquals(ImportFailure.KEY_REFUSED, r.checkKey("k"))
        assertEquals(ImportFailure.NO_INTERNET, r.checkKey("k"))
    }

    @Test
    fun `request body is one valid JSON document whose data decodes to the exact file bytes`() = runTest {
        val big = ImportFile("application/pdf", ByteArray(100_003) { (it * 31).toByte() })
        val t = FakeTransport().apply { respond(200, wrap(plumCake)) }
        reader(t).read(big, listOf("Refined flour"), listOf("softened"), false)
        val r = t.requests.single()
        assertEquals("application/json", r.headers["Content-Type"])
        val body = Json.parseToJsonElement(r.bodyText()).jsonObject
        val inline = body["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject["inlineData"]!!.jsonObject
        assertEquals("application/pdf", inline["mimeType"]!!.jsonPrimitive.content)
        assertTrue(Base64.getDecoder().decode(inline["data"]!!.jsonPrimitive.content).contentEquals(big.bytes))
        assertFalse(r.bodyText().contains("PLACEHOLDER"))
    }

    @Test
    fun `an out of memory error while sending is too big`() = runTest {
        val t = HttpTransport { throw OutOfMemoryError() }
        assertEquals(ReadOutcome.Failed(ImportFailure.TOO_BIG), reader(FakeTransport()).let { GeminiRecipeReader(t) { "k" }.go() })
    }

    @Test
    fun `safety finish reasons without text are refusals`() = runTest {
        for (reason in listOf("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII")) {
            val t = FakeTransport().apply { respond(200, """{"candidates":[{"finishReason":"$reason"}]}""") }
            assertEquals(reason, ReadOutcome.Failed(ImportFailure.REFUSED), reader(t).go())
        }
        val other = FakeTransport().apply { respond(200, """{"candidates":[{"finishReason":"MAX_TOKENS"}]}""") }
        assertEquals(ReadOutcome.Failed(ImportFailure.OTHER), reader(other).go())
    }

    @Test
    fun `prompt defines the fields, keeps ranges and keeps the language when reworded`() {
        val plain = ImportPrompt.text(listOf("Onion"), listOf("sliced"), reworded = false)
        assertTrue(plain.contains("If an amount is a range or not a single number, set quantity to 0 and put the amount as written in extra."))
        for (field in listOf("written", "description", "steps", "notes", "servings", "part", "optional")) {
            assertTrue(field, plain.contains("$field "))
        }
        assertTrue(plain.contains("or \"\" when the line is under no heading."))
        assertTrue(plain.contains("The list's own title (such as \"Ingredients\") is not a heading."))
        assertFalse(plain.contains("when the list has no headings"))
        assertFalse(plain.contains("hasHeadings"))
        assertFalse(plain.contains("ingredientLines"))
        assertFalse(ImportPrompt.schema.toString().contains("hasHeadings"))
        assertTrue(ImportPrompt.schema.toString().contains("\"part\""))
        val item = ImportPrompt.schema["properties"]!!.jsonObject["ingredients"]!!.jsonObject["items"]!!.jsonObject
        assertEquals("boolean", item["properties"]!!.jsonObject["optional"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertTrue(item["required"]!!.jsonArray.any { it.jsonPrimitive.content == "optional" })
        assertFalse(plain.contains("own words"))
        val reworded = ImportPrompt.text(listOf("Onion"), listOf("sliced"), reworded = true)
        assertTrue(reworded.contains("own words"))
        assertTrue(reworded.contains("Keep the file's language; do not translate."))
    }

    @Test
    fun `request toString does not show the key`() {
        val r = HttpRequest("POST", "https://x", mapOf("x-goog-api-key" to "SECRET-KEY-123"), byteArrayOf(1, 2))
        assertFalse(r.toString().contains("SECRET-KEY-123"))
        assertTrue(r.toString().contains("https://x"))
    }
}
