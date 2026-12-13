package com.calcsuite.ai

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.ok
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * A picture to send to a provider.
 *
 * The image is kept as raw bytes and the media type is recorded, because the
 * providers differ in how they want the two: OpenAI-compatible providers take
 * a data URL, Anthropic takes base64 with a media type, and Gemini takes
 * base64 with a MIME type.
 */
data class AiImage(
    val bytes: ByteArray,
    val mediaType: String,
) {
    /** The bytes as base64, which is what every provider needs. */
    fun base64(): String = java.util.Base64.getEncoder().encodeToString(bytes)

    /** The bytes as a data URL, which is what the OpenAI shape needs. */
    fun dataUrl(): String = "data:$mediaType;base64,${base64()}"

    override fun equals(other: Any?): Boolean =
        other is AiImage && mediaType == other.mediaType && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = 31 * bytes.contentHashCode() + mediaType.hashCode()

    companion object {
        const val JPEG = "image/jpeg"
        const val PNG = "image/png"
        const val WEBP = "image/webp"

        /**
         * The media type that matches the bytes.
         *
         * The type is read from the file itself rather than from its name,
         * because the providers look at the content.
         */
        fun mediaTypeOf(bytes: ByteArray): String? = when {
            bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte() -> JPEG
            bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte() -> PNG
            bytes.size >= 12 &&
                bytes[0] == 0x52.toByte() &&
                bytes[1] == 0x49.toByte() &&
                bytes[2] == 0x46.toByte() &&
                bytes[3] == 0x46.toByte() &&
                bytes[8] == 0x57.toByte() &&
                bytes[9] == 0x45.toByte() &&
                bytes[10] == 0x42.toByte() &&
                bytes[11] == 0x50.toByte() -> WEBP
            else -> null
        }
    }
}

/**
 * What the user asked the provider.
 *
 * The prompt and the picture are separate so that the same request can be
 * built for any provider.
 */
data class AiPrompt(
    /** The instructions that describe the task. */
    val system: String,
    /** The question about the picture. */
    val user: String,
    /** The picture, when the request has one. */
    val image: AiImage? = null,
)

/**
 * Sends a prompt to a provider and reads the reply.
 *
 * The provider's own shape is used for both the request and the reply, so
 * each provider behaves the way its own documentation says.
 */
