package dev.vishistv.recall.sample

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.vishistv.recall.DownloadState
import dev.vishistv.recall.ModelDownloader
import dev.vishistv.recall.ModelSource
import dev.vishistv.recall.OnnxEmbedder
import dev.vishistv.recall.Recall
import dev.vishistv.recall.RecallConfig
import dev.vishistv.recall.SearchMode
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.measureTimedValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NotesViewModel(application: Application) : AndroidViewModel(application) {

    private val store = NotesStore(application)
    private val files = ModelFiles(application)
    private var embedder: OnnxEmbedder? = null
    private var recall: Recall? = null
    private var setup: Job? = null

    private val request = MutableStateFlow(SearchRequest("", SearchMode.Hybrid, null))
    private val mutableState = MutableStateFlow<SampleState>(SampleState.Preparing("Checking model files", null))
    private val mutableDraft = MutableStateFlow<Draft?>(null)

    val state: StateFlow<SampleState> = mutableState.asStateFlow()
    val draft: StateFlow<Draft?> = mutableDraft.asStateFlow()

    init {
        retry()
    }

    fun retry() {
        setup?.cancel()
        setup = viewModelScope.launch { prepare() }
    }

    fun setQuery(query: String) = request.update { it.copy(query = query) }

    fun setMode(mode: SearchMode) = request.update { it.copy(mode = mode) }

    fun setTopic(topic: Topic?) = request.update { it.copy(topic = topic) }

    fun edit(note: Note?) {
        mutableDraft.value = Draft(note)
    }

    fun closeEditor() {
        mutableDraft.value = null
    }

    fun save(id: String?, title: String, body: String, topic: Topic) {
        val note = Note(id ?: UUID.randomUUID().toString(), title.trim(), body.trim(), topic)
        viewModelScope.launch {
            val current = ready() ?: return@launch
            val notes = if (id == null) listOf(note) + current.notes else current.notes.map { if (it.id == id) note else it }
            store.save(notes)
            recall?.index(note.toDocument())
            updateReady { it.copy(notes = notes) }
            mutableDraft.value = null
            refreshResults()
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            val current = ready() ?: return@launch
            val notes = current.notes.filterNot { it.id == id }
            store.save(notes)
            recall?.remove(id)
            updateReady { it.copy(notes = notes) }
            mutableDraft.value = null
            refreshResults()
        }
    }

    /** Puts the seed notes back, which also exercises clearing the whole index. */
    fun reset() {
        viewModelScope.launch {
            val recall = recall ?: return@launch
            store.save(seedNotes)
            recall.clear()
            recall.index(seedNotes.map { it.toDocument() })
            updateReady { it.copy(notes = seedNotes) }
            refreshResults()
        }
    }

    override fun onCleared() {
        recall?.close()
        embedder?.close()
    }

    private suspend fun prepare() {
        try {
            download(files.model, "model")
            download(files.vocab, "vocabulary")
            mutableState.value = SampleState.Preparing("Loading model", null)
            val embedder = OnnxEmbedder(getApplication(), files.model, files.vocab).also { embedder = it }
            val recall = Recall.open(getApplication(), RecallConfig(embedder)).also { recall = it }
            mutableState.value = SampleState.Preparing("Indexing notes", null)
            val notes = store.load()
            recall.index(notes.map { it.toDocument() })
            mutableState.value = SampleState.Ready(notes, "", SearchMode.Hybrid, null, emptyList(), 0, recall.stats.value)
            viewModelScope.launch { recall.stats.collect { stats -> updateReady { it.copy(stats = stats) } } }
            request.collectLatest { search ->
                updateReady { it.copy(query = search.query, mode = search.mode, topic = search.topic) }
                if (search.query.isBlank()) {
                    updateReady { it.copy(hits = emptyList(), latencyMs = 0) }
                } else {
                    delay(DEBOUNCE_MS)
                    search(search)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            mutableState.value = SampleState.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun download(source: ModelSource.Download, label: String) {
        ModelDownloader.ensure(source).collect { state ->
            when (state) {
                is DownloadState.Progress -> mutableState.value = SampleState.Preparing(
                    step = "Downloading $label",
                    fraction = state.totalBytes?.let { total -> state.bytesRead.toFloat() / total },
                )
                DownloadState.Done -> Unit
                is DownloadState.Failed -> throw state.cause
            }
        }
    }

    private suspend fun search(search: SearchRequest) {
        val recall = recall ?: return
        val notes = ready()?.notes?.associateBy { it.id } ?: return
        val filter: ((Map<String, String>) -> Boolean)? = search.topic?.let { topic ->
            { metadata -> metadata[METADATA_TOPIC] == topic.name }
        }
        val (hits, elapsed) = measureTimedValue {
            recall.search(search.query, limit = RESULT_LIMIT, mode = search.mode, filter = filter)
        }
        updateReady { current ->
            current.copy(
                hits = hits.mapNotNull { hit -> notes[hit.documentId]?.let { note -> NoteHit(note, hit) } },
                latencyMs = elapsed.inWholeMilliseconds,
            )
        }
    }

    private suspend fun refreshResults() {
        if (request.value.query.isNotBlank()) search(request.value)
    }

    private fun ready(): SampleState.Ready? = mutableState.value as? SampleState.Ready

    private fun updateReady(transform: (SampleState.Ready) -> SampleState.Ready) {
        mutableState.update { if (it is SampleState.Ready) transform(it) else it }
    }

    private data class SearchRequest(val query: String, val mode: SearchMode, val topic: Topic?)

    private companion object {
        const val DEBOUNCE_MS = 150L
        const val RESULT_LIMIT = 20
    }
}
