package com.lovelyreader.source

import com.lovelyreader.domain.DownloadOption
import com.lovelyreader.ui.BookDownloadStatus
import com.lovelyreader.ui.transferLabel
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class TxtMirrorsTest {
    private fun link(name:String)=DownloadOption(name,"https://books.example/$name.txt","txt",true)

    @Test fun failedOrInvalidPrimaryUsesOnlyAnAllowedTextMirror() = runTest {
        val links=listOf(link("blocked").copy(allowed=false),link("slow"),link("slow"),link("web"),
            link("other").copy(format="epub"),link("ready"),link("unused"))
        val requested=mutableListOf<String>()
        val body="夜雨停了，顺着一条小路走到山顶，日出时分恰好看见远方的森林。"
        val chapter=readTxtMirrors("Book",links) { url ->
            requested.add(url)
            when (url) {
                link("slow").url -> throw SocketTimeoutException()
                link("web").url -> "<html><body>$body</body></html>"
                else -> body
            }
        }
        assertEquals(listOf("slow","web","ready").map{link(it).url},requested)
        assertEquals(link("ready").url,chapter?.url)
        assertEquals(body,chapter?.content)
    }

    @Test fun cancellationStopsBeforeNextMirror() = runTest {
        var count=0
        val failure=runCatching {
            readTxtMirrors("Book",listOf(link("a"),link("b"))) { count++; throw CancellationException() }
        }.exceptionOrNull()
        assertTrue(failure is CancellationException)
        assertEquals(1,count)
    }

    @Test fun unknownLengthDoesNotInventProgress() {
        assertEquals("正在连接书源…", BookDownloadStatus(percent=10).transferLabel())
        val current=BookDownloadStatus(downloadedBytes=2048,speedBytesPerSecond=1024)
        assertEquals("已收 2 KB · 1 KB/秒",current.transferLabel())
        assertEquals("已收 2 KB / 8 KB · 1 KB/秒",current.copy(totalBytes=8192).transferLabel())
    }
}
