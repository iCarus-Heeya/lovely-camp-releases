package com.lovelyreader.video

import com.lovelyreader.ui.video.DramaDownloadEnqueuer
import com.lovelyreader.ui.video.DramaLibrary
import com.lovelyreader.ui.video.DramaRequestError
import com.lovelyreader.ui.video.DramaRootResolver
import com.lovelyreader.ui.video.DramaViewModel
import com.lovelyreader.ui.video.PlaybackPoint
import com.lovelyreader.ui.video.VideoLibraryDramaStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DramaViewModelTest {
    @Test fun resumeFollowsReorderedTabOnlyWhenEpisodePathIsUniqueAndUnchanged() = runTest {
        val title = VideoTitle("https://new.example/t/1","剧","https://new.example/t/1")
        val one = VideoSource(title.id+"#source-stab8-2",title.id,"新名称",title.id+"#stab8")
        val other = one.copy(id=title.id+"#source-stab9-0",url=title.id+"#stab9")
        val episode = VideoEpisode(one.id+"#episode-https://new.example/p/2",one.id,"第2集","https://new.example/p/2",0,title.id)
        val savedId = "https://old.example/t/1#source-stab8-0"
        val saved = VideoRecentViewing("https://old.example/t/1","剧",savedId,
            savedId+"#episode-https://old.example/p/2", 19_311L,1L,"https://old.example/t/1","第2集")
        val repository = VideoLibraryRepository(object:VideoLibraryPersistence {
            override fun load() = VideoLibrarySnapshot(recentViewing = saved,recentViewingHistory = listOf(saved))
            override suspend fun save(snapshot: VideoLibrarySnapshot) = Unit
        },this)
        val vm = DramaViewModel(
            FakeResolver(VideoRootResolution(VideoSiteRoot("https://new.example",1L),VideoRootResolutionStatus.RESOLVED,"ok")),
            FakeAdapter(VideoTitleDetail(title,listOf(other,one)), mapOf(one.id to listOf(episode)),
                mapOf(episode.id to VideoMediaLink("https://media.example/e.m3u8"))),
            VideoLibraryDramaStore(repository), null, this
        )
        advanceUntilIdle()
        vm.resumeRecentViewing()
        advanceUntilIdle()
        assertEquals(one,vm.selectedSource.value)
        assertEquals(19_311L,vm.playback.value.initialPositionMs)
        vm.closePlayback()
        vm.resumeViewing(saved.copy(episodeId=savedId+"#episode-https://old.example/p/99"))
        advanceUntilIdle()
        assertEquals(null,vm.playback.value.media)
    }

    @Test fun slowLookupCannotBlockTheNextRouteOrOverwriteItsCheckpoint() = runTest {
        val title = VideoTitle("series", "示例", "https://video.example/title")
        val sources = listOf("a", "b", "c").map { VideoSource(it, title.id, it) }
        val episodes = sources.map { VideoEpisode("ep-"+it.id,it.id,"第1集","https://video.example/"+it.id,0,title.id) }
        val media = episodes.associate { it.id to VideoMediaLink("https://media.example/"+it.id+".m3u8") }
        val base = FakeAdapter(VideoTitleDetail(title,sources), episodes.groupBy { it.sourceId }, media)
        val adapter = object : VideoSiteAdapter by base {
            override fun forRecovery() = this
            override suspend fun loadMedia(root: VideoSiteRoot, episode: VideoEpisode): VideoMediaLink? {
                if (episode.sourceId == "b") kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    delay(6_800)
                }
                return base.loadMedia(root, episode)
            }
        }
        val repo = VideoLibraryRepository(object : VideoLibraryPersistence {
            override fun load(): VideoLibrarySnapshot? = null
            override suspend fun save(snapshot: VideoLibrarySnapshot) = Unit
        }, this)
        val vm = DramaViewModel(
            FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example",1L),VideoRootResolutionStatus.RESOLVED,"ok")),
            adapter, VideoLibraryDramaStore(repo), null, this
        )
        advanceUntilIdle()
        vm.openTitle(title)
        advanceUntilIdle()
        vm.openEpisode(episodes.first())
        advanceUntilIdle()
        val initial = vm.playback.value
        vm.confirmPlayback(initial.playbackToken)
        val startedAt = testScheduler.currentTime
        val route = checkNotNull(vm.findRecovery(initial.playbackToken, initial.media!!.playbackUrl))
        assertEquals(1_200L, testScheduler.currentTime - startedAt)
        assertEquals("c", route.source.id)
        val point = PlaybackPoint(10_237L, 90_000L, true)
        val next = checkNotNull(vm.commitRecovery(route,point,point))
        vm.recordPlaybackPosition(next,15_301L)
        advanceUntilIdle()
        assertEquals(next, vm.playback.value.playbackToken)
        assertEquals("c", repo.recentViewing()?.sourceId)
        assertEquals(15_301L, repo.recentViewing()?.positionMillis)
        assertEquals(0L, repo.episodePosition(title,sources[1],episodes[1]))
    }

    @Test fun slowerMetadataRemainsAvailableIfTheFirstVideoFailsButCannotOutliveTheSearch() = runTest {
        val title = VideoTitle("series", "示例", "https://video.example/title")
        val sources = listOf("a", "b", "c").map { VideoSource(it, title.id, it) }
        val episodes = sources.map { VideoEpisode("ep-"+it.id,it.id,"第1集","https://video.example/"+it.id,0,title.id) }
        val media = episodes.associate { it.id to VideoMediaLink("https://media.example/"+it.id+".m3u8") }
        val base = FakeAdapter(VideoTitleDetail(title,sources), episodes.groupBy { it.sourceId }, media)
        val requests = mutableListOf<String>()
        var busy = 0
        var peak = 0
        val provider = object : VideoSiteAdapter by base {
            override fun forRecovery() = object : VideoSiteAdapter by base {
                private var loading = false
                override suspend fun loadMedia(root: VideoSiteRoot, episode: VideoEpisode): VideoMediaLink? {
                    check(!loading)
                    loading = true
                    requests += episode.sourceId
                    busy++
                    peak = maxOf(peak, busy)
                    try {
                        if (episode.sourceId == "b") delay(2_800)
                        return base.loadMedia(root, episode)
                    } finally {
                        busy--
                        loading = false
                    }
                }
            }
        }
        val vm = DramaViewModel(
            FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example",1L),VideoRootResolutionStatus.RESOLVED,"ok")),
            provider, FakeLibrary(), null, this
        )
        advanceUntilIdle()
        vm.openTitle(title)
        advanceUntilIdle()
        vm.openEpisode(episodes.first())
        advanceUntilIdle()
        val initial = vm.playback.value
        vm.confirmPlayback(initial.playbackToken)
        suspend fun find(search: DramaViewModel.RecoverySearch) =
            vm.findRecovery(initial.playbackToken, initial.media!!.playbackUrl, search)?.source?.id
        val first = checkNotNull(vm.newRecoverySearch())
        val start = testScheduler.currentTime
        assertEquals("c", find(first))
        assertEquals(1_200L, testScheduler.currentTime - start)
        assertEquals("b", find(first))
        assertEquals(2_800L, testScheduler.currentTime - start)
        assertEquals(null, find(first))
        assertEquals(listOf("b","c"), requests)
        assertEquals(2, peak)
        val next = checkNotNull(vm.newRecoverySearch())
        assertEquals("c", find(next))
        assertEquals(1, busy)
        next.cancel()
        runCurrent()
        assertEquals(0, busy)
        assertEquals(initial, vm.playback.value)
    }

    @Test fun distinctSourceNamesCannotRepeatTheSameMediaInOneRecovery() = runTest {
        val title = VideoTitle("series","示例","https://video.example/title")
        val sources = listOf("a","b","c","d").map { VideoSource(it,title.id,it) }
        val episodes = sources.map { VideoEpisode("ep-"+it.id,it.id,"第2集","https://video.example/"+it.id,0,title.id) }
        val media = episodes.associate { ep ->
            val id = if (ep.sourceId == "c") "b" else ep.sourceId
            ep.id to VideoMediaLink("https://media.example/"+id+".m3u8")
        }
        val vm = DramaViewModel(
            FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example",1L),VideoRootResolutionStatus.RESOLVED,"ok")),
            FakeAdapter(VideoTitleDetail(title,sources),episodes.groupBy { it.sourceId },media),FakeLibrary(),null,this
        )
        advanceUntilIdle()
        vm.openTitle(title)
        advanceUntilIdle()
        vm.openEpisode(episodes[0])
        advanceUntilIdle()
        val initial = vm.playback.value
        vm.confirmPlayback(initial.playbackToken)
        val search = checkNotNull(vm.newRecoverySearch())
        suspend fun find() = vm.findRecovery(initial.playbackToken, initial.media!!.playbackUrl, search)
        assertEquals("b", find()?.source?.id)
        assertEquals("d", find()?.source?.id)
        assertEquals(null, find())
        assertEquals(initial,vm.playback.value)
    }

    @Test fun verifiedReplacementUsesLivePositionAndRejectsLateOwnersAndDifferentCuts() = runTest {
        val title = VideoTitle("series","示例","https://video.example/title")
        val sources = listOf("a","b","c").map { VideoSource(it,title.id,it) }
        val episodes = sources.map { VideoEpisode("ep-"+it.id,it.id,"第6集","https://video.example/"+it.id,0,title.id) }
        val media = episodes.associate { it.id to VideoMediaLink("https://media.example/"+it.id+".m3u8") }
        val library = VideoLibraryRepository(object : VideoLibraryPersistence {
            override fun load(): VideoLibrarySnapshot? = null
            override suspend fun save(snapshot: VideoLibrarySnapshot) = Unit
        }, this)
        val vm = DramaViewModel(
            FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example",1L),VideoRootResolutionStatus.RESOLVED,"ok")),
            FakeAdapter(VideoTitleDetail(title,sources),episodes.groupBy { it.sourceId },media),
            VideoLibraryDramaStore(library),null,this
        )
        advanceUntilIdle()
        vm.openTitle(title)
        advanceUntilIdle()
        vm.openEpisode(episodes[0])
        advanceUntilIdle()
        val initial = vm.playback.value
        val token = initial.playbackToken
        assertEquals(null, library.recentViewing())
        vm.confirmPlayback(token)
        vm.recordPlaybackPosition(token, 5_000)
        library.recordEpisodePosition(title,sources[2],episodes[2],75_000,1L)
        vm.routeHistory.record(sources[2],2)
        val route = checkNotNull(vm.findRecovery(token, initial.media!!.playbackUrl))
        assertEquals(sources[2],route.source)
        val live = PlaybackPoint(42_237,120_000,true)
        assertEquals(null,vm.commitRecovery(route,live,live.copy(position=75_000)))
        assertEquals(null,vm.commitRecovery(route,live,live.copy(duration=118_000)))
        assertEquals(initial,vm.playback.value)
        assertEquals(sources[0],vm.selectedSource.value)
        assertEquals(75_000L,library.episodePosition(title,sources[2],episodes[2]))
        val next = checkNotNull(vm.commitRecovery(route,live,live))
        assertTrue(token != next)
        assertEquals(initial.sessionToken,vm.playback.value.sessionToken)
        assertEquals(live.position,vm.playback.value.initialPositionMs)
        assertEquals(live.position,library.recentViewing()?.positionMillis)
        assertEquals("c",library.recentViewing()?.sourceId)
        assertEquals(episodes[2],vm.playback.value.episode)
        assertEquals(listOf(episodes[2]),vm.sourceEpisodes.value)
        vm.recordPlaybackPosition(token,0L)
        assertEquals(live.position,library.episodePosition(title,sources[0],episodes[0]))
        assertEquals(null,vm.commitRecovery(route,live,live))
        val back = checkNotNull(vm.findRecovery(next, route.media.playbackUrl))
        assertEquals(sources[1],back.source)
        vm.recordPlaybackPosition(next,48_500L)
        vm.closePlayback()
        assertEquals(null,vm.commitRecovery(back,live,live))
        vm.resumeRecentViewing()
        advanceUntilIdle()
        assertEquals(48_500L,vm.playback.value.initialPositionMs)
        assertEquals(sources[2],vm.selectedSource.value)
    }

    @Test fun fallbackSkipsUnseekableWebAndMissingEpisodesAndStopsAfterUserChangesSource() = runTest {
        val title = VideoTitle("series","示例","https://video.example/title")
        val sources = listOf("a","b","c","d").map { VideoSource(it,title.id,it) }
        val episodes = sources.map { VideoEpisode("ep-"+it.id,it.id,if (it.id=="b") "第2集" else "第1集","https://video.example/"+it.id,0,title.id) }
        val media = episodes.associate { it.id to VideoMediaLink("https://media.example/"+it.id+".mp4",
            playbackMode=if (it.sourceId=="c") VideoPlaybackMode.SITE_PLAYER else VideoPlaybackMode.DIRECT_MEDIA) }
        val vm = DramaViewModel(
            FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example",1L),VideoRootResolutionStatus.RESOLVED,"ok")),
            FakeAdapter(VideoTitleDetail(title,sources),episodes.groupBy { it.sourceId },media),FakeLibrary(),null,this
        )
        advanceUntilIdle()
        vm.openTitle(title)
        advanceUntilIdle()
        vm.openEpisode(episodes[0])
        advanceUntilIdle()
        val initial = vm.playback.value
        vm.confirmPlayback(initial.playbackToken)
        val route = checkNotNull(vm.findRecovery(initial.playbackToken, initial.media!!.playbackUrl))
        assertEquals(sources[3],route.source)
        assertEquals(initial,vm.playback.value)
        assertTrue(vm.selectPlaybackSource(sources[2]))
        val point = PlaybackPoint(9_876,90_000,true)
        assertEquals(null,vm.commitRecovery(route,point,point))
        advanceUntilIdle()
        assertEquals(sources[2],vm.selectedSource.value)
    }

    @Test fun batchSkipsEncryptedAndEmbeddedEpisodesAndRetriesOnlyTheFailedEpisode() = runTest {
        val root = VideoSiteRoot("https://video.example",1L)
        val page = "https://video.example/title/1"
        val title = VideoTitle(page,"A",page)
        val source = VideoSource("one",page,"A")
        val episodes=(1..4).map { VideoEpisode("ep$it",source.id,"第${it}集","https://video.example/$it",it,page) }
        val media=episodes.associate { ep ->
            val file="https://media.example/${ep.id}.mp4"
            ep.id to VideoMediaLink(file,file,isEncrypted=ep.id=="ep3",
                playbackMode=if (ep.id=="ep4") VideoPlaybackMode.SITE_PLAYER else VideoPlaybackMode.DIRECT_MEDIA)
        }.toMutableMap()
        val repo=VideoLibraryRepository(object : VideoLibraryPersistence {
            override fun load():VideoLibrarySnapshot?=null
            override suspend fun save(snapshot:VideoLibrarySnapshot)=Unit
        },this)
        val accepted=mutableListOf<String>()
        val vm=DramaViewModel(
            FakeResolver(VideoRootResolution(root, VideoRootResolutionStatus.RESOLVED, "ok")),
            FakeAdapter(VideoTitleDetail(title, listOf(source)),mapOf(source.id to episodes),media),
            VideoLibraryDramaStore(repo),DramaDownloadEnqueuer { url ->
                accepted.add(url)
                DownloadResult.Accepted(accepted.size.toLong())
            },this)
        advanceUntilIdle()
        vm.openTitle(title)
        advanceUntilIdle()
        episodes.forEach { vm.toggleEpisode(it.id) }
        vm.enqueueSelectedEpisodes()
        vm.enqueueSelectedEpisodes()
        vm.submitting.first { !it }
        assertEquals(listOf("ep1","ep2"),repo.downloadQueue().map { it.episodeId })
        assertEquals(listOf(1L,2L),repo.downloadQueue().map { it.systemDownloadId })
        vm.enqueueSelectedEpisodes()
        vm.submitting.first { !it }
        assertEquals(2,accepted.size)
        val old = repo.downloadQueue().first().copy(status=VideoDownloadStatus.FAILED)
        repo.applyDownloadStates(listOf(old))
        val fresh="https://media.example/retry.mp4"
        media[old.episodeId]=VideoMediaLink(fresh,fresh)
        vm.retryDownload(old)
        vm.submitting.first { !it }
        assertEquals(3,accepted.size)
        assertEquals(fresh,accepted.last())
        assertEquals(2,repo.downloadQueue().size)
        assertTrue(repo.downloadQueue().none { it.directUrlHash==old.directUrlHash })
    }

    @Test
    fun `opening a saved episode restores its checkpoint and ignores a superseded playback token`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/title/drama")
        val source = VideoSource("source", title.id, "线路一")
        val episode = VideoEpisode("one", source.id, "第1集", "https://video.example/one", 0, title.id)
        val media = VideoMediaLink("https://media.example/one.mp4")
        val repository = VideoLibraryRepository(object : VideoLibraryPersistence {
            override fun load(): VideoLibrarySnapshot? = null
            override suspend fun save(snapshot: VideoLibrarySnapshot) = Unit
        }, this)
        val root = VideoSiteRoot("https://video.example", 1L)
        val viewModel = DramaViewModel(
            FakeResolver(VideoRootResolution(root, VideoRootResolutionStatus.RESOLVED, "ok")),
            FakeAdapter(VideoTitleDetail(title, listOf(source)), mapOf(source.id to listOf(episode)), mapOf(episode.id to media)),
            VideoLibraryDramaStore(repository), FakeDownloadEnqueuer(), this
        )
        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.openEpisode(episode)
        advanceUntilIdle()
        val firstToken = viewModel.playback.value.playbackToken
        viewModel.confirmPlayback(firstToken)
        viewModel.recordPlaybackPosition(firstToken, 23_000L)
        viewModel.closePlayback()
        viewModel.recordPlaybackPosition(firstToken, 0L)
        viewModel.confirmPlayback(firstToken)
        assertEquals(23_000L, repository.episodePosition(title, source, episode))
        viewModel.resumeRecentViewing()
        viewModel.recordPlaybackPosition(firstToken, 9_999L)
        advanceUntilIdle()

        assertEquals(23_000L, viewModel.playback.value.initialPositionMs)
        assertTrue(firstToken != viewModel.playback.value.playbackToken)
        viewModel.recordPlaybackPosition(firstToken, 0L)
        assertEquals(23_000L, repository.episodePosition(title, source, episode))
    }

    @Test
    fun `player can select any source and switch back while keeping the matching episode`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val first = VideoSource("first", title.id, "线路一")
        val second = VideoSource("second", title.id, "线路二")
        val third = VideoSource("third", title.id, "线路三")
        val firstEpisode = VideoEpisode("one", first.id, "第1集", "https://video.example/one", 0, title.id)
        val thirdEpisode = VideoEpisode("three", third.id, "01", "https://video.example/three", 2, title.id)
        val firstMedia = VideoMediaLink("https://media.example/one.m3u8")
        val thirdMedia = VideoMediaLink("https://media.example/three.m3u8")
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = FakeAdapter(VideoTitleDetail(title, listOf(first, second, third)), mapOf(first.id to listOf(firstEpisode), third.id to listOf(thirdEpisode)), mapOf(firstEpisode.id to firstMedia, thirdEpisode.id to thirdMedia)),
            library = FakeLibrary(), downloadEnqueuer = FakeDownloadEnqueuer(), coroutineScope = this
        )
        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.openEpisode(firstEpisode)
        advanceUntilIdle()

        assertTrue(viewModel.selectPlaybackSource(third))
        advanceUntilIdle()
        assertEquals(third, viewModel.selectedSource.value)
        assertEquals(thirdEpisode, viewModel.playback.value.episode)
        assertEquals(thirdMedia, viewModel.playback.value.media)
        assertTrue(viewModel.selectPlaybackSource(first))
        advanceUntilIdle()
        assertEquals(firstEpisode, viewModel.playback.value.episode)
        assertEquals(firstMedia, viewModel.playback.value.media)
    }

    @Test
    fun `source without the same episode asks for manual selection instead of playing a different one`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val first = VideoSource("first", title.id, "线路一")
        val second = VideoSource("second", title.id, "线路二")
        val current = VideoEpisode("one", first.id, "第1集", "https://video.example/one", 0, title.id)
        val other = VideoEpisode("four", second.id, "第4集", "https://video.example/four", 0, title.id)
        val adapter = FakeAdapter(VideoTitleDetail(title, listOf(first, second)), mapOf(first.id to listOf(current), second.id to listOf(other)), mapOf(current.id to VideoMediaLink("https://media.example/one.m3u8"), other.id to VideoMediaLink("https://media.example/four.m3u8")))
        val viewModel = DramaViewModel(FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1), VideoRootResolutionStatus.RESOLVED, "ok")), adapter, FakeLibrary(), FakeDownloadEnqueuer(), this)
        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.openEpisode(current)
        advanceUntilIdle()

        assertTrue(viewModel.selectPlaybackSource(second))
        advanceUntilIdle()
        assertEquals(listOf(other), viewModel.sourceEpisodes.value)
        assertEquals(null, viewModel.playback.value.media)
        assertTrue(viewModel.playback.value.message.contains("手动选择"))
        viewModel.openEpisode(other)
        advanceUntilIdle()
        assertEquals(other, viewModel.playback.value.episode)
    }

    @Test
    fun `failed in-player source switch can retry without returning to detail`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val first = VideoSource("first", title.id, "线路一")
        val second = VideoSource("second", title.id, "线路二")
        val old = VideoEpisode("one", first.id, "第1集", "https://video.example/one", 0, title.id)
        val next = VideoEpisode("two", second.id, "第1集", "https://video.example/two", 0, title.id)
        val adapter = FakeAdapter(VideoTitleDetail(title, listOf(first, second)), mapOf(first.id to listOf(old), second.id to listOf(next)), mapOf(old.id to VideoMediaLink("https://media.example/one.m3u8"), next.id to VideoMediaLink("https://media.example/two.m3u8")))
        val viewModel = DramaViewModel(FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1), VideoRootResolutionStatus.RESOLVED, "ok")), adapter, FakeLibrary(), FakeDownloadEnqueuer(), this)
        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.openEpisode(old)
        advanceUntilIdle()
        adapter.remainingEpisodeFailures = 1

        assertTrue(viewModel.selectPlaybackSource(second))
        advanceUntilIdle()
        assertFalse(viewModel.playback.value.isLoading)
        assertTrue(viewModel.playback.value.message.contains("切换片源失败"))
        viewModel.retryPlayback()
        advanceUntilIdle()
        assertEquals(next, viewModel.playback.value.episode)
        assertNotNull(viewModel.playback.value.media)
    }

    @Test
    fun `closing player during a source switch cannot restart playback in the background`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val first = VideoSource("first", title.id, "线路一")
        val second = VideoSource("second", title.id, "线路二")
        val old = VideoEpisode("one", first.id, "第1集", "https://video.example/one", 0, title.id)
        val next = VideoEpisode("two", second.id, "第1集", "https://video.example/two", 0, title.id)
        val base = FakeAdapter(VideoTitleDetail(title, listOf(first, second)), mapOf(first.id to listOf(old), second.id to listOf(next)), mapOf(old.id to VideoMediaLink("https://media.example/one.m3u8"), next.id to VideoMediaLink("https://media.example/two.m3u8")))
        val pending = CompletableDeferred<Unit>()
        val adapter = object : VideoSiteAdapter by base {
            override suspend fun loadEpisodes(root: VideoSiteRoot, source: VideoSource): List<VideoEpisode> {
                if (source.id == second.id) pending.await()
                return base.loadEpisodes(root, source)
            }
        }
        val viewModel = DramaViewModel(FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1), VideoRootResolutionStatus.RESOLVED, "ok")), adapter, FakeLibrary(), FakeDownloadEnqueuer(), this)
        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.openEpisode(old)
        advanceUntilIdle()
        assertTrue(viewModel.selectPlaybackSource(second))
        runCurrent()
        viewModel.closePlayback()
        pending.complete(Unit)
        advanceUntilIdle()
        assertEquals(null, viewModel.playback.value.episode)
        assertEquals(null, viewModel.playback.value.media)
    }

    @Test
    fun `late source response cannot overwrite a newer in-player source selection`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val first = VideoSource("first", title.id, "线路一")
        val slow = VideoSource("slow", title.id, "线路二")
        val latest = VideoSource("latest", title.id, "线路三")
        val old = VideoEpisode("one", first.id, "第1集", "https://video.example/one", 0, title.id)
        val slowEpisode = VideoEpisode("two", slow.id, "第1集", "https://video.example/two", 0, title.id)
        val latestEpisode = VideoEpisode("three", latest.id, "第1集", "https://video.example/three", 0, title.id)
        val base = FakeAdapter(VideoTitleDetail(title, listOf(first, slow, latest)), mapOf(first.id to listOf(old), slow.id to listOf(slowEpisode), latest.id to listOf(latestEpisode)), mapOf(old.id to VideoMediaLink("https://media.example/one.m3u8"), slowEpisode.id to VideoMediaLink("https://media.example/two.m3u8"), latestEpisode.id to VideoMediaLink("https://media.example/three.m3u8")))
        val pending = CompletableDeferred<Unit>()
        val adapter = object : VideoSiteAdapter by base {
            override suspend fun loadEpisodes(root: VideoSiteRoot, source: VideoSource): List<VideoEpisode> {
                if (source.id == slow.id) pending.await()
                return base.loadEpisodes(root, source)
            }
        }
        val viewModel = DramaViewModel(FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1), VideoRootResolutionStatus.RESOLVED, "ok")), adapter, FakeLibrary(), FakeDownloadEnqueuer(), this)
        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.openEpisode(old)
        advanceUntilIdle()
        assertTrue(viewModel.selectPlaybackSource(slow))
        runCurrent()
        assertTrue(viewModel.selectPlaybackSource(latest))
        runCurrent()
        pending.complete(Unit)
        advanceUntilIdle()
        assertEquals(latest, viewModel.selectedSource.value)
        assertEquals(latestEpisode, viewModel.playback.value.episode)
    }

    @Test
    fun `unrecognised search pages show retryable unconfirmed result message`() = runTest {
        val badPage = object : VideoPageFetcher {
            override suspend fun get(url: String): String = "<html>unexpected</html>"
        }
        val router = object : VideoPageFetcher {
            override suspend fun get(url: String): String = error("use search routes")
            override fun searchRoutes() = VideoSearchRoutes(badPage, badPage)
        }
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = DefaultVideoSiteAdapter(router, kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)),
            library = FakeLibrary(),
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )
        advanceUntilIdle()
        viewModel.search("Drama")
        advanceUntilIdle()
        assertEquals("搜索结果暂时无法确认，请重试", viewModel.searchResults.value.message)
        assertTrue(viewModel.searchResults.value.canRetry)
        assertTrue(viewModel.searchResults.value.results.isEmpty())
    }

    @Test fun helpRetryRequestsFreshPageButDoesNotStartPlaybackOrMarkTheNextEpisodeAsARetry() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/title/drama")
        val source = VideoSource("s", title.id, "线路")
        val episodes = (1..2).map { VideoEpisode("e$it", source.id, "第${it}集", "https://video.example/$it", it, title.id) }
        val library = FakeLibrary().apply { recentEpisodeId = "last-working" }
        val vm = DramaViewModel(
            FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            FakeAdapter(VideoTitleDetail(title, listOf(source)), mapOf(source.id to episodes),
                episodes.associate { it.id to VideoMediaLink(it.url, playbackMode = VideoPlaybackMode.SITE_PLAYER) }),
            library, null, this
        )
        advanceUntilIdle()
        vm.openTitle(title)
        advanceUntilIdle()
        vm.openEpisode(episodes.first())
        advanceUntilIdle()
        val first = vm.playback.value
        assertFalse(first.refreshWebPage)
        vm.retryPlayback()
        advanceUntilIdle()
        val retry = vm.playback.value
        assertTrue(retry.refreshWebPage)
        assertEquals(first.episode, retry.episode)
        assertTrue(first.playbackToken != retry.playbackToken)
        vm.confirmPlayback(first.playbackToken)
        assertEquals("last-working", library.recentEpisodeId)
        vm.openEpisode(episodes.last())
        advanceUntilIdle()
        assertFalse(vm.playback.value.refreshWebPage)
        assertEquals(0, library.viewingCalls)
    }

    @Test
    fun `a blank web player never replaces viewing history and old frames cannot confirm a switch`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/title/drama")
        val sources = (1..3).map { VideoSource("source$it", title.id, "线路$it") }
        val episodes = sources.map { VideoEpisode("ep-${it.id}", it.id, "第1集", "https://video.example/${it.id}", 0, title.id) }
        val saved = FakeLibrary().apply { recentEpisodeId = "last-working" }
        val viewModel = DramaViewModel(
            FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            FakeAdapter(VideoTitleDetail(title, sources), episodes.groupBy { it.sourceId },
                episodes.associate { it.id to VideoMediaLink(it.url, playbackMode = VideoPlaybackMode.SITE_PLAYER) }),
            saved, FakeDownloadEnqueuer(), this
        )
        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.openEpisode(episodes.first())
        advanceUntilIdle()
        val first = viewModel.playback.value.playbackToken
        assertEquals("last-working", saved.recentEpisodeId)
        assertTrue(viewModel.tryNextPlaybackSource())
        advanceUntilIdle()
        val second = viewModel.playback.value.playbackToken
        assertTrue(viewModel.tryNextPlaybackSource())
        advanceUntilIdle()
        assertFalse(viewModel.hasAlternativePlaybackSource())
        assertFalse(viewModel.tryNextPlaybackSource())
        viewModel.confirmPlayback(first)
        viewModel.confirmPlayback(second)
        assertEquals("last-working", saved.recentEpisodeId)
        assertEquals("source1", saved.selectedSourceId("drama"))
        val third = viewModel.playback.value.playbackToken
        viewModel.confirmPlayback(third)
        viewModel.confirmPlayback(third)
        assertEquals("ep-source3", saved.recentEpisodeId)
        assertEquals("source3", saved.selectedSourceId("drama"))
        assertEquals(1, saved.viewingCalls)
        viewModel.openEpisode(episodes.last())
        advanceUntilIdle()
        val fourth = viewModel.playback.value.playbackToken
        viewModel.closePlayback()
        viewModel.confirmPlayback(fourth)
        assertEquals(1, saved.viewingCalls)
    }

    @Test
    fun `player failure can switch to the next source and reopen the same episode`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val siteSource = VideoSource("site", title.id, "站内播放")
        val directSource = VideoSource("direct", title.id, "红牛资源")
        val siteEpisode = VideoEpisode("site-episode", siteSource.id, "第1集", "https://video.example/site/1", 0, title.id)
        val directEpisode = VideoEpisode("direct-episode", directSource.id, "第1集", "https://video.example/direct/1", 0, title.id)
        val directMedia = VideoMediaLink("https://media.example/direct/1.mp4")
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = FakeAdapter(
                detail = VideoTitleDetail(title, listOf(siteSource, directSource)),
                episodes = mapOf(siteSource.id to listOf(siteEpisode), directSource.id to listOf(directEpisode)),
                media = mapOf(
                    siteEpisode.id to VideoMediaLink(siteEpisode.url, playbackMode = VideoPlaybackMode.SITE_PLAYER),
                    directEpisode.id to directMedia
                )
            ),
            library = FakeLibrary(),
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.openEpisode(siteEpisode)
        advanceUntilIdle()

        assertTrue(viewModel.hasAlternativePlaybackSource())
        assertTrue(viewModel.tryNextPlaybackSource())
        advanceUntilIdle()

        assertEquals(directSource, viewModel.selectedSource.value)
        assertEquals(directEpisode, viewModel.playback.value.episode)
        assertEquals(directMedia, viewModel.playback.value.media)
        assertFalse(viewModel.hasAlternativePlaybackSource())
    }

    @Test
    fun `resume matches saved source and episode after a provider host changes`() = runTest {
        val currentTitle = VideoTitle("https://new-provider.example/drama", "Drama", "https://new-provider.example/drama")
        val currentSource = VideoSource("${currentTitle.id}#source-stab1-0", currentTitle.id, "Source")
        val currentEpisode = VideoEpisode(
            "${currentSource.id}#episode-https://new-provider.example/play/one",
            currentSource.id,
            "Episode 1",
            "https://new-provider.example/play/one",
            1,
            currentTitle.id
        )
        val media = VideoMediaLink("https://media.example/one.m3u8")
        val savedTitleId = "https://old-provider.example/drama"
        val savedSourceId = "$savedTitleId#source-stab1-0"
        val savedEpisodeId = "$savedSourceId#episode-https://old-provider.example/play/one"
        val library = FakeLibrary().apply {
            recent = VideoRecentViewing(savedTitleId, "Drama", savedSourceId, savedEpisodeId, 0L, 0L, "$savedTitleId")
        }
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://new-provider.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = FakeAdapter(VideoTitleDetail(currentTitle, listOf(currentSource)), mapOf(currentSource.id to listOf(currentEpisode)), mapOf(currentEpisode.id to media)),
            library = library,
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.resumeRecentViewing()
        advanceUntilIdle()

        assertEquals(currentSource, viewModel.selectedSource.value)
        assertEquals(currentEpisode, viewModel.playback.value.episode)
        assertEquals(media, viewModel.playback.value.media)
    }

    @Test
    fun `search requested during root refresh runs after the root is ready`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val resolution = CompletableDeferred<VideoRootResolution>()
        val viewModel = DramaViewModel(
            rootResolver = DramaRootResolver { resolution.await() },
            siteAdapter = FakeAdapter(VideoTitleDetail(title, emptyList()), emptyMap()),
            library = FakeLibrary(),
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        viewModel.search("Drama")
        resolution.complete(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok"))
        advanceUntilIdle()

        assertEquals(listOf(title), viewModel.searchResults.value.results)
    }

    @Test
    fun `deliberate search records once while retry and root continuation do not duplicate it`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val library = FakeLibrary()
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = FakeAdapter(VideoTitleDetail(title, emptyList()), emptyMap(), remainingSearchFailures = 1),
            library = library,
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.search("  Drama  ")
        advanceUntilIdle()
        assertEquals(listOf("Drama"), library.recordedSearchQueries)
        assertEquals(listOf("Drama"), viewModel.searchHistory.value)

        viewModel.retrySearch()
        advanceUntilIdle()
        assertEquals(listOf("Drama"), library.recordedSearchQueries)
    }

    @Test
    fun `pending resume keeps the selected older entry instead of reading latest history`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val source = VideoSource("source", title.id, "Source")
        val first = VideoEpisode("episode-1", source.id, "Episode 1", "https://video.example/episode/1", 1, title.id)
        val second = VideoEpisode("episode-2", source.id, "Episode 2", "https://video.example/episode/2", 2, title.id)
        val resolution = CompletableDeferred<VideoRootResolution>()
        val firstRecent = VideoRecentViewing(title.id, title.name, source.id, first.id, 0L, 20L, title.detailUrl, first.label)
        val secondRecent = VideoRecentViewing(title.id, title.name, source.id, second.id, 0L, 10L, title.detailUrl, second.label)
        val library = FakeLibrary().apply {
            recent = firstRecent
            history = listOf(firstRecent, secondRecent)
        }
        val viewModel = DramaViewModel(
            rootResolver = DramaRootResolver { resolution.await() },
            siteAdapter = FakeAdapter(
                VideoTitleDetail(title, listOf(source)),
                mapOf(source.id to listOf(first, second)),
                mapOf(first.id to VideoMediaLink("https://media.example/1.m3u8"), second.id to VideoMediaLink("https://media.example/2.m3u8"))
            ),
            library = library,
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        viewModel.resumeViewing(secondRecent)
        library.recent = firstRecent
        resolution.complete(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok"))
        advanceUntilIdle()

        assertEquals(second, viewModel.playback.value.episode)
    }

    @Test
    fun `search timeout becomes a retryable network error instead of hanging`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = FakeAdapter(
                detail = VideoTitleDetail(title, emptyList()),
                episodes = emptyMap(),
                searchDelayMillis = 2_000
            ),
            library = FakeLibrary(),
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this,
            searchTimeoutMillis = 1_000
        )

        advanceUntilIdle()
        viewModel.search("Drama")
        advanceUntilIdle()

        assertEquals(DramaRequestError.Network, viewModel.searchResults.value.error)
        assertTrue(viewModel.searchResults.value.canRetry)
    }

    @Test
    fun `resume requested during root refresh continues after the root is ready`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val source = VideoSource("source", title.id, "Source")
        val episode = VideoEpisode("episode-1", source.id, "Episode 1", "https://video.example/episode/1", 1, title.id)
        val media = VideoMediaLink("https://video.example/media/1.m3u8")
        val resolution = CompletableDeferred<VideoRootResolution>()
        val library = FakeLibrary().apply {
            recent = VideoRecentViewing(title.id, title.name, source.id, episode.id, 0L, 0L, title.detailUrl)
        }
        val viewModel = DramaViewModel(
            rootResolver = DramaRootResolver { resolution.await() },
            siteAdapter = FakeAdapter(VideoTitleDetail(title, listOf(source)), mapOf(source.id to listOf(episode)), mapOf(episode.id to media)),
            library = library,
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        viewModel.resumeRecentViewing()
        resolution.complete(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok"))
        advanceUntilIdle()

        assertEquals(episode, viewModel.playback.value.episode)
        assertEquals(media, viewModel.playback.value.media)
    }

    @Test
    fun `recent viewing resumes its remembered source and episode`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val source = VideoSource("source", title.id, "Source")
        val episode = VideoEpisode("episode-1", source.id, "Episode 1", "https://video.example/episode/1", 1, title.id)
        val media = VideoMediaLink("https://video.example/media/1.m3u8")
        val library = FakeLibrary().apply {
            recent = VideoRecentViewing(title.id, title.name, source.id, episode.id, 0L, 0L, title.detailUrl)
        }
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = FakeAdapter(VideoTitleDetail(title, listOf(source)), mapOf(source.id to listOf(episode)), mapOf(episode.id to media)),
            library = library,
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.resumeRecentViewing()
        advanceUntilIdle()

        assertEquals(source, viewModel.selectedSource.value)
        assertEquals(episode, viewModel.playback.value.episode)
        assertEquals(media, viewModel.playback.value.media)
    }

    @Test
    fun `resume detail network failure remains visible instead of silently becoming unavailable`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val source = VideoSource("source", title.id, "Source")
        val episode = VideoEpisode("episode-1", source.id, "Episode 1", "https://video.example/episode/1", 1, title.id)
        val library = FakeLibrary().apply {
            recent = VideoRecentViewing(title.id, title.name, source.id, episode.id, 0L, 0L, title.detailUrl)
        }
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = FakeAdapter(
                detail = VideoTitleDetail(title, listOf(source)),
                episodes = mapOf(source.id to listOf(episode)),
                remainingDetailFailures = 1
            ),
            library = library,
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.resumeRecentViewing()
        advanceUntilIdle()

        assertTrue(viewModel.playback.value.message.contains("网络"))
        assertTrue(viewModel.playback.value.message.contains("重试"))
    }

    @Test
    fun `resume episodes network failure remains visible instead of becoming an empty playlist`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val source = VideoSource("source", title.id, "Source")
        val episode = VideoEpisode("episode-1", source.id, "Episode 1", "https://video.example/episode/1", 1, title.id)
        val library = FakeLibrary().apply {
            recent = VideoRecentViewing(title.id, title.name, source.id, episode.id, 0L, 0L, title.detailUrl)
        }
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = FakeAdapter(
                detail = VideoTitleDetail(title, listOf(source)),
                episodes = mapOf(source.id to listOf(episode)),
                remainingEpisodeFailures = 1
            ),
            library = library,
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.resumeRecentViewing()
        advanceUntilIdle()

        assertTrue(viewModel.playback.value.message.contains("网络"))
        assertTrue(viewModel.playback.value.message.contains("重试"))
    }

    @Test
    fun `creating the view model refreshes the video root immediately`() = runTest {
        var resolveCalls = 0
        val library = FakeLibrary()
        val viewModel = DramaViewModel(
            rootResolver = DramaRootResolver {
                resolveCalls++
                VideoRootResolution(
                    VideoSiteRoot("https://video.example", 1L),
                    VideoRootResolutionStatus.RESOLVED,
                    "ok"
                )
            },
            siteAdapter = null,
            library = library,
            downloadEnqueuer = null,
            coroutineScope = this
        )

        advanceUntilIdle()

        assertEquals(1, resolveCalls)
        assertEquals("https://video.example", viewModel.rootStatus.value.root?.url)
    }

    @Test
    fun `selecting a source exposes only that source episodes and clears previous multi-selection`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val first = VideoSource("first", title.id, "First")
        val second = VideoSource("second", title.id, "Second")
        val adapter = FakeAdapter(
            detail = VideoTitleDetail(title, listOf(first, second)),
            episodes = mapOf(
                first.id to listOf(VideoEpisode("first-1", first.id, "1", "https://video.example/first/1", 1, title.id)),
                second.id to listOf(VideoEpisode("second-1", second.id, "1", "https://video.example/second/1", 1, title.id))
            )
        )
        val library = FakeLibrary()
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = adapter,
            library = library,
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        viewModel.refreshRoot()
        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.toggleEpisode("first-1")
        viewModel.selectSource(second)
        advanceUntilIdle()

        assertEquals(second, viewModel.selectedSource.value)
        assertEquals(listOf("second-1"), viewModel.sourceEpisodes.value.map(VideoEpisode::id))
        assertTrue(viewModel.selectedEpisodeIds.value.isEmpty())
    }

    @Test
    fun `missing resolver and adapter leave the drama flow unavailable instead of throwing`() = runTest {
        val viewModel = DramaViewModel(
            rootResolver = null,
            siteAdapter = null,
            library = FakeLibrary(),
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        viewModel.refreshRoot()
        advanceUntilIdle()
        viewModel.search("anything")
        advanceUntilIdle()

        assertEquals(null, viewModel.rootStatus.value.root)
        assertEquals("片源地址解析服务暂不可用。", viewModel.rootStatus.value.message)
        assertEquals("片源暂时连不上，请稍后再试", viewModel.searchResults.value.message)
    }

    @Test
    fun `opening an episode resolves its real media link for playback`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val source = VideoSource("source", title.id, "Source")
        val episode = VideoEpisode("episode-1", source.id, "Episode 1", "https://video.example/episode/1", 1, title.id)
        val media = VideoMediaLink(playbackUrl = "https://video.example/media/1.m3u8")
        val adapter = FakeAdapter(
            detail = VideoTitleDetail(title, listOf(source)),
            episodes = mapOf(source.id to listOf(episode)),
            media = mapOf(episode.id to media)
        )
        val library = FakeLibrary()
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = adapter,
            library = library,
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        viewModel.refreshRoot()
        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.openEpisode(episode)
        advanceUntilIdle()

        assertEquals(media, viewModel.playback.value.media)
        assertEquals(episode, viewModel.playback.value.episode)
        assertEquals(title.name, viewModel.playback.value.titleName)
        assertTrue(viewModel.playback.value.message.isEmpty())
        val token = viewModel.playback.value.playbackToken
        assertEquals(null, library.recentEpisodeId)
        viewModel.openEpisode(episode)
        advanceUntilIdle()
        viewModel.confirmPlayback(token)
        assertEquals(null, library.recentEpisodeId)
        viewModel.confirmPlayback(viewModel.playback.value.playbackToken)
        assertEquals(episode.id, library.recentEpisodeId)
        assertEquals(1, library.viewingCalls)
    }

    @Test
    fun `opening an episode without a public media link never creates playback`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val source = VideoSource("source", title.id, "Source")
        val episode = VideoEpisode("episode-1", source.id, "Episode 1", "https://video.example/episode/1", 1, title.id)
        val adapter = FakeAdapter(VideoTitleDetail(title, listOf(source)), mapOf(source.id to listOf(episode)))
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = adapter, library = FakeLibrary(), downloadEnqueuer = FakeDownloadEnqueuer(), coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.openEpisode(episode)
        advanceUntilIdle()

        assertEquals(null, viewModel.playback.value.media)
        assertTrue(viewModel.playback.value.message.contains("没有可播放"))
    }

    @Test
    fun `network search failure is not rendered as no results and can retry`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val adapter = FakeAdapter(
            detail = VideoTitleDetail(title, emptyList()),
            episodes = emptyMap(),
            remainingSearchFailures = 1
        )
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = adapter,
            library = FakeLibrary(),
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.search("Drama")
        advanceUntilIdle()

        assertEquals(DramaRequestError.Network, viewModel.searchResults.value.error)
        assertTrue(viewModel.searchResults.value.canRetry)
        assertTrue(!viewModel.searchResults.value.message.contains("没有找到匹配"))

        viewModel.retrySearch()
        advanceUntilIdle()

        assertEquals(listOf(title), viewModel.searchResults.value.results)
        assertEquals(null, viewModel.searchResults.value.error)
    }

    @Test
    fun `network detail failure is visible and retry reloads the title`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val source = VideoSource("source", title.id, "Source")
        val adapter = FakeAdapter(
            detail = VideoTitleDetail(title, listOf(source)),
            episodes = mapOf(source.id to emptyList()),
            remainingDetailFailures = 1
        )
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = adapter,
            library = FakeLibrary(),
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()

        assertEquals(DramaRequestError.Network, viewModel.selectedTitle.value.error)
        assertTrue(viewModel.selectedTitle.value.canRetry)
        assertTrue(viewModel.selectedTitle.value.message.contains("重试"))

        viewModel.retrySelectedTitle()
        advanceUntilIdle()

        assertNotNull(viewModel.selectedTitle.value.detail)
        assertEquals(null, viewModel.selectedTitle.value.error)
    }

    @Test
    fun `network episode failure is visible and retry reloads the selected source`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val source = VideoSource("source", title.id, "Source")
        val episode = VideoEpisode("episode-1", source.id, "Episode 1", "https://video.example/episode/1", 1, title.id)
        val adapter = FakeAdapter(
            detail = VideoTitleDetail(title, listOf(source)),
            episodes = mapOf(source.id to listOf(episode))
        )
        val viewModel = DramaViewModel(
            rootResolver = FakeResolver(VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")),
            siteAdapter = adapter,
            library = FakeLibrary(),
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        adapter.remainingEpisodeFailures = 1
        viewModel.selectSource(source)
        advanceUntilIdle()

        assertEquals(DramaRequestError.Network, viewModel.selectedTitle.value.error)
        assertTrue(viewModel.selectedTitle.value.canRetry)
        assertTrue(viewModel.sourceEpisodes.value.isEmpty())

        viewModel.retrySelectedSource()
        advanceUntilIdle()

        assertEquals(listOf(episode), viewModel.sourceEpisodes.value)
        assertEquals(null, viewModel.selectedTitle.value.error)
    }

    @Test
    fun `search retry refreshes an unavailable root before repeating the query`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        var resolveCalls = 0
        val viewModel = DramaViewModel(
            rootResolver = DramaRootResolver {
                resolveCalls++
                if (resolveCalls == 1) {
                    VideoRootResolution(null, VideoRootResolutionStatus.UNAVAILABLE, "offline")
                } else {
                    VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")
                }
            },
            siteAdapter = FakeAdapter(VideoTitleDetail(title, emptyList()), emptyMap()),
            library = FakeLibrary(),
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.search("Drama")
        assertTrue(viewModel.searchResults.value.canRetry)
        viewModel.retrySearch()
        assertTrue(viewModel.searchResults.value.isLoading)
        advanceUntilIdle()

        assertEquals(2, resolveCalls)
        assertEquals(listOf(title), viewModel.searchResults.value.results)
        assertEquals(null, viewModel.searchResults.value.error)
    }

    @Test
    fun `detail retry refreshes an unavailable root before loading the title`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        var resolveCalls = 0
        val viewModel = DramaViewModel(
            rootResolver = DramaRootResolver {
                resolveCalls++
                if (resolveCalls == 1) {
                    VideoRootResolution(null, VideoRootResolutionStatus.UNAVAILABLE, "offline")
                } else {
                    VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")
                }
            },
            siteAdapter = FakeAdapter(VideoTitleDetail(title, emptyList()), emptyMap()),
            library = FakeLibrary(),
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        assertEquals(DramaRequestError.Unavailable, viewModel.selectedTitle.value.error)

        viewModel.retrySelectedTitle()
        assertTrue(viewModel.selectedTitle.value.isLoading)
        advanceUntilIdle()

        assertEquals(2, resolveCalls)
        assertNotNull(viewModel.selectedTitle.value.detail)
        assertEquals(null, viewModel.selectedTitle.value.error)
    }

    @Test
    fun `source retry refreshes an unavailable root before loading episodes`() = runTest {
        val title = VideoTitle("drama", "Drama", "https://video.example/drama")
        val source = VideoSource("source", title.id, "Source")
        val episode = VideoEpisode("episode-1", source.id, "Episode 1", "https://video.example/episode/1", 1, title.id)
        var resolveCalls = 0
        val viewModel = DramaViewModel(
            rootResolver = DramaRootResolver {
                resolveCalls++
                if (resolveCalls == 2) {
                    VideoRootResolution(null, VideoRootResolutionStatus.UNAVAILABLE, "offline")
                } else {
                    VideoRootResolution(VideoSiteRoot("https://video.example", 1L), VideoRootResolutionStatus.RESOLVED, "ok")
                }
            },
            siteAdapter = FakeAdapter(VideoTitleDetail(title, listOf(source)), mapOf(source.id to listOf(episode))),
            library = FakeLibrary(),
            downloadEnqueuer = FakeDownloadEnqueuer(),
            coroutineScope = this
        )

        advanceUntilIdle()
        viewModel.openTitle(title)
        advanceUntilIdle()
        viewModel.refreshRoot()
        advanceUntilIdle()
        viewModel.selectSource(source)
        advanceUntilIdle()
        assertEquals(DramaRequestError.Unavailable, viewModel.selectedTitle.value.error)

        viewModel.retrySelectedSource()
        assertTrue(viewModel.selectedTitle.value.isLoading)
        advanceUntilIdle()

        assertEquals(3, resolveCalls)
        assertEquals(listOf(episode), viewModel.sourceEpisodes.value)
        assertEquals(null, viewModel.selectedTitle.value.error)
    }

    @Test fun searchDiscoversOneMoveWithoutDuplicatingHistoryOrReplayingToUnverifiedRoots() = runTest {
        val old = VideoSiteRoot("https://former.example", 1)
        val fresh = VideoSiteRoot("https://next.example", 2)
        val page = fresh.url + "/title/1"
        val title = VideoTitle(page, "A", page)
        for (verified in listOf(true, false)) {
            var refreshes = 0
            val roots = mutableListOf<String>()
            val library = FakeLibrary()
            val resolver = DramaRootResolver {
                val initial = refreshes++ == 0
                VideoRootResolution(if (initial) old else fresh,
                    if (verified || initial) VideoRootResolutionStatus.RESOLVED
                    else VideoRootResolutionStatus.USING_CACHED_ROOT, "ok")
            }
            val adapter = object : VideoSiteAdapter by FakeAdapter(VideoTitleDetail(title, emptyList()), emptyMap()) {
                override suspend fun search(root: VideoSiteRoot, query: String): List<VideoTitle> {
                    roots.add(root.url)
                    if (root == old) throw IllegalArgumentException("redirect")
                    return listOf(title)
                }
            }
            val vm = DramaViewModel(resolver, adapter, library, FakeDownloadEnqueuer(), this)
            advanceUntilIdle()
            vm.search("A")
            advanceUntilIdle()
            assertEquals(listOf("A"), library.recordedSearchQueries)
            assertEquals(2, refreshes)
            assertEquals(if (verified) listOf(old.url, fresh.url) else listOf(old.url), roots)
            assertEquals(if (verified) fresh else old, vm.rootStatus.value.root)
            assertEquals(if (verified) listOf(title) else emptyList<VideoTitle>(), vm.searchResults.value.results)
        }
    }

    private class FakeResolver(private val resolution: VideoRootResolution) : DramaRootResolver {
        override suspend fun resolve(): VideoRootResolution = resolution
    }

    private class FakeAdapter(
        private val detail: VideoTitleDetail,
        private val episodes: Map<String, List<VideoEpisode>>,
        private val media: Map<String, VideoMediaLink> = emptyMap(),
        var remainingSearchFailures: Int = 0,
        var remainingDetailFailures: Int = 0,
        var remainingEpisodeFailures: Int = 0,
        private val searchDelayMillis: Long = 0L
    ) : VideoSiteAdapter {
        override suspend fun search(root: VideoSiteRoot, query: String): List<VideoTitle> {
            if (searchDelayMillis > 0) delay(searchDelayMillis)
            if (remainingSearchFailures > 0) {
                remainingSearchFailures--
                throw IOException("simulated search network failure")
            }
            return listOf(detail.title)
        }
        override suspend fun loadDetail(root: VideoSiteRoot, titleUrl: String): VideoTitleDetail {
            if (remainingDetailFailures > 0) {
                remainingDetailFailures--
                throw IOException("simulated detail network failure")
            }
            return detail
        }
        override suspend fun loadEpisodes(root: VideoSiteRoot, source: VideoSource): List<VideoEpisode> {
            if (remainingEpisodeFailures > 0) {
                remainingEpisodeFailures--
                throw IOException("simulated episode network failure")
            }
            return episodes[source.id].orEmpty()
        }
        override suspend fun loadMedia(root: VideoSiteRoot, episode: VideoEpisode): VideoMediaLink? = media[episode.id]
        override fun isDirectMp4(url: String): Boolean = url.endsWith(".mp4")
    }

    private class FakeLibrary : DramaLibrary {
        private val selectedSources = mutableMapOf<String, String>()
        private val downloads = mutableListOf<VideoDownloadTask>()
        var viewingCalls = 0
        var recentEpisodeId: String? = null
        var recent: VideoRecentViewing? = null
        var history: List<VideoRecentViewing> = emptyList()
        val recordedSearchQueries = mutableListOf<String>()
        private val storedSearchHistory = mutableListOf<String>()

        override fun selectedSourceId(titleId: String): String? = selectedSources[titleId]
        override fun selectSource(titleId: String, sourceId: String) { selectedSources[titleId] = sourceId }
        override fun recordViewing(title: VideoTitle, source: VideoSource, episode: VideoEpisode) {
            viewingCalls++
            recentEpisodeId = episode.id
        }
        override fun recentViewing(): VideoRecentViewing? = recent ?: recentEpisodeId?.let { episodeId ->
            VideoRecentViewing("drama", "Drama", "source", episodeId, 0L, 0L)
        }
        override fun recentViewingHistory(): List<VideoRecentViewing> = history.ifEmpty { recentViewing()?.let(::listOf).orEmpty() }
        override fun recordSearchQuery(query: String) {
            recordedSearchQueries += query
            storedSearchHistory.removeAll { it.equals(query, ignoreCase = true) }
            storedSearchHistory.add(0, query)
        }
        override fun searchHistory(): List<String> = storedSearchHistory.toList()
        override fun clearSearchHistory() = storedSearchHistory.clear()
        override fun recordSourceResult(titleId: String, sourceId: String, success: Boolean) = Unit
        override fun orderSources(titleId: String, sources: List<VideoSource>): List<VideoSource> = sources
        override fun enqueueDownload(titleId: String, sourceId: String, episodeId: String, directUrl: String): VideoDownloadTask {
            return VideoDownloadTask("task-$episodeId", titleId, sourceId, episodeId, directUrl, status = VideoDownloadStatus.QUEUED)
                .also(downloads::add)
        }
        override fun downloadQueue(): List<VideoDownloadTask> = downloads.toList()
        override fun registerDownload(task:VideoDownloadTask,replaceHash:String?) {
            downloads.removeAll { it.directUrlHash == replaceHash }
            downloads.add(task)
        }
        override fun applyDownloadStates(updated:List<VideoDownloadTask>) {
            downloads.clear()
            downloads.addAll(updated)
        }
    }

    private class FakeDownloadEnqueuer : DramaDownloadEnqueuer {
        override fun enqueue(url: String): DownloadResult = DownloadResult.Accepted(42L)
    }
}
