package com.compass.app.core.online

import com.compass.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection

/**
 * Response from a single HTTPS GET verification call.
 */
sealed interface OnlineResponse {
    data class Success(
        val statusCode: Int,
        val body: String,
        val serverDateHeader: String?,
        val receivedAtDeviceMillis: Long,
    ) : OnlineResponse

    data class Failure(
        val message: String,
        val isNoInternet: Boolean = false,
        val statusCode: Int? = null,
    ) : OnlineResponse
}

/**
 * Minimal HTTP GET client abstraction so unit tests can inject deterministic fake responses
 * and verify consent gating without touching the network.
 */
interface OnlineHttpClient {
    suspend fun get(
        service: OnlineSources.ServiceId,
        url: String,
    ): OnlineResponse
}

/**
 * Single HTTPS-only client backed by [HttpsURLConnection].
 * - GET only, HTTPS only (rejects non-https schemes)
 * - 10 second connect & read timeouts
 * - Strict 1 MB maximum response size cap
 * - Single automatic retry on IOException
 * - Simple per-service minimum interval rate limit
 * - Runs strictly on [Dispatchers.IO]
 * - Never logs URLs, coordinates, or response bodies
 */
class HttpsOnlineClient(
    private val userAgent: String = "CompassAndroid/${BuildConfig.VERSION_NAME}",
    private val minIntervalPerServiceMs: Long = DEFAULT_RATE_LIMIT_MS,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : OnlineHttpClient {

    private val lastRequestByService = ConcurrentHashMap<OnlineSources.ServiceId, Long>()

    override suspend fun get(
        service: OnlineSources.ServiceId,
        url: String,
    ): OnlineResponse = withContext(Dispatchers.IO) {
        val parsedUrl = runCatching { URL(url) }.getOrNull()
            ?: return@withContext OnlineResponse.Failure("Invalid URL")

        if (!parsedUrl.protocol.equals("https", ignoreCase = true)) {
            return@withContext OnlineResponse.Failure("Only HTTPS endpoints are allowed")
        }

        var lastError: Throwable? = null
        for (attempt in 0..MAX_RETRIES) {
            enforceRateLimit(service)
            try {
                return@withContext executeOnce(parsedUrl)
            } catch (io: IOException) {
                lastError = io
                if (attempt < MAX_RETRIES) {
                    delay(RETRY_BACKOFF_MS)
                }
            } catch (sec: SecurityException) {
                return@withContext OnlineResponse.Failure("Network permission unavailable")
            } catch (t: Throwable) {
                return@withContext OnlineResponse.Failure("Could not complete request")
            }
        }
        val _ignored = lastError
        OnlineResponse.Failure(
            message = NO_INTERNET_MESSAGE,
            isNoInternet = true,
        )
    }

    private val rateLimitMutex = kotlinx.coroutines.sync.Mutex()

    private suspend fun enforceRateLimit(service: OnlineSources.ServiceId) {
        val waitMs = rateLimitMutex.withLock {
            val now = nowProvider()
            val prev = lastRequestByService[service]
            val wait = if (prev != null) ((prev + minIntervalPerServiceMs) - now).coerceAtLeast(0L) else 0L
            lastRequestByService[service] = now + wait
            wait
        }
        if (waitMs > 0L) {
            delay(waitMs)
        }
    }

    private fun executeOnce(url: URL): OnlineResponse {
        val conn = (url.openConnection() as? HttpsURLConnection)
            ?: throw IOException("HTTPS connection required")
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.useCaches = false
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Accept-Encoding", "identity")

            val status = conn.responseCode
            val serverDate = conn.getHeaderField("Date")
            val receivedAt = nowProvider()

            if (status !in 200..299) {
                return OnlineResponse.Failure(
                    message = "Service returned HTTP $status",
                    statusCode = status,
                )
            }

            val contentLength = conn.contentLengthLong
            if (contentLength > MAX_RESPONSE_BYTES) {
                return OnlineResponse.Failure("Response exceeded 1 MB limit", statusCode = status)
            }

            val body = conn.inputStream.use { stream ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RESPONSE_BYTES) {
                        throw IOException("Response size limit exceeded")
                    }
                    out.write(buffer, 0, read)
                }
                String(out.toByteArray(), StandardCharsets.UTF_8)
            }

            return OnlineResponse.Success(
                statusCode = status,
                body = body,
                serverDateHeader = serverDate,
                receivedAtDeviceMillis = receivedAt,
            )
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val TIMEOUT_MS = 10_000
        const val MAX_RESPONSE_BYTES = 1_048_576L // 1 MB
        const val MAX_RETRIES = 1
        const val RETRY_BACKOFF_MS = 350L
        const val DEFAULT_RATE_LIMIT_MS = 1_100L
        const val NO_INTERNET_MESSAGE = "No internet connection"
    }
}
