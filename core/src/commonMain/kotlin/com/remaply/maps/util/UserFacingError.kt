package com.remaply.maps.util

/*
 * Turns failures into copy that is safe to render. Nothing derived from a failure should reach
 * a screen without passing through this file — see `UserFacingError.swift` for the iOS mirror.
 *
 * Two sources of "error text" reach the UI, and they need opposite defaults:
 *
 *  - Thrown exceptions (Ktor timeouts, DNS failures, decode errors). Their `message` is written
 *    for a developer and routinely embeds our infrastructure — the Ktor socket timeout, for
 *    instance, reads `Socket timeout has expired [url=https://api.remaply.com/v1/search?q=...,
 *    socket_timeout=15000] ms`, which puts an API URL on a user's screen. So a
 *    throwable is first *classified* by cause (ErrorCopy.Timeout / ErrorCopy.Connection) and only
 *    then, if it carries copy that we ourselves wrote, sanitized and passed through. See
 *    [toUserMessage].
 *
 *  - Server-supplied strings (GoTrue's `msg`, an Edge Function's `error` field). These are usually
 *    written for the end user ("Invalid login credentials", "Email rate limit exceeded") and are
 *    worth keeping — but the same call sites also fall back to dumping a raw response body, which
 *    is not. So these go through [sanitizedUserMessage], which keeps short human sentences and
 *    drops anything that looks like a payload, a URL or a stack trace. See [userFacingMessage].
 *
 * The technical detail is deliberately not logged here: the shared module has no logger. Hook
 * your crash reporter in where the throwable is caught if you add one.
 */

/** The copy shown when a failure has nothing safe of its own to say. */
object ErrorCopy {
    const val Generic = "Something went wrong. Please try again."
    const val Connection = "You appear to be offline. Check your connection and try again."
    const val Timeout = "This is taking longer than usual. Check your connection and try again."
}

/** Longer than this and it is a payload or a stack trace, not a sentence for a user. */
private const val MAX_USER_MESSAGE_LENGTH = 160

/**
 * Substrings that mark a string as developer-facing. Matched case-insensitively against the
 * whole message, so they intentionally over-reject: showing generic copy is always safe,
 * showing an internal hostname is not.
 */
private val TECHNICAL_MARKERS = listOf(
    // Infrastructure and transport
    "://", "http", "www.", "supabase", "ktor", "okhttp", "nsurl", "cfnetwork",
    "socket", "url=", "timeout=", "errno", "error code", "sqlstate", "pgrst",
    // Credentials
    "jwt", "bearer", "apikey", "token=",
    // Runtime failures that a user can neither read nor act on
    "exception", "throwable", "stacktrace", "\tat ", "at org.", "at io.", "at kotlin",
    "java.", "kotlin.", "io.ktor", "0x", "null pointer", "out of bounds", "cannot cast",
    "class cast", "unsupported operation", "not implemented", "assertion",
    "serializ", "deserializ", "decoding", "unexpected json",
)

/** Structural openers: arrays, HTML error pages. (Braces are rejected anywhere, below.) */
private val PAYLOAD_PREFIXES = listOf("[", "<", "\"")

/** Characters that never appear in a sentence written for a user, but do in JSON and logs. */
private val PAYLOAD_CHARS = charArrayOf('{', '}', '\n', '\t', '|', '\\')

/**
 * Returns [raw] when it reads like a sentence written for a user, or null when it looks like
 * a response body, a URL or an exception string. Null means "say something generic instead".
 */
fun sanitizedUserMessage(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    if (trimmed.length > MAX_USER_MESSAGE_LENGTH) return null
    if (trimmed.any { it in PAYLOAD_CHARS }) return null
    if (PAYLOAD_PREFIXES.any { trimmed.startsWith(it) }) return null
    val lower = trimmed.lowercase()
    if (TECHNICAL_MARKERS.any { it in lower }) return null
    return trimmed
}

/** [sanitizedUserMessage] with a fallback — use for strings that came back from the server. */
fun userFacingMessage(raw: String?, fallback: String = ErrorCopy.Generic): String =
    sanitizedUserMessage(raw) ?: fallback

/**
 * Maps a thrown failure to user-safe copy.
 *
 * Classification wins over the message, because the messages we most need to suppress are
 * exactly the transport ones that name our hosts. Only once a throwable is *not* a recognised
 * transport failure is its message considered, and then only through [sanitizedUserMessage] —
 * that is what lets copy we raised ourselves (`Exception("Enroll failed")`) survive while a
 * Ktor or serializer string does not.
 */
fun Throwable.toUserMessage(fallback: String = ErrorCopy.Generic): String {
    var cause: Throwable? = this
    var depth = 0
    while (cause != null && depth < MAX_CAUSE_DEPTH) {
        when (classify(cause)) {
            FailureKind.Timeout -> return ErrorCopy.Timeout
            FailureKind.Connection -> return ErrorCopy.Connection
            FailureKind.Unknown -> Unit
        }
        cause = cause.cause
        depth++
    }
    return sanitizedUserMessage(message) ?: fallback
}

private const val MAX_CAUSE_DEPTH = 5

private enum class FailureKind { Timeout, Connection, Unknown }

private fun classify(t: Throwable): FailureKind {
    // The class name alone is often enough (SocketTimeoutException, UnknownHostException);
    // the message catches the Darwin side, where everything is an NSError-backed Throwable.
    val signature = "${t::class.simpleName.orEmpty()} ${t.message.orEmpty()}".lowercase()
    return when {
        "timeout" in signature || "timed out" in signature -> FailureKind.Timeout
        "unknownhost" in signature ||
            "unresolved" in signature ||
            "unreachable" in signature ||
            "connect" in signature ||
            "offline" in signature ||
            "not connected to the internet" in signature ||
            "network" in signature -> FailureKind.Connection
        else -> FailureKind.Unknown
    }
}
