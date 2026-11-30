package com.lovelyreader.video

import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A blocking platform DNS lookup or socket read does not necessarily respond to coroutine
 * cancellation immediately. Isolate each search attempt so it cannot consume the next route's
 * budget, and cap still-draining attempts. Socket timeouts remain necessary on the actual client.
 */
internal class VideoSearchAttemptRunner {
    private val activeAttempts = Semaphore(2)

    suspend fun <T : Any> run(timeoutMillis: Long, block: suspend () -> T): T? =
        withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine { continuation ->
                if (!activeAttempts.tryAcquire()) {
                    continuation.resumeWithException(IOException("此前的片源请求尚未结束，请稍后重试"))
                    return@suspendCancellableCoroutine
                }
                val scope = CoroutineScope(continuation.context.minusKey(Job) + SupervisorJob())
                val worker = scope.launch {
                    try {
                        continuation.resume(block())
                    } catch (error: Throwable) {
                        continuation.resumeWithException(error)
                    }
                }
                worker.invokeOnCompletion { activeAttempts.release() }
                continuation.invokeOnCancellation { worker.cancel() }
            }
        }
}
