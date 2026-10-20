package com.lovelyreader.ui.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrototypeStateTest {
    @Test
    fun backUnwindsNestedBookRoutes() {
        val reader = PrototypeUiState(route = PrototypeRoute.Reader, readerProgress = 42)

        val detail = reducePrototypeState(reader, PrototypeEvent.Back)
        val search = reducePrototypeState(detail, PrototypeEvent.Back)
        val home = reducePrototypeState(search, PrototypeEvent.Back)

        assertEquals(PrototypeRoute.BookDetail, detail.route)
        assertEquals(PrototypeRoute.BookSearch, search.route)
        assertEquals(PrototypeRoute.Home, home.route)
        assertFalse(home.exitRequested)
        assertEquals(42, detail.readerProgress)
    }

    @Test
    fun readerCenterTapOnlyTogglesChrome() {
        val state = PrototypeUiState(
            route = PrototypeRoute.Reader,
            readerControlsVisible = false,
            readerProgress = 57
        )

        val shown = reducePrototypeState(state, PrototypeEvent.ToggleReaderChrome)
        val hidden = reducePrototypeState(shown, PrototypeEvent.ToggleReaderChrome)

        assertTrue(shown.readerControlsVisible)
        assertEquals(57, shown.readerProgress)
        assertFalse(hidden.readerControlsVisible)
        assertEquals(57, hidden.readerProgress)
    }

    @Test
    fun playerRetryRecoversAndEpisodeSelectionPersists() {
        val player = PrototypeUiState(
            route = PrototypeRoute.DramaPlayer,
            selectedEpisode = 2,
            playbackState = PrototypePlaybackState.Error,
            isPlaying = false
        )

        val selected = reducePrototypeState(player, PrototypeEvent.SelectEpisode(6))
        val recovered = reducePrototypeState(selected, PrototypeEvent.RetryPlayback)

        assertEquals(6, selected.selectedEpisode)
        assertEquals(PrototypeRoute.DramaPlayer, selected.route)
        assertEquals(PrototypePlaybackState.Loading, selected.playbackState)
        assertEquals(6, recovered.selectedEpisode)
        assertEquals(PrototypePlaybackState.Ready, recovered.playbackState)
        assertTrue(recovered.isPlaying)
    }

    @Test
    fun updateFlowRequiresOrderedTransitions() {
        val checking = reducePrototypeState(PrototypeUiState(), PrototypeEvent.StartUpdateCheck)
        val available = reducePrototypeState(checking, PrototypeEvent.UpdateCheckAvailable)
        val downloading = reducePrototypeState(available, PrototypeEvent.StartUpdateDownload)
        val halfway = reducePrototypeState(downloading, PrototypeEvent.UpdateProgress(52))
        val installed = reducePrototypeState(halfway, PrototypeEvent.CompleteUpdate)

        assertEquals(PrototypeUpdateState.Checking, checking.updateState)
        assertEquals(PrototypeUpdateState.Available, available.updateState)
        assertEquals(PrototypeUpdateState.Downloading, downloading.updateState)
        assertEquals(52, halfway.updateProgress)
        assertEquals(PrototypeUpdateState.Downloading, installed.updateState)

        val finished = reducePrototypeState(
            halfway.copy(updateProgress = 100),
            PrototypeEvent.CompleteUpdate
        )
        assertEquals(PrototypeUpdateState.Installed, finished.updateState)
    }
}
