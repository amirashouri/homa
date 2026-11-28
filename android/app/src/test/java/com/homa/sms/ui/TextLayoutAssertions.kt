package com.homa.sms.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult

/** Text layout the node's semantics exposes, for direction assertions. */
internal fun SemanticsNodeInteraction.textLayoutResult(): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
    return results.single()
}

/**
 * Whether the paragraph starts at the visual right edge, i.e. reads right to
 * left.
 *
 * Robolectric draws every glyph with a fake advance, so a bounding box says
 * nothing about alignment; asking which character lies under each edge does.
 */
internal fun TextLayoutResult.startsAtRightEdge(): Boolean {
    val y = size.height / 2f
    return getOffsetForPosition(Offset(size.width - 0.5f, y)) == 0 &&
        getOffsetForPosition(Offset(0.5f, y)) == layoutInput.text.length
}

/** Whether the paragraph starts at the visual left edge, i.e. reads left to right. */
internal fun TextLayoutResult.startsAtLeftEdge(): Boolean {
    val y = size.height / 2f
    return getOffsetForPosition(Offset(0.5f, y)) == 0 &&
        getOffsetForPosition(Offset(size.width - 0.5f, y)) == layoutInput.text.length
}
