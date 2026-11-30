package com.lovelyreader.video

import com.lovelyreader.source.HttpTextClient
import java.io.IOException
import java.net.HttpURLConnection
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSearchConnectionCancellationTest {
    @Test
    fun `cancelling an interactive request closes a blocked connection`() = runBlocking {
        val started = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val client = HttpTextClient(
            minimumIntervalMillis = 0,
            closeConnectionOnCancellation = true,
            connectionFactory = { url ->
                object : HttpURLConnection(url) {
                    override fun connect() = Unit
                    override fun usingProxy() = false
                    override fun disconnect() { closed.countDown() }
                    override fun getResponseCode(): Int {
                        started.countDown()
                        if (!closed.await(4, TimeUnit.SECONDS)) throw IOException("connection was not closed")
                        throw IOException("closed during request")
                    }
                }
            }
        )
        val request = launch { client.get("https://video.example/") }
        assertTrue(withContext(Dispatchers.IO) { started.await(2, TimeUnit.SECONDS) })
        withTimeout(2_000) { request.cancelAndJoin() }
        assertTrue(closed.await(0, TimeUnit.MILLISECONDS))
    }
}
