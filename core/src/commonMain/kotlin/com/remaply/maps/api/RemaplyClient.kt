package com.remaply.maps.api

import com.remaply.maps.RemaplyConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * An error from remaply-platform-api: `{"error": {"code": ..., "message": ...}}`.
 * [code] is stable, for code to check (`scope_not_allowed`, `route_not_found`...). [message] is
 * written for developers: map [code] to copy before showing it.
 */
class RemaplyApiException(val status: Int, val code: String, message: String) : Exception(message) {
    /** Copy fit to show to a user. */
    val userMessage: String get() = apiKeyErrorMessage(this) ?: "Something went wrong. Please try again."
}

/**
 * GET client for remaply-platform-api, the mobile counterpart of the web app's `apiGet`. The key
 * goes in `X-Api-Key`, together with the app identity headers for keys restricted to apps.
 * Feature repositories (search, directions, map style) build on [get].
 */
internal class RemaplyClient(private val httpClient: HttpClient) {
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    val baseUrl: String get() = RemaplyConfig.remaplyApiBaseUrl.trimEnd('/')

    /** The API's host name, for adding [requestHeaders] to the map's own requests and only those. */
    val host: String? get() = runCatching { Url(baseUrl).host.lowercase() }.getOrNull()?.takeIf { it.isNotEmpty() }

    /** Headers for every request to the API, including the map's style, tile and sprite requests. */
    val requestHeaders: Map<String, String>
        get() = RemaplyConfig.appIdentityHeaders + ("X-Api-Key" to RemaplyConfig.remaplyApiKey)

    /**
     * GET [path] (`/v1/search`) with [params]. Null and empty values are dropped; a list repeats
     * the parameter (`category=a&category=b`). Throws [RemaplyApiException] for API errors.
     */
    @Throws(Exception::class)
    suspend fun <T> get(path: String, params: Map<String, Any?>, deserializer: DeserializationStrategy<T>): T =
        json.decodeFromString(deserializer, getText(url(path, params)))

    /** GET an absolute URL and return the body. The API headers are only sent to the API's host. */
    @Throws(Exception::class)
    suspend fun getText(url: String): String {
        val toApi = runCatching { Url(url).host.lowercase() == host }.getOrDefault(false)
        if (toApi && !RemaplyConfig.isRemaplyConfigured) {
            throw RemaplyApiException(0, "missing_api_key", "No Remaply API key: set REMAPLY_API_KEY. $API_KEY_HELP")
        }
        val response = httpClient.get(url) {
            header("Accept", "application/json")
            if (toApi) requestHeaders.forEach { (name, value) -> header(name, value) }
        }
        ensureSuccess(response)
        return response.bodyAsText()
    }

    fun url(path: String, params: Map<String, Any?> = emptyMap()): String =
        URLBuilder().takeFrom("$baseUrl$path").apply {
            for ((key, value) in params) {
                val values = if (value is Iterable<*>) value.toList() else listOf(value)
                for (item in values) {
                    val text = item?.toString()
                    if (!text.isNullOrEmpty()) parameters.append(key, text)
                }
            }
        }.buildString()

    private suspend fun ensureSuccess(response: HttpResponse) {
        if (response.status.isSuccess()) return
        val body = runCatching { json.parseToJsonElement(response.bodyAsText()).jsonObject["error"]?.jsonObject }
            .getOrNull()
        val code = body?.get("code")?.jsonPrimitive?.contentOrNull
        val message = body?.get("message")?.jsonPrimitive?.contentOrNull
        throw if (code != null) {
            RemaplyApiException(response.status.value, code, message.orEmpty())
        } else {
            RemaplyApiException(response.status.value, "http_error", "HTTP ${response.status.value}")
        }
    }
}
