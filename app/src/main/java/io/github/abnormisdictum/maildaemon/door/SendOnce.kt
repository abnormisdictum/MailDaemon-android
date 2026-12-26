package io.github.abnormisdictum.maildaemon.door

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import java.util.concurrent.ConcurrentHashMap

/** Does the work of each request id once. The same id again gets the first one's outcome, so no mail is sent twice. */
class SendOnce<T>(private val scope: CoroutineScope) {
    private val started = ConcurrentHashMap<String, Deferred<T>>()

    suspend fun run(requestId: String, work: suspend () -> T): T =
        started.computeIfAbsent(requestId) { scope.async { work() } }.await()
}
