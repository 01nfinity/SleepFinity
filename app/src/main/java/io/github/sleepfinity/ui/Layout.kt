package io.github.sleepfinity.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/**
 * Keeps content a comfortable width on tablets, unfolded foldables and landscape:
 * full width on phones, centered and capped at [max] on wider screens.
 */
fun Modifier.centeredMaxWidth(max: Dp): Modifier =
    this.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = max)
