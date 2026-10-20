package com.lovelyreader.ui.prototype

/** Routes used by the local high-fidelity interaction prototype. */
enum class PrototypeRoute {
    Home,
    BookSearch,
    BookDetail,
    Reader,
    DramaHome,
    DramaSearch,
    DramaDetail,
    DramaPlayer,
    Update
}

enum class PrototypeMode { Bookshelf, Drama }

enum class PrototypePlaybackState { Loading, Ready, Error }

enum class PrototypeUpdateState { Idle, Checking, Available, Downloading, Installed, Error }

data class PrototypeUiState(
    val route: PrototypeRoute = PrototypeRoute.Home,
    val mode: PrototypeMode = PrototypeMode.Bookshelf,
    val selectedBookId: String = "book-jiulong",
    val selectedDramaId: String = "drama-nanbu",
    val selectedEpisode: Int = 1,
    val readerControlsVisible: Boolean = false,
    val readerProgress: Int = 32,
    val playbackState: PrototypePlaybackState = PrototypePlaybackState.Ready,
    val isPlaying: Boolean = false,
    val updateState: PrototypeUpdateState = PrototypeUpdateState.Idle,
    val updateProgress: Int = 0,
    val updateSpeedKbps: Int = 0,
    val exitRequested: Boolean = false
)

sealed interface PrototypeEvent {
    data class Navigate(val route: PrototypeRoute) : PrototypeEvent
    data class SelectMode(val mode: PrototypeMode) : PrototypeEvent
    data class SelectBook(val id: String) : PrototypeEvent
    data class SelectDrama(val id: String) : PrototypeEvent
    data class SelectEpisode(val number: Int) : PrototypeEvent
    data object ToggleReaderChrome : PrototypeEvent
    data object TogglePlayback : PrototypeEvent
    data object FailPlayback : PrototypeEvent
    data object RetryPlayback : PrototypeEvent
    data object Back : PrototypeEvent
    data object StartUpdateCheck : PrototypeEvent
    data object UpdateCheckAvailable : PrototypeEvent
    data object StartUpdateDownload : PrototypeEvent
    data class UpdateProgress(val percent: Int, val speedKbps: Int = 860) : PrototypeEvent
    data object CompleteUpdate : PrototypeEvent
    data object UpdateFailed : PrototypeEvent
    data object RetryUpdate : PrototypeEvent
}

