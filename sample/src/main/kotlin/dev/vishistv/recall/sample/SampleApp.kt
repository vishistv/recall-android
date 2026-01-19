package dev.vishistv.recall.sample

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.vishistv.recall.sample.ui.FailedScreen
import dev.vishistv.recall.sample.ui.NotesScreen
import dev.vishistv.recall.sample.ui.PreparingScreen

@Composable
fun SampleApp(viewModel: NotesViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val current = state) {
        is SampleState.Preparing -> PreparingScreen(current)
        is SampleState.Failed -> FailedScreen(current.message, onRetry = viewModel::retry)
        is SampleState.Ready -> NotesScreen(
            state = current,
            onQueryChange = viewModel::setQuery,
            onModeChange = viewModel::setMode,
            onTopicChange = viewModel::setTopic,
        )
    }
}
