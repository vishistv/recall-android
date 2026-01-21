package dev.vishistv.recall.sample

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.vishistv.recall.sample.ui.EditorScreen
import dev.vishistv.recall.sample.ui.FailedScreen
import dev.vishistv.recall.sample.ui.NotesScreen
import dev.vishistv.recall.sample.ui.PreparingScreen

@Composable
fun SampleApp(viewModel: NotesViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    BackHandler(enabled = draft != null, onBack = viewModel::closeEditor)
    when (val current = state) {
        is SampleState.Preparing -> PreparingScreen(current)
        is SampleState.Failed -> FailedScreen(current.message, onRetry = viewModel::retry)
        is SampleState.Ready -> {
            val editing = draft
            if (editing != null) {
                // Keyed so the editor state starts fresh when a different note is opened.
                key(editing.note?.id) {
                    EditorScreen(
                        note = editing.note,
                        onSave = { title, body, topic -> viewModel.save(editing.note?.id, title, body, topic) },
                        onDelete = { editing.note?.let { viewModel.delete(it.id) } },
                        onClose = viewModel::closeEditor,
                    )
                }
            } else {
                NotesScreen(
                    state = current,
                    onQueryChange = viewModel::setQuery,
                    onModeChange = viewModel::setMode,
                    onTopicChange = viewModel::setTopic,
                    onOpen = viewModel::edit,
                    onReset = viewModel::reset,
                )
            }
        }
    }
}
