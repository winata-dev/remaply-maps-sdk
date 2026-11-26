package com.remaply.maps.compose.internal

import android.content.Context
import com.remaply.maps.Remaply
import okhttp3.Call
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

/**
 * Starts MapLibre once per process and routes its requests through a client that adds the Remaply
 * headers (API key, app identity) to requests for the Remaply API host, and only those: tiles and
 * sprites need the key, the font server and other hosts must not get it.
 *
 * MapLibre has one HTTP client per process: an app that sets its own with
 * `HttpRequestUtil.setOkHttpClient` replaces this one, and the map can no longer load its tiles.
 */
internal object MapLibreSetup {
    @Volatile
    private var started = false

    /** The same settings as MapLibre's default client: up to 20 requests per host, for tiles. */
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder().dispatcher(Dispatcher().apply { maxRequestsPerHost = 20 }).build()
    }

    fun ensure(context: Context) {
        if (started) return
        synchronized(this) {
            if (started) return
            MapLibre.getInstance(context.applicationContext)
            HttpRequestUtil.setOkHttpClient(Call.Factory { request -> client.newCall(withHeaders(request)) })
            started = true
        }
    }

    private fun withHeaders(request: Request): Request {
        val host = Remaply.mapRequestHost ?: return request
        if (request.url.host.lowercase() != host) return request
        return request.newBuilder().apply { Remaply.mapRequestHeaders.forEach { (name, value) -> header(name, value) } }.build()
    }
}