class AiClient(
    private val provider: AiProvider,
    private val apiKey: String,
    private val model: String,
    private val transport: AiTransport = HttpTransport(),
    private val timeoutMillis: Int = 60_000,
) {

    /** The reply from the provider. */
    data class Reply(val text: String)

    /**
     * Asks the provider to interpret the prompt.
     *
     * The errors are the ones the app shows the user: an unusable key, a
     * model the provider does not have, a spent quota, a timeout and the
     * provider being down are all told apart, because the user can do
     * something about each of them.
     */
    suspend fun ask(prompt: AiPrompt): CalcResult<Reply> {
        if (apiKey.isBlank()) {
            return err(ErrorKind.InvalidInput, "No API key has been entered for ${provider.label}.")
        }
        if (model.isBlank()) {
            return err(ErrorKind.InvalidInput, "No model has been entered for ${provider.label}.")
        }
        val request = buildRequest(prompt)
        val response = try {
            // The request is made off the main thread, and the work is
            // cancelled when the caller goes away, so that a request that is
            // no longer wanted does not go on.
            // 25-F28 (Low): timeoutMillis used to be a dead constructor
            // parameter (the transport hardcoded 60s). It now bounds the
            // whole send; the real transport disconnects on cancellation,
            // so a timeout ends the wait instead of leaving it running.
            withContext(Dispatchers.IO) {
                if (timeoutMillis > 0) {
                    withTimeout(timeoutMillis.toLong()) { transport.send(request) }
                } else {
                    transport.send(request)
                }
            }
        } catch (e: TimeoutCancellationException) {
            // A timeout of our own (25-F28) reads as "did not answer in
            // time"; a caller cancellation also surfaces this way, so only
            // map it while the parent job is still active.
            if (currentCoroutineContext().isActive) {
                return err(ErrorKind.Unavailable, "The provider did not answer in time.")
            }
            throw e
        } catch (e: AiTransportException) {
            return err(e.kind, e.message)
        } catch (e: CancellationException) {
            throw e
        }
        return parseResponse(response)
    }

    /** The request that would be sent, for the tests and for the connection check. */
    fun buildRequest(prompt: AiPrompt): AiRequest = when (provider.format) {
        AiWireFormat.OPENAI_CHAT -> buildOpenAiRequest(prompt)
        AiWireFormat.ANTHROPIC_MESSAGES -> buildAnthropicRequest(prompt)
        AiWireFormat.GEMINI_CONTENT -> buildGeminiRequest(prompt)
    }

    private fun buildOpenAiRequest(prompt: AiPrompt): AiRequest {
        val content = JSONArray()
        prompt.image?.let { image ->
            content.put(
                JSONObject()
                    .put("type", "image_url")
                    .put("image_url", JSONObject().put("url", image.dataUrl())),
            )
        }
        content.put(JSONObject().put("type", "text").put("text", prompt.user))
        val body = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", prompt.system))
                    .put(JSONObject().put("role", "user").put("content", content)),
            )
        // 25-F36 (Low): no max_tokens on the OpenAI shape. Anthropic
        // requires the field (kept in buildAnthropicRequest), but newer
        // OpenAI reasoning models reject max_tokens in favour of
        // max_completion_tokens and answered every request with a 400.
        // The reply size stays bounded by the response read cap.
        return AiRequest(
            url = provider.urlFor(model),
            method = "POST",
            headers = mapOf(
                "Authorization" to "Bearer $apiKey",
                "Content-Type" to "application/json",
            ),
            body = body.toString(),
        )
    }

    private fun buildAnthropicRequest(prompt: AiPrompt): AiRequest {
        val content = JSONArray()
        prompt.image?.let { image ->
            content.put(
                JSONObject()
                    .put("type", "image")
                    .put(
                        "source",
                        JSONObject()
                            .put("type", "base64")
                            .put("media_type", image.mediaType)
                            .put("data", image.base64()),
                    ),
            )
        }
        content.put(JSONObject().put("type", "text").put("text", prompt.user))
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 4096)
            .put("system", prompt.system)
            .put(
                "messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", content)),
            )
        return AiRequest(
            url = provider.urlFor(model),
            method = "POST",
            headers = mapOf(
                "x-api-key" to apiKey,
                "anthropic-version" to "2023-06-01",
                "Content-Type" to "application/json",
            ),
            body = body.toString(),
        )
    }

    private fun buildGeminiRequest(prompt: AiPrompt): AiRequest {
        val parts = JSONArray()
        prompt.image?.let { image ->
            parts.put(
                JSONObject()
                    .put("inline_data", JSONObject().put("mime_type", image.mediaType).put("data", image.base64())),
            )
        }
        parts.put(JSONObject().put("text", prompt.user))
        val body = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", parts),
                ),
            )
            .put(
                "systemInstruction",
                JSONObject()
                    .put("parts", JSONArray().put(JSONObject().put("text", prompt.system))),
            )
            .put("generationConfig", JSONObject().put("maxOutputTokens", 4096))
        return AiRequest(
            url = provider.urlFor(model),
            method = "POST",
            headers = mapOf(
                "x-goog-api-key" to apiKey,
                "Content-Type" to "application/json",
            ),
            body = body.toString(),
        )
    }

    /** Reads the reply in the provider's own shape. */
    fun parseResponse(response: String): CalcResult<Reply> {
        val root = try {
            JSONObject(response)
        } catch (e: Exception) {
            return err(ErrorKind.Syntax, "The reply from ${provider.label} could not be read.")
        }
        // The error shapes the providers use are different, so they are all
        // looked for before the reply is read.
        findApiError(root)?.let { return err(it.first, it.second) }

        // 25-F30 (Low): a reply cut short by the output cap is an Overflow,
        // whichever shape carried it. Only the OpenAI finish_reason was
        // checked before; Anthropic max_tokens and Gemini MAX_TOKENS fell
        // through to a generic empty/unreadable error (or a partial reply
        // presented as complete). The signal wins over partial text: a
        // truncated JSON tool call must not be run as if it were whole.
        val truncated = when (provider.format) {
            AiWireFormat.OPENAI_CHAT ->
                root.optJSONArray("choices")?.optJSONObject(0)?.optString("finish_reason") == "length"
            AiWireFormat.ANTHROPIC_MESSAGES -> root.optString("stop_reason") == "max_tokens"
            AiWireFormat.GEMINI_CONTENT ->
                root.optJSONArray("candidates")?.optJSONObject(0)?.optString("finishReason") == "MAX_TOKENS"
        }
        if (truncated) {
            return err(
                ErrorKind.Overflow,
                "The reply from ${provider.label} was cut short. Try a shorter problem.",
            )
        }

        val text = when (provider.format) {
            // 25-F24: OpenAI-compatible providers may answer with content as
            // an array of parts ({"type":"text","text":...}) rather than a
            // plain string; optString on an array yields "", so the parts
            // are read and joined here.
            AiWireFormat.OPENAI_CHAT -> root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.opt("content")
                ?.let { contentText(it) }
                ?.takeIf { it.isNotBlank() }

            // 25-F24: every text block counts, not only the first.
            AiWireFormat.ANTHROPIC_MESSAGES -> root.optJSONArray("content")
                ?.let { array ->
                    (0 until array.length())
                        .mapNotNull { array.optJSONObject(it) }
                        .filter { it.optString("type") == "text" }
                        .joinToString("") { it.optString("text") }
                        .takeIf { it.isNotBlank() }
                }

            AiWireFormat.GEMINI_CONTENT -> root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.let { array ->
                    (0 until array.length())
                        .mapNotNull { array.optJSONObject(it) }
                        .joinToString("") { it.optString("text") }
                        .takeIf { it.isNotBlank() }
                }
        }
        if (text.isNullOrBlank()) {
            return err(ErrorKind.Syntax, "The reply from ${provider.label} was empty.")
        }
        return ok(Reply(text))
    }

    /**
     * The text of one content value: a plain string, or the text parts of an
     * array of parts, joined in order (25-F24).
     */
    private fun contentText(content: Any): String = when (content) {
        is String -> content
        is JSONArray -> (0 until content.length())
            .mapNotNull { content.optJSONObject(it) }
            .joinToString("") { part ->
                part.optString("text").ifBlank { part.optString("content") }
            }
        else -> ""
    }

    /** The error the provider reported, if it reported one. */
    private fun findApiError(root: JSONObject): Pair<ErrorKind, String>? {
        val error = root.optJSONObject("error") ?: return null
        val raw = error.optString("message").ifBlank { "The provider reported an error." }
        val type = error.optString("type") + " " + error.optString("code")
        // The reply does not always carry the status, so the kind of problem
        // is worked out from the words the provider used.
        val status = guessStatus(raw, type)
        return classify(status = status, message = raw, type = type)
    }

    /**
     * The status the provider's own words point at.
     *
     * The reply often has no status, but the wording says what went wrong:
     * a key that was refused, a model that is not there, a spent quota.
     */
    private fun guessStatus(message: String, type: String): Int {
        val text = (message + " " + type).lowercase()
        return when {
            text.contains("api key") || text.contains("unauthorized") ||
                text.contains("authentication") || text.contains("permission") -> 401
            text.contains("rate limit") || text.contains("quota") ||
                text.contains("too many requests") -> 429
            text.contains("model") && (text.contains("not found") ||
                text.contains("does not exist") || text.contains("unknown") ||
                text.contains("no such")) -> 404
            text.contains("image") || text.contains("vision") ||
                text.contains("multimodal") -> 400
            else -> 0
        }
    }

    companion object {
        /** The largest provider reply this app is willing to hold in memory. */
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024

        /**
         * Reads a reply, refusing a body larger than [limit] bytes.
         *
         * The read stops at limit+1 bytes, so an oversized provider answer is
         * rejected before it can grow the buffer without bound. Kept pure so
         * the cap can be tested without a network connection.
         */
        internal fun readBounded(stream: InputStream, limit: Int): String {
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val room = limit + 1 - total
                if (room <= 0) {
                    throw AiTransportException(
                        ErrorKind.Unavailable,
                        "The provider's answer was too large.",
                    )
                }
                val read = stream.read(chunk, 0, minOf(chunk.size, room))
                if (read <= 0) break
                total += read
                if (total > limit) {
                    throw AiTransportException(
                        ErrorKind.Unavailable,
                        "The provider's answer was too large.",
                    )
                }
                buffer.write(chunk, 0, read)
            }
            return buffer.toString(Charsets.UTF_8.name())
        }

        /**
         * The provider's own words, with anything that looks like a key taken
         * out.
         *
         * A provider sometimes repeats the key, or part of it, in its error,
         * and that must not be shown to the user. This is pure so it can be
         * tested on its own, and so both the JSON error path and the raw HTTP
         * error path use exactly the same rule.
         */
        fun redact(message: String): String {
            val cleaned = message
                .replace(Regex("(sk|pk|rk|key|api)[-_][A-Za-z0-9_\\-]{4,}"), "[the key]")
                .replace(Regex("[A-Za-z0-9_\\-]{28,}"), "[hidden]")
            return if (cleaned.length > 200) cleaned.take(200) + "…" else cleaned
        }

        /**
         * Turns a provider's error into one the app shows.
         *
         * The HTTP status says what kind of problem it is: 401 and 403 mean
         * the key is wrong, 404 means the model is not there, 429 means the
         * quota is spent, and 5xx means the provider is having trouble.
         *
         * Any words echoed to the user are redacted first: a 5xx body in
         * particular used to be shown verbatim, which could leak the key back
         * to the screen the user is looking at.
         */
        fun classify(status: Int, message: String, type: String = ""): Pair<ErrorKind, String> {
            val safe = redact(message)
            val text = type.lowercase()
            return when {
                status == 401 || status == 403 ->
                    ErrorKind.InvalidInput to "The API key was refused. Check the key and try again."
                status == 404 || text.contains("model") && text.contains("not") ->
                    ErrorKind.InvalidInput to "The provider does not have that model. Check the model name."
                status == 429 || text.contains("rate") || text.contains("quota") ->
                    ErrorKind.Overflow to "The quota is spent or the request was made too quickly. Try again later."
                status == 413 ->
                    ErrorKind.Overflow to "The image is too large for this provider."
                status >= 500 ->
                    ErrorKind.Unavailable to safe.ifBlank { "The provider is having trouble." }
                // 25-F29 (Low): the hint used to recheck only the type for
                // "image", so a vision error carried in the message alone
                // (which guessStatus maps to 400) showed raw provider text.
                status == 400 && (
                    text.contains("image") || text.contains("vision") ||
                        text.contains("multimodal") ||
                        message.lowercase().let { hint ->
                            hint.contains("image") || hint.contains("vision") ||
                                hint.contains("multimodal")
                        }
                    ) ->
                    ErrorKind.InvalidInput to
                        "This model cannot read images. Choose a model that supports pictures."
                else ->
                    ErrorKind.InvalidInput to safe.ifBlank { "The provider rejected the request." }
            }
        }
    }
}

