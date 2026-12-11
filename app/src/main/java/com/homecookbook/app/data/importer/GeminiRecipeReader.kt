package com.homecookbook.app.data.importer

import com.homecookbook.app.domain.ImportAnswer
import java.io.IOException
import java.io.OutputStream
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** A picture (JPEG) or PDF to read. */
class ImportFile(val mimeType: String, val bytes: ByteArray)

sealed interface ReadOutcome {
    data class Answer(val answer: ImportAnswer) : ReadOutcome
    data object Recitation : ReadOutcome
    data class Failed(val failure: ImportFailure) : ReadOutcome
}

enum class ImportFailure(val message: String) {
    NO_KEY("Google didn't accept your key."),
    NO_INTERNET("No internet. Import needs a connection; the rest of the app works without one."),
    LIMIT("Google's free limit is used up for now. Try again later or tomorrow."),
    KEY_REFUSED("Google didn't accept your key."),
    NO_RECIPE("Couldn't find a recipe in this file."),
    TOO_BIG("This file is too big to send (max 14 MB)."),
    UNREADABLE_FILE("Couldn't open this file."),
    NEEDS_UPDATE("Import needs an app update."),
    REFUSED("Google wouldn't read this recipe. You can type it in instead."),
    OTHER("Something went wrong reading the file. Try again."),
}

interface RecipeReader {
    suspend fun read(
        file: ImportFile,
        ingredientNames: List<String>,
        stateNames: List<String>,
        reworded: Boolean,
    ): ReadOutcome

    /** Null means the key is fine. */
    suspend fun checkKey(key: String): ImportFailure?
}

