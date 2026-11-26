package com.remaply.maps.api

import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlin.coroutines.cancellation.CancellationException

/**
 * Timeouts sized for a weak mobile link, not a desk.
 *
 * [SOCKET_TIMEOUT_MS] is the one that matters most: a connection that opens and then
 * stalls mid-body is the common low-signal failure, and without this the request hangs
 * for the engine default (~60 s on Darwin) while the caller's in-flight guard stays set.
 * [REQUEST_TIMEOUT_MS] bounds the whole exchange, including slower responses.
 */
private const val CONNECT_TIMEOUT_MS = 10_000L
private const val SOCKET_TIMEOUT_MS = 15_000L
private const val REQUEST_TIMEOUT_MS = 20_000L

private const val MAX_RETRIES = 2

/**
 * Shared configuration for every [createHttpClient] actual, so Android and iOS cannot
 * drift apart on timeout and retry behaviour.
 */
internal fun HttpClientConfig<*>.installAppDefaults() {
    install(HttpTimeout) {
        connectTimeoutMillis = CONNECT_TIMEOUT_MS
        socketTimeoutMillis = SOCKET_TIMEOUT_MS
        requestTimeoutMillis = REQUEST_TIMEOUT_MS
    }

    install(HttpRequestRetry) {
        // Retries are restricted to idempotent methods on purpose. A POST whose response
        // was lost on a flaky link may well have been applied server-side, so replaying it
        // would double-submit writes — exactly the traffic that
        // suffers most on a weak connection. Those callers already surface their own
        // "try again" path instead.
        retryIf(MAX_RETRIES) { request, response ->
            request.method.isIdempotent() && response.status.isWorthRetrying()
        }
        retryOnExceptionIf(MAX_RETRIES) { request, cause ->
            cause !is CancellationException && request.method.isIdempotent()
        }
        exponentialDelay(base = 2.0, maxDelayMs = 4_000L)
    }
}

private fun HttpMethod.isIdempotent(): Boolean =
    this == HttpMethod.Get || this == HttpMethod.Head || this == HttpMethod.Options

/** Transient server-side conditions only; a 4xx will fail again the same way. */
private fun HttpStatusCode.isWorthRetrying(): Boolean = value >= 500 || this == HttpStatusCode.TooManyRequests
