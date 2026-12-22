package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.SearchHistory

/** Saved and recent searches as chips; tap one to search it again. Shown while the box is empty. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchHistoryChips(history: SearchHistory, modifier: Modifier, onPick: (String) -> Unit) {
    val s by history.state.collectAsStateWithLifecycle()
    if (s.recent.isEmpty() && s.saved.isEmpty()) return
    Column(modifier) {
        if (s.saved.isNotEmpty()) {
            Text(stringResource(R.string.search_saved), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                s.saved.forEach { q ->
                    InputChip(
                        selected = false, onClick = { onPick(q) }, label = { Text(q) },
                        leadingIcon = { Icon(Icons.Rounded.Star, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary) },
                        trailingIcon = {
                            Icon(Icons.Rounded.Close, stringResource(R.string.search_unsave, q), Modifier.size(16.dp).clickable { history.toggleSaved(q) })
                        },
                    )
                }
            }
        }
        if (s.recent.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.search_recent), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                TextButton(onClick = { history.clearRecent() }) { Text(stringResource(R.string.search_clear_recent)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                s.recent.forEach { q ->
                    InputChip(
                        selected = false, onClick = { onPick(q) }, label = { Text(q) },
                        leadingIcon = { Icon(Icons.Rounded.History, null, Modifier.size(16.dp)) },
                        trailingIcon = {
                            Icon(Icons.Rounded.Close, stringResource(R.string.search_forget, q), Modifier.size(16.dp).clickable { history.forget(q) })
                        },
                    )
                }
            }
        }
    }
}

/** A star in the search box: saves the current search, or unsaves it. */
@Composable
fun SaveSearchButton(history: SearchHistory, query: String) {
    val s by history.state.collectAsStateWithLifecycle()
    val saved = s.saved.any { it.equals(query.trim(), true) }
    IconButton(onClick = { history.toggleSaved(query) }) {
        Icon(
            if (saved) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            stringResource(if (saved) R.string.search_unsave_this else R.string.search_save_this),
            tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
