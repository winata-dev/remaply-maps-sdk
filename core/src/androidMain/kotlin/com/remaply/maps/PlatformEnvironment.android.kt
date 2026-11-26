package com.remaply.maps

import android.annotation.SuppressLint
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import java.security.MessageDigest

internal actual object PlatformEnvironment {
    actual val platformName: String = "android"

    @Volatile
    internal var context: Context? = null

    private val manifestApiKey: String? by lazy {
        val context = context ?: return@lazy null
        runCatching {
            val info = if (Build.VERSION.SDK_INT >= 33) {
                context.packageManager.getApplicationInfo(context.packageName, PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
            }
            info.metaData?.getString(API_KEY_META_DATA)
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private val identity: Map<String, String> by lazy {
        val context = context ?: return@lazy emptyMap()
        buildMap {
            put("X-Android-Package", context.packageName)
            runCatching { signingCertSha1(context) }.getOrNull()?.let { put("X-Android-Cert", it) }
        }
    }

    actual fun apiKey(): String? = manifestApiKey

    actual fun identityHeaders(): Map<String, String> = identity

    /** The `<meta-data>` the SDK's manifest declares, filled from the app's `REMAPLY_API_KEY` placeholder. */
    const val API_KEY_META_DATA = "com.remaply.maps.API_KEY"

    /** "AB:CD:...", the signing certificate SHA-1, as API keys restricted to Android apps check. */
    @SuppressLint("PackageManagerGetSignatures")
    @Suppress("DEPRECATION")
    private fun signingCertSha1(context: Context): String? {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
        } else {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val cert = signatures?.firstOrNull() ?: return null
        return MessageDigest.getInstance("SHA-1").digest(cert.toByteArray()).joinToString(":") { "%02X".format(it) }
    }
}

/**
 * Starts the SDK with the app, before `Application.onCreate`, so apps need no setup code: it gives
 * the SDK the application context, which holds the API key and the app identity. Declared in the
 * SDK's manifest; it serves no data.
 */
class RemaplyInitializer : ContentProvider() {
    override fun onCreate(): Boolean {
        PlatformEnvironment.context = context?.applicationContext
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
