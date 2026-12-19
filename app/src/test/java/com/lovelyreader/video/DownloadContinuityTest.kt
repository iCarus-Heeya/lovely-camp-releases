package com.lovelyreader.video

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class DownloadContinuityTest {
    private val queued=VideoDownloadTask("A","title","line","1","hash",77)
    private val completed=DownloadObservation(77,"hash",VideoDownloadStatus.COMPLETED,"content://downloads/77")

    @Test fun onlyAnIdentifiedReadableFileIsPlayable() {
        val rows = listOf(completed.copy(id=78), completed.copy(hash="stale"),completed.copy(uri=null),
            completed.copy(uri="https://example.org/file.mp4"))
        rows.forEach {
            val actual=reconcileDownloads(listOf(queued),listOf(it)).single()
            assertNull(actual.localUri)
            assertEquals(VideoDownloadStatus.FAILED,actual.status)
        }
        val valid=reconcileDownloads(listOf(queued),listOf(completed)).single()
        assertEquals(VideoDownloadStatus.COMPLETED,valid.status)
        assertEquals(completed.uri,valid.localUri)
        assertEquals(VideoDownloadStatus.FAILED,reconcileDownloads(listOf(valid),emptyList()).single().status)
    }

    @Test fun legacyDownloadsRecoverByHashAndIgnoreUnrelatedRows() {
        val other=queued.copy(id="B",episodeId="2",systemDownloadId=90,directUrlHash="two")
        val result=reconcileDownloads(listOf(queued.copy(systemDownloadId=null),other),
            listOf(completed,completed.copy(id=79,status=VideoDownloadStatus.FAILED),
                DownloadObservation(90,"two",VideoDownloadStatus.DOWNLOADING,progress=71)))
        assertEquals(77L,result.first().systemDownloadId)
        assertEquals(71,result.last().progress)
        assertNull(result.last().localUri)
    }

    @Test fun duplicateEpisodeAndRotatedLinkAreBlockedBeforeSubmission() {
        val q=listOf(queued)
        assertTrue(q.hasActiveCopy("title","line","1","fresh"))
        assertTrue(q.hasActiveCopy("other","b","2","hash"))
        assertFalse(q.hasActiveCopy("title","line","2","fresh"))
        assertFalse(listOf(queued.copy(status=VideoDownloadStatus.FAILED)).hasActiveCopy("title","line","1","hash"))
    }

    @Test fun retryAndOutOfOrderRefreshSurviveRestart() = runTest {
        var stored:VideoLibrarySnapshot?=null
        val disk=object:VideoLibraryPersistence {
            override fun load()=stored
            override suspend fun save(snapshot:VideoLibrarySnapshot) {
                stored=VideoLibraryJson.decode(VideoLibraryJson.encode(snapshot))
            }
        }
        val repo=VideoLibraryRepository(disk,this)
        repo.registerDownload(queued,null)
        repo.applyDownloadStates(reconcileDownloads(listOf(queued),emptyList()))
        repo.registerDownload(queued.copy(systemDownloadId=88,titleName="海",episodeLabel="第1集"),"hash")
        repo.applyDownloadStates(reconcileDownloads(listOf(queued),listOf(completed)))
        testScheduler.advanceUntilIdle()
        val actual=VideoLibraryRepository(disk,this).downloadQueue().single()
        assertEquals(VideoDownloadStatus.QUEUED,actual.status)
        assertEquals(88L,actual.systemDownloadId)
        assertEquals("海",actual.titleName)
        assertEquals("第1集",actual.episodeLabel)
    }
}
