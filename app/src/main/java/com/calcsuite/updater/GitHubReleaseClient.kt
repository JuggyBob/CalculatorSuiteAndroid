package com.calcsuite.updater

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The owner of the repository the releases are published in. */
const val RELEASE_OWNER = "JuggyBob"

/** The repository the releases are published in. */
const val RELEASE_REPOSITORY = "CalculatorSuiteAndroid"

/**
 * Where the information about the newest release comes from.
 *
 * The updater and the About screen both use this, so that they always show
 * the same release.
 */
interface ReleaseSource {
    /** The newest published release. */
    suspend fun latestRelease(): ReleaseInfo
}

/**
 * Thrown when the release information cannot be read.
 *
 * The message is meant for the person using the app: it says what went wrong
 * in plain words.
 */
class ReleaseUnavailableException(message: String) : Exception(message)

/**
 * Reads the newest release from the GitHub releases API.
 *
 * The API is public, so no token is needed and none is kept in the app. The
 * request is made on a background thread and never blocks the screen.
 */
class GitHubReleaseClient(
    private val owner: String = RELEASE_OWNER,
    private val repository: String = RELEASE_REPOSITORY,
) : ReleaseSource {

    /** The largest release JSON this app is willing to read (2 MiB). */
    companion object {
        const val MAX_JSON_BYTES = 2 * 1024 * 1024
    }

    override suspend fun latestRelease(): ReleaseInfo = withContext(Dispatchers.IO) {
        val address = ReleaseParser.latestReleaseUrl(owner, repository)
        // 28-F5: connection creation sits inside the try below. URL
        // construction or openConnection can fail before the guarded
        // region instead (malformed host, a non-HTTP connection), and that
        // failure must be mapped like every other fetch failure.
        var connection: HttpURLConnection? = null
        var onCompletion: DisposableHandle? = null
        try {
            val conn = (URL(address).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "CalcSuite-Android")
            }
            connection = conn
            // Leaving the screen cancels the caller's job. Disconnect from
            // the job itself so a read blocked on a socket is interrupted
            // too, not left to run until the socket timeout expires.
            onCompletion = coroutineContext[Job]?.invokeOnCompletion { conn.disconnect() }
            val status = conn.responseCode
            // responseCode is what follows redirects; check where we actually
            // ended up before reading anything from the stream.
            if (!SafeLinks.isAllowedReleaseHost(conn.url.toString())) {
                throw ReleaseUnavailableException("The release came from an unexpected address.")
            }
            val stream: InputStream? =
                if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { readAll(it, MAX_JSON_BYTES) } ?: ""
            when {
                status == 404 ->
                    throw ReleaseUnavailableException("There is no published release yet.")
                status == 403 || status == 429 ->
                    throw ReleaseUnavailableException(
                        "GitHub is asking for fewer requests just now. Try again in a little while.",
                    )
                status !in 200..299 ->
                    throw ReleaseUnavailableException(
                        "GitHub could not be reached (it answered with $status).",
                    )
            }
            ReleaseParser.parse(text) ?: throw ReleaseUnavailableException(
                "The information about the newest release could not be read.",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: ReleaseUnavailableException) {
            throw e
        } catch (e: UnknownHostException) {
            throw ReleaseUnavailableException("There is no connection to the internet.")
        } catch (e: SocketTimeoutException) {
            throw ReleaseUnavailableException("GitHub did not answer in time.")
        } catch (e: Exception) {
            throw ReleaseUnavailableException("The newest release could not be read.")
        } finally {
            onCompletion?.dispose()
            connection?.disconnect()
        }
    }

    /** Reads the reply, refusing a body larger than [limit] bytes. */
    private suspend fun readAll(stream: InputStream, limit: Int): String {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8 * 1024)
        var total = 0
        val context = currentCoroutineContext()
        while (true) {
            context.ensureActive()
            val read = stream.read(chunk)
            if (read <= 0) break
            total += read
            if (total > limit) {
                throw ReleaseUnavailableException("The information about the newest release is too large.")
            }
            buffer.write(chunk, 0, read)
        }
        return buffer.toString(Charsets.UTF_8.name())
    }
}
