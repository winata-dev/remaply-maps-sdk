package com.remaply.maps.api

/** Where the docs explain how to set the API key. */
internal const val API_KEY_HELP = "https://github.com/winata-dev/remaply-maps-sdk/blob/main/docs/api-key.md"

/** Copy for the key errors every endpoint can return. Null for any other error. */
internal fun apiKeyErrorMessage(error: RemaplyApiException): String? = when (error.code) {
    "missing_api_key" -> "The Remaply API key is missing. Set REMAPLY_API_KEY (see docs/api-key.md)."
    "invalid_api_key" -> "The Remaply API key is not valid. Check REMAPLY_API_KEY."
    "api_key_restricted" -> "This app is not allowed to use the API key. Check its app restrictions in Remaply Console."
    else -> null
}