/** One HTTP request. */
data class AiRequest(
    val url: String,
    val method: String,
    val headers: Map<String, String>,
    val body: String,
)

/** A failure while talking to the provider. */
class AiTransportException(
    val kind: ErrorKind,
    override val message: String,
) : Exception(message)

/**
 * Sends a request.
 *
 * The tests replace this, so no request is made in them.
 */
interface AiTransport {
    /** Sends the request and returns the body of the reply. */
    suspend fun send(request: AiRequest): String
}

/**
 * The real transport, over `HttpURLConnection`.
 *
 * The app has no networking library and does not need one: the request is a
 * single POST with a JSON body and a JSON reply.
 */
class HttpTransport : AiTransport {
    override suspend fun send(request: AiRequest): String = withContext(Dispatchers.IO) {
        val connection = (URL(request.url).openConnection() as HttpURLConnection).apply {
            requestMethod = request.method
            connectTimeout = 60_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            request.headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        // When the request is cancelled, the connection is closed, so that
        // the wait for the answer ends at once.
        val handle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause: Throwable? ->
            connection.disconnect()
        }
        try {
            connection.outputStream.use { it.write(request.body.toByteArray()) }
            val status = connection.responseCode
            // Refuse a declared oversized answer before reading any of it.
            if (connection.getHeaderFieldLong("Content-Length", -1L) > AiClient.MAX_RESPONSE_BYTES) {
                throw AiTransportException(ErrorKind.Unavailable, "The provider's answer was too large.")
            }
            val stream: InputStream? =
                if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.let { AiClient.readBounded(it, AiClient.MAX_RESPONSE_BYTES) } ?: ""
            if (status !in 200..299) {
                // Redact before classification: for 5xx the provider's own
                // words are echoed to the UI, and they can contain the key.
                val message = AiClient.redact(extractMessage(text))
                val (kind, shown) = AiClient.classify(status, message)
                throw AiTransportException(kind, shown)
            }
            text
        } catch (e: AiTransportException) {
            throw e
        } catch (e: UnknownHostException) {
            throw AiTransportException(ErrorKind.Unavailable, "There is no connection to ${request.url}.")
        } catch (e: SocketTimeoutException) {
            throw AiTransportException(ErrorKind.Unavailable, "The provider did not answer in time.")
        } catch (e: Exception) {
            if (currentCoroutineContext().isActive) {
                throw AiTransportException(ErrorKind.Unavailable, "The provider could not be reached.")
            }
            throw e
        } finally {
            handle?.dispose()
            connection.disconnect()
        }
    }

    /** The message inside an error body, when there is one. */
    private fun extractMessage(text: String): String = try {
        val root = JSONObject(text)
        root.optJSONObject("error")?.optString("message")
            ?: root.optString("message")
    } catch (e: Exception) {
        ""
    }
}
