package dev.vishistv.recall.sample.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.vishistv.recall.SearchMode
import dev.vishistv.recall.sample.Note
import dev.vishistv.recall.sample.NoteHit
import dev.vishistv.recall.sample.SampleState
import dev.vishistv.recall.sample.Topic

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    state: SampleState.Ready,
    onQueryChange: (String) -> Unit,
    onModeChange: (SearchMode) -> Unit,
    onTopicChange: (Topic?) -> Unit,
    onOpen: (Note?) -> Unit,
    onReset: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Recall Notes")
                        Text(
                            "${state.stats.documents} notes, ${state.stats.chunks} chunks, ${state.stats.embedderId}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onReset) { Icon(Icons.Default.Refresh, contentDescription = "Reset sample notes") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { onOpen(null) }) { Icon(Icons.Default.Add, contentDescription = "New note") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchField(state.query, onQueryChange)
            ModeSelector(state.mode, onModeChange)
            TopicFilter(state.topic, onTopicChange)
            if (state.query.isBlank()) {
                NoteList(state.notes.filter { state.topic == null || it.topic == state.topic }, onOpen)
            } else {
                ResultList(state.hits, state.query, state.latencyMs, onOpen)
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        placeholder = { Text("Search your notes") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Clear, contentDescription = "Clear") }
            }
        },
        singleLine = true,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeSelector(mode: SearchMode, onModeChange: (SearchMode) -> Unit) {
    val modes = SearchMode.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        modes.forEachIndexed { index, candidate ->
            SegmentedButton(
                selected = candidate == mode,
                onClick = { onModeChange(candidate) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
            ) {
                Text(candidate.name)
            }
        }
    }
}

@Composable
private fun TopicFilter(topic: Topic?, onTopicChange: (Topic?) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(selected = topic == null, onClick = { onTopicChange(null) }, label = { Text("All") })
        for (candidate in Topic.entries) {
            FilterChip(
                selected = topic == candidate,
                onClick = { onTopicChange(if (topic == candidate) null else candidate) },
                label = { Text(candidate.label) },
            )
        }
    }
}

@Composable
private fun NoteList(notes: List<Note>, onOpen: (Note) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(notes, key = { it.id }) { note ->
            Card(onClick = { onOpen(note) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(note.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        note.body,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(note.topic.label, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun ResultList(hits: List<NoteHit>, query: String, latencyMs: Long, onOpen: (Note) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                when (hits.size) {
                    0 -> "No results in $latencyMs ms"
                    1 -> "1 result in $latencyMs ms"
                    else -> "${hits.size} results in $latencyMs ms"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(hits, key = { it.hit.documentId }) { result ->
            Card(onClick = { onOpen(result.note) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(result.note.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text("%.4f".format(result.hit.score), style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.height(4.dp))
                    // The first chunk starts with the title line, which the card already shows.
                    Text(
                        highlight(result.hit.chunkText.removePrefix(result.note.title).trimStart(), query),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${result.note.topic.label}, chunk ${result.hit.chunkIndex}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}
