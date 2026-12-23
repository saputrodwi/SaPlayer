package com.saplayer.app.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.saplayer.app.R
import com.saplayer.app.domain.model.OnlineLyricsCandidate
import com.saplayer.app.domain.model.OnlineLyricsOutcome
import com.saplayer.app.player.formatDuration
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

@Composable
fun LyricsManualSearchPanel(
    query: String,
    isSearching: Boolean,
    outcome: OnlineLyricsOutcome?,
    results: List<OnlineLyricsCandidate>,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelectCandidate: (OnlineLyricsCandidate) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val message = if (outcome == OnlineLyricsOutcome.NOT_FOUND) {
        stringResource(R.string.lyrics_manual_no_results)
    } else {
        lyricsOnlineMessage(outcome)
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.lyrics_manual_search_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(Spacing.touchTarget),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_close),
                    modifier = Modifier.size(Sizes.iconMedium),
                )
            }
        }
        Spacer(modifier = Modifier.height(Spacing.sm))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = {
                Text(text = stringResource(R.string.lyrics_manual_search_label))
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    modifier = Modifier.size(Sizes.iconMedium),
                )
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    if (!isSearching && query.isNotBlank()) onSearch()
                },
            ),
            shape = MaterialTheme.shapes.extraLarge,
        )
        Spacer(modifier = Modifier.height(Spacing.sm))
        Button(
            onClick = onSearch,
            enabled = !isSearching && query.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Spacing.touchTarget),
        ) {
            if (isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Sizes.iconSmall),
                    strokeWidth = Sizes.progressStroke,
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    modifier = Modifier.size(Sizes.iconSmall),
                )
            }
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text(
                text = stringResource(
                    if (isSearching) {
                        R.string.lyrics_online_searching
                    } else {
                        R.string.lyrics_manual_search_button
                    },
                ),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (message != null) {
            Spacer(modifier = Modifier.height(Spacing.md))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (!isSearching && outcome == null) {
            Spacer(modifier = Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.lyrics_manual_search_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (results.isNotEmpty()) {
            Spacer(modifier = Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.lyrics_manual_results_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(Spacing.xs))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            LyricsCandidateList(
                candidates = results,
                onSelect = onSelectCandidate,
            )
        }
    }
}

@Composable
fun LyricsCandidateList(
    candidates: List<OnlineLyricsCandidate>,
    onSelect: (OnlineLyricsCandidate) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        candidates.forEach { candidate ->
            LyricsCandidateRow(
                candidate = candidate,
                onClick = { onSelect(candidate) },
            )
        }
    }
}

@Composable
private fun LyricsCandidateRow(
    candidate: OnlineLyricsCandidate,
    onClick: () -> Unit,
) {
    val unknownArtist = stringResource(R.string.unknown_artist)
    val unknownTitle = stringResource(R.string.unknown_title)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = candidate.title.ifBlank { unknownTitle },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = candidate.artist.ifBlank { unknownArtist },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(Spacing.sm))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatDuration(candidate.durationSeconds * 1_000L),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(Spacing.xxs))
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = if (candidate.synced) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ) {
                Text(
                    text = stringResource(
                        if (candidate.synced) {
                            R.string.lyrics_candidate_synced
                        } else {
                            R.string.lyrics_candidate_plain
                        },
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (candidate.synced) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(
                        horizontal = Spacing.sm,
                        vertical = Spacing.xxs,
                    ),
                )
            }
        }
    }
}

@Composable
fun lyricsOnlineMessage(outcome: OnlineLyricsOutcome?): String? = when (outcome) {
    OnlineLyricsOutcome.NOT_FOUND -> stringResource(R.string.lyrics_online_not_found)
    OnlineLyricsOutcome.NO_NETWORK -> stringResource(R.string.lyrics_online_no_network)
    OnlineLyricsOutcome.ERROR -> stringResource(R.string.lyrics_online_error)
    OnlineLyricsOutcome.MISSING_METADATA -> stringResource(R.string.lyrics_online_missing_metadata)
    OnlineLyricsOutcome.DISABLED -> stringResource(R.string.lyrics_online_disabled)
    OnlineLyricsOutcome.NEEDS_CONFIRMATION ->
        stringResource(R.string.lyrics_online_needs_confirmation)
    else -> null
}
