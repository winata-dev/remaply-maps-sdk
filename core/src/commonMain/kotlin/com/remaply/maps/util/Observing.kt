package com.remaply.maps.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Stops something: an observation started with `watch`. Swift: `watcher.cancel()`. */
fun interface Cancellable {
    fun cancel()
}

/**
 * Calls [block] with the current value of [flow] and every change after it, on [scope]'s
 * dispatcher (the main thread for the shared controllers). For Swift, which cannot collect a
 * StateFlow directly; Kotlin callers collect `state` instead.
 */
internal fun <T> watchState(scope: CoroutineScope, flow: StateFlow<T>, block: (T) -> Unit): Cancellable {
    val job = scope.launch { flow.collect { block(it) } }
    return Cancellable { job.cancel() }
}
