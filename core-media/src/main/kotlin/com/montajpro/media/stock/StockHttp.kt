package com.montajpro.media.stock

import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

/** Why the free library could not do what was asked; the screen explains each in words. */
enum class StockFailure {
    /** No connection, or the service could not be reached. */
    OFFLINE,

    /** The service's allowance for callers without an account is used up for now. */
    RATE_LIMITED,

    /** The service answered with an error or with something unreadable. */
    SERVICE,

    /** The file is not of a format this app can put on the timeline. */
    UNSUPPORTED,

    TOO_LARGE,

    /** The device would not store the file. */
    STORAGE,
}

class StockException(val failure: StockFailure, message: String, cause: Throwable? = null) : IOException(message, cause)

/** The only place the app opens a network connection. Only https, and only reading. */
@Singleton
class StockHttp @Inject constructor() {

    /** An open, successful response. The caller reads it and then calls [HttpURLConnection.disconnect]. */
    fun open(url: String, method: String = "GET"): HttpURLConnection {
        var target = url
        repeat(MAX_REDIRECTS) {
            if (!target.startsWith("https://")) {
                throw StockException(StockFailure.SERVICE, "Refusing an address that is not https: $target")
            }
            val connection = try {
                (URL(target).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_MS
                    readTimeout = READ_MS
                    requestMethod = method
                    // Followed by hand, so that a redirect can never leave https.
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", USER_AGENT)
                    connect()
                }
            } catch (e: IOException) {
                throw StockException(StockFailure.OFFLINE, "Cannot reach ${host(target)}", e)
            }
            val status = try {
                connection.responseCode
            } catch (e: IOException) {
                connection.disconnect()
                throw StockException(StockFailure.OFFLINE, "No answer from ${host(target)}", e)
            }
            val allowance = connection.headerFields.entries
                .filter { (name, _) -> name?.startsWith("x-ratelimit", ignoreCase = true) == true }
                .joinToString { (name, value) -> "$name=${value.joinToString()}" }
            Log.i(TAG, "$status ${host(target)} $allowance")
            when {
                status in 200..299 -> return connection
                status in 300..399 -> {
                    val next = connection.getHeaderField("Location")
                    connection.disconnect()
                    if (next == null) throw StockException(StockFailure.SERVICE, "Redirect without an address")
                    val resolved = URL(URL(target), next).toString()
                    target = if (resolved.startsWith("http://")) "https://" + resolved.substring(7) else resolved
                }
                else -> {
                    connection.disconnect()
                    val failure = if (status == 429) StockFailure.RATE_LIMITED else StockFailure.SERVICE
                    throw StockException(failure, "${host(target)} answered $status")
                }
            }
        }
        throw StockException(StockFailure.SERVICE, "Too many redirects")
    }

    /** The size of a file as its server states it, without downloading it; null when it does not say. */
    fun size(url: String): Long? {
        val connection = open(url, "HEAD")
        return try {
            connection.contentLengthLong.takeIf { it > 0 }
        } finally {
            connection.disconnect()
        }
    }

    /** A whole response no larger than [maxBytes]. */
    suspend fun bytes(url: String, maxBytes: Int): ByteArray {
        val connection = open(url)
        try {
            val out = ByteArrayOutputStream()
            read(connection.inputStream, url) { buffer, count ->
                if (out.size() + count > maxBytes) throw StockException(StockFailure.TOO_LARGE, "Answer too large")
                out.write(buffer, 0, count)
            }
            return out.toByteArray()
        } finally {
            connection.disconnect()
        }
    }

    /** Passes the stream on in pieces; stops as soon as the caller's coroutine is cancelled. */
    suspend fun read(input: InputStream, url: String, take: (ByteArray, Int) -> Unit) {
        val buffer = ByteArray(64 * 1024)
        input.use {
            while (true) {
                coroutineContext.ensureActive()
                val count = try {
                    it.read(buffer)
                } catch (e: IOException) {
                    throw StockException(StockFailure.OFFLINE, "Connection to ${host(url)} was lost", e)
                }
                if (count < 0) return
                take(buffer, count)
            }
        }
    }

    private fun host(url: String) = url.substringAfter("://").substringBefore('/')

    private companion object {
        const val TAG = "StockHttp"
        const val CONNECT_MS = 15_000
        const val READ_MS = 30_000
        const val MAX_REDIRECTS = 6

        /** Services such as Wikimedia refuse callers that do not say what they are. */
        const val USER_AGENT = "MontajPro/0.8 (Android video editor; com.montajpro.studio)"
    }
}
