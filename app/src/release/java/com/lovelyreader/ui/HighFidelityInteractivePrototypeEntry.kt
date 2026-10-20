package com.lovelyreader.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The interactive prototype is deliberately absent from the public build. */
internal fun highFidelityInteractivePrototypeEnabled(isDebuggable: Boolean): Boolean = false

internal fun highFidelityInteractivePrototypeEntryLabel(): String = "体验预览"

@Composable
internal fun HighFidelityInteractivePrototypeScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Kept as a no-op variant so release composition never contains prototype content.
}
