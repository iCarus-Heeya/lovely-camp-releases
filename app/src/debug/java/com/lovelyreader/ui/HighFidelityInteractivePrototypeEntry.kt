package com.lovelyreader.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lovelyreader.ui.prototype.HighFidelityInteractivePrototypeScreen as PrototypeScreen

/** Debug-only entry point for the local interactive visual prototype. */
internal fun highFidelityInteractivePrototypeEnabled(isDebuggable: Boolean): Boolean = isDebuggable

internal fun highFidelityInteractivePrototypeEntryLabel(): String = "体验预览"

@Composable
internal fun HighFidelityInteractivePrototypeScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    PrototypeScreen(onClose = onClose, modifier = modifier)
}