class GeminiRecipeReader(
    private val transport: HttpTransport,
    private val key: () -> String?,
) : RecipeReader {

    override suspend fun read(
        file: ImportFile,
        ingredientNames: List<String>,
        stateNames: List<String>,
        reworded: Boolean,
    ): ReadOutcome {
        val apiKey = key()?.takeIf { it.isNotBlank() } ?: return ReadOutcome.Failed(ImportFailure.NO_KEY)
        val response = try {
            val body = withContext(Dispatchers.Default) { buildBody(file, ingredientNames, stateNames, reworded) }
            transport.send(
                HttpRequest(
                    "POST",
                    "$BASE/models/$MODEL:generateContent",
                    mapOf("x-goog-api-key" to apiKey, "Content-Type" to "application/json"),
                    body,
                ),
            )
        } catch (e: IOException) {
            return ReadOutcome.Failed(networkFailure(e))
        } catch (e: OutOfMemoryError) {
            // A smaller file is the useful next step.
            return ReadOutcome.Failed(ImportFailure.TOO_BIG)
        }
        httpFailure(response)?.let { return ReadOutcome.Failed(it) }
        return withContext(Dispatchers.Default) { parse(response.body) }
    }

    /**
     * The JSON envelope is built once with a placeholder where the file goes; the base64 of the file is then
     * written straight into one pre-sized array between the two halves, so the (large) file is copied as few times as possible.
     */
    private fun buildBody(file: ImportFile, ingredientNames: List<String>, stateNames: List<String>, reworded: Boolean): ByteArray {
        val envelope = buildJsonObject {
            put("contents", JsonArray(listOf(buildJsonObject {
                put("parts", JsonArray(listOf(
                    buildJsonObject {
                        put("inlineData", buildJsonObject {
                            put("mimeType", file.mimeType)
                            put("data", PLACEHOLDER)
                        })
                    },
                    buildJsonObject { put("text", ImportPrompt.text(ingredientNames, stateNames, reworded)) },
                )))
            })))
            put("generationConfig", buildJsonObject {
                put("responseFormat", buildJsonObject {
                    put("text", buildJsonObject {
                        put("mimeType", "APPLICATION_JSON")
                        put("schema", ImportPrompt.schema)
                    })
                })
            })
        }.toString()
        val marker = "\"$PLACEHOLDER\""
        val at = envelope.indexOf(marker)
        val prefix = envelope.substring(0, at + 1).toByteArray(Charsets.UTF_8)
        val suffix = envelope.substring(at + marker.length - 1).toByteArray(Charsets.UTF_8)
        val encodedSize = (file.bytes.size + 2) / 3 * 4
        val out = ByteArray(prefix.size + encodedSize + suffix.size)
        System.arraycopy(prefix, 0, out, 0, prefix.size)
        System.arraycopy(suffix, 0, out, prefix.size + encodedSize, suffix.size)
        Base64.getEncoder().wrap(SlotOutputStream(out, prefix.size, encodedSize)).use { it.write(file.bytes) }
        return out
    }

    /** Writes into a fixed stretch of an existing array. */
    private class SlotOutputStream(private val target: ByteArray, private var pos: Int, size: Int) : OutputStream() {
        private val end = pos + size
        override fun write(b: Int) {
            check(pos < end)
            target[pos++] = b.toByte()
        }
        override fun write(b: ByteArray, off: Int, len: Int) {
            check(pos + len <= end)
            System.arraycopy(b, off, target, pos, len)
            pos += len
        }
    }

    override suspend fun checkKey(key: String): ImportFailure? {
        val response = try {
            transport.send(
                HttpRequest("GET", "$BASE/models/$MODEL", mapOf("x-goog-api-key" to key), null),
            )
        } catch (e: IOException) {
            return networkFailure(e)
        }
        return httpFailure(response)
    }

    private fun networkFailure(e: IOException) =
        if (e is UnknownHostException || e is ConnectException) ImportFailure.NO_INTERNET else ImportFailure.OTHER

    private fun httpFailure(response: HttpResponse): ImportFailure? = when {
        response.code < 400 -> null
        response.code == 401 || response.code == 403 -> ImportFailure.KEY_REFUSED
        response.code == 400 && response.body.contains("API_KEY_INVALID") -> ImportFailure.KEY_REFUSED
        response.code == 429 || response.code == 402 -> ImportFailure.LIMIT
        response.code == 404 -> ImportFailure.NEEDS_UPDATE
        else -> ImportFailure.OTHER
    }

    private fun parse(responseBody: String): ReadOutcome {
        val root = try {
            Json.parseToJsonElement(responseBody).jsonObject
        } catch (e: Exception) {
            return ReadOutcome.Failed(ImportFailure.OTHER)
        }
        val candidate = (root["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
        if (candidate == null) {
            val blocked = (root["promptFeedback"] as? JsonObject)?.get("blockReason") != null
            return ReadOutcome.Failed(if (blocked) ImportFailure.REFUSED else ImportFailure.OTHER)
        }
        val finish = candidate["finishReason"]?.jsonPrimitive?.contentOrNull
        if (finish == "RECITATION") return ReadOutcome.Recitation
        val refused = finish in REFUSAL_REASONS
        val parts = (candidate["content"] as? JsonObject)?.get("parts") as? JsonArray
        val text = parts?.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
            ?.joinToString("")
        if (text.isNullOrBlank()) return ReadOutcome.Failed(if (refused) ImportFailure.REFUSED else ImportFailure.OTHER)
        val answer = try {
            answerJson.decodeFromString(ImportAnswer.serializer(), stripFences(text))
        } catch (e: Exception) {
            return ReadOutcome.Failed(ImportFailure.OTHER)
        }
        return if (answer.found) ReadOutcome.Answer(answer) else ReadOutcome.Failed(ImportFailure.NO_RECIPE)
    }

    private fun stripFences(text: String): String {
        var t = text.trim()
        if (t.startsWith("```")) t = t.substringAfter('\n', "")
        if (t.endsWith("```")) t = t.removeSuffix("```")
        return t.trim()
    }

    companion object {
        private const val PLACEHOLDER = "@@FILE_DATA_7f3a9c@@"
        private val REFUSAL_REASONS = setOf("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII")
        const val MODEL = "gemini-flash-latest"
        private const val BASE = "https://generativelanguage.googleapis.com/v1beta"
        private val answerJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }
    }
}
