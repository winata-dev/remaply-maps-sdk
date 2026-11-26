package com.remaply.maps

import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo

internal actual object PlatformEnvironment {
    actual val platformName: String = "ios"

    /**
     * `REMAPLY_API_KEY` from Info.plist (usually `$(REMAPLY_API_KEY)`, filled from a build setting
     * or xcconfig), else from the process environment (an Xcode scheme's environment variable, for
     * development). An unresolved `$(...)` counts as no key.
     */
    actual fun apiKey(): String? {
        val plist = (NSBundle.mainBundle.objectForInfoDictionaryKey(KEY) as? String)?.clean()
        if (!plist.isNullOrEmpty()) return plist
        return (NSProcessInfo.processInfo.environment[KEY] as? String)?.clean()?.takeIf { it.isNotEmpty() }
    }

    actual fun identityHeaders(): Map<String, String> =
        NSBundle.mainBundle.bundleIdentifier?.let { mapOf("X-Ios-Bundle-Identifier" to it) } ?: emptyMap()

    private fun String.clean(): String? = trim().trim('"').takeUnless { it.isEmpty() || it.startsWith("$(") }

    private const val KEY = "REMAPLY_API_KEY"
}
