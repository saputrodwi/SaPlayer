package com.saplayer.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.saplayer.app.R
import com.saplayer.app.domain.AlphabetIndexRules
import com.saplayer.app.domain.AlphabetSection
import com.saplayer.app.ui.theme.AlphabetIndexTextStyle
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * A [LazyColumn] paired with the A-Z fast-scroll rail. [labels] must match the items emitted by
 * [content] one-to-one; [AlphabetIndexRules] folds accents and groups numbers/symbols under `#`.
 */
@Composable
fun AlphabetIndexedLazyList(
    labels: List<String>,
    modifier: Modifier = Modifier,
    showIndex: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    val sections = remember(labels, showIndex) {
        if (showIndex) AlphabetIndexRules.build(labels) else emptyList()
    }
    val showRail = sections.size > 1
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Box(modifier = modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(
                start = Spacing.lg,
                top = Spacing.xs,
                end = if (showRail) Spacing.touchTarget else Spacing.lg,
                bottom = Spacing.xs,
            ),
            content = content,
        )
        if (showRail) {
            AlphabetIndexBar(
                sections = sections,
                onSelect = { index ->
                    scope.launch { listState.scrollToItem(index) }
                },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/**
 * Grid counterpart of [AlphabetIndexedLazyList]. [labels] must match the items emitted by
 * [content] one-to-one so the rail jumps to the first item of each letter.
 */
@Composable
fun AlphabetIndexedGrid(
    labels: List<String>,
    columns: GridCells,
    modifier: Modifier = Modifier,
    showIndex: Boolean = true,
    content: LazyGridScope.() -> Unit,
) {
    val sections = remember(labels, showIndex) {
        if (showIndex) AlphabetIndexRules.build(labels) else emptyList()
    }
    val showRail = sections.size > 1
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    Box(modifier = modifier) {
        LazyVerticalGrid(
            columns = columns,
            modifier = Modifier.fillMaxSize(),
            state = gridState,
            contentPadding = PaddingValues(
                start = Spacing.lg,
                top = Spacing.xs,
                end = if (showRail) Spacing.touchTarget else Spacing.lg,
                bottom = Spacing.md,
            ),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            content = content,
        )
        if (showRail) {
            AlphabetIndexBar(
                sections = sections,
                onSelect = { index ->
                    scope.launch { gridState.scrollToItem(index) }
                },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/**
 * Vertical letter rail aligned to the list end. Tap or drag anywhere on the rail to jump to the
 * nearest letter; the active letter highlights with the primary container while pressed.
 */
@Composable
fun AlphabetIndexBar(
    sections: List<AlphabetSection>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (sections.isEmpty()) return
    var activeLetter by remember(sections) { mutableStateOf<String?>(null) }
    val currentSections = rememberUpdatedState(sections)
    val currentOnSelect = rememberUpdatedState(onSelect)
    val indexLabel = stringResource(R.string.alphabet_index)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(Spacing.touchTarget),
        contentAlignment = Alignment.Center,
    ) {
        if (maxHeight < Sizes.alphabetLetter * sections.size) return@BoxWithConstraints
        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = indexLabel }
                .pointerInput(Unit) {
                    fun selectAt(y: Float) {
                        val entries = currentSections.value
                        if (entries.isEmpty() || size.height <= 0) return
                        val fraction = (y / size.height.toFloat()).coerceIn(0f, 1f)
                        val slot = (fraction * (entries.size + 1) - 1f).roundToInt()
                        val section = entries[slot.coerceIn(0, entries.lastIndex)]
                        activeLetter = section.letter
                        currentOnSelect.value(section.itemIndex)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        selectAt(down.position.y)
                        drag(down.id) { change ->
                            selectAt(change.position.y)
                            change.consume()
                        }
                        activeLetter = null
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(vertical = Spacing.xs),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                sections.forEach { section ->
                    val active = section.letter == activeLetter
                    Box(
                        modifier = Modifier
                            .size(Sizes.alphabetLetter)
                            .clip(CircleShape)
                            .background(
                                if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.Transparent
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = section.letter,
                            style = AlphabetIndexTextStyle,
                            color = if (active) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