fun reducePrototypeState(state: PrototypeUiState, event: PrototypeEvent): PrototypeUiState = when (event) {
    is PrototypeEvent.Navigate -> state.copy(
        route = event.route,
        mode = event.route.toMode(state.mode),
        exitRequested = false
    )

    is PrototypeEvent.SelectMode -> state.copy(
        mode = event.mode,
        route = if (event.mode == PrototypeMode.Drama) PrototypeRoute.DramaHome else PrototypeRoute.Home,
        exitRequested = false
    )

    is PrototypeEvent.SelectBook -> state.copy(
        selectedBookId = event.id,
        route = PrototypeRoute.BookDetail,
        mode = PrototypeMode.Bookshelf,
        exitRequested = false
    )

    is PrototypeEvent.SelectDrama -> state.copy(
        selectedDramaId = event.id,
        route = PrototypeRoute.DramaDetail,
        mode = PrototypeMode.Drama,
        exitRequested = false
    )

    is PrototypeEvent.SelectEpisode -> state.copy(
        selectedEpisode = event.number.coerceAtLeast(1),
        playbackState = PrototypePlaybackState.Loading,
        isPlaying = false
    )

    PrototypeEvent.ToggleReaderChrome -> if (state.route == PrototypeRoute.Reader) {
        state.copy(readerControlsVisible = !state.readerControlsVisible)
    } else {
        state
    }

    PrototypeEvent.TogglePlayback -> if (state.route == PrototypeRoute.DramaPlayer && state.playbackState == PrototypePlaybackState.Ready) {
        state.copy(isPlaying = !state.isPlaying)
    } else {
        state
    }

    PrototypeEvent.FailPlayback -> if (state.route == PrototypeRoute.DramaPlayer) {
        state.copy(playbackState = PrototypePlaybackState.Error, isPlaying = false)
    } else {
        state
    }

    PrototypeEvent.RetryPlayback -> if (state.route == PrototypeRoute.DramaPlayer) {
        state.copy(playbackState = PrototypePlaybackState.Ready, isPlaying = true)
    } else {
        state
    }

    PrototypeEvent.Back -> state.back()

    PrototypeEvent.StartUpdateCheck -> if (state.updateState == PrototypeUpdateState.Idle || state.updateState == PrototypeUpdateState.Error || state.updateState == PrototypeUpdateState.Installed) {
        state.copy(updateState = PrototypeUpdateState.Checking, updateProgress = 0, updateSpeedKbps = 0)
    } else {
        state
    }

    PrototypeEvent.UpdateCheckAvailable -> if (state.updateState == PrototypeUpdateState.Checking) {
        state.copy(updateState = PrototypeUpdateState.Available)
    } else {
        state
    }

    PrototypeEvent.StartUpdateDownload -> if (state.updateState == PrototypeUpdateState.Available) {
        state.copy(updateState = PrototypeUpdateState.Downloading, updateProgress = 0, updateSpeedKbps = 0)
    } else {
        state
    }

    is PrototypeEvent.UpdateProgress -> if (state.updateState == PrototypeUpdateState.Downloading) {
        state.copy(
            updateProgress = event.percent.coerceIn(0, 100),
            updateSpeedKbps = event.speedKbps.coerceAtLeast(0)
        )
    } else {
        state
    }

    PrototypeEvent.CompleteUpdate -> if (state.updateState == PrototypeUpdateState.Downloading && state.updateProgress >= 100) {
        state.copy(updateState = PrototypeUpdateState.Installed, updateProgress = 100, updateSpeedKbps = 0)
    } else {
        state
    }

    PrototypeEvent.UpdateFailed -> if (state.updateState == PrototypeUpdateState.Checking || state.updateState == PrototypeUpdateState.Downloading) {
        state.copy(updateState = PrototypeUpdateState.Error, updateSpeedKbps = 0)
    } else {
        state
    }

    PrototypeEvent.RetryUpdate -> if (state.updateState == PrototypeUpdateState.Error) {
        state.copy(updateState = PrototypeUpdateState.Checking, updateProgress = 0, updateSpeedKbps = 0)
    } else {
        state
    }
}

private fun PrototypeUiState.back(): PrototypeUiState = when (route) {
    PrototypeRoute.Reader -> copy(route = PrototypeRoute.BookDetail, readerControlsVisible = false)
    PrototypeRoute.BookDetail -> copy(route = PrototypeRoute.BookSearch)
    PrototypeRoute.BookSearch -> copy(route = PrototypeRoute.Home, mode = PrototypeMode.Bookshelf)
    PrototypeRoute.DramaPlayer -> copy(route = PrototypeRoute.DramaDetail, playbackState = PrototypePlaybackState.Ready, isPlaying = false)
    PrototypeRoute.DramaDetail -> copy(route = PrototypeRoute.DramaSearch)
    PrototypeRoute.DramaSearch -> copy(route = PrototypeRoute.DramaHome, mode = PrototypeMode.Drama)
    PrototypeRoute.DramaHome -> copy(route = PrototypeRoute.Home, mode = PrototypeMode.Bookshelf)
    PrototypeRoute.Update -> copy(route = PrototypeRoute.Home)
    PrototypeRoute.Home -> copy(exitRequested = true)
}

private fun PrototypeRoute.toMode(current: PrototypeMode): PrototypeMode = when (this) {
    PrototypeRoute.DramaHome, PrototypeRoute.DramaSearch, PrototypeRoute.DramaDetail, PrototypeRoute.DramaPlayer -> PrototypeMode.Drama
    PrototypeRoute.Home, PrototypeRoute.BookSearch, PrototypeRoute.BookDetail, PrototypeRoute.Reader -> PrototypeMode.Bookshelf
    PrototypeRoute.Update -> current
}
