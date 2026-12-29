package app.capsa.feature.discover.opds

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.OpdsServer
import app.capsa.core.model.SecurityReport
import app.capsa.source.local.LocalFileImporter
import app.capsa.source.server.ServerException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

internal data class LibraryMatch(val server: OpdsServer, val entry: OpdsEntry)

/** One search across every library, started from Discover. */
internal data class LibrarySearch(
    val query: String,
    val matches: List<LibraryMatch> = emptyList(),
    val pending: Int = 0,
    val failed: List<String> = emptyList(),
)

internal data class OpdsUiState(
    val servers: List<OpdsServer> = listOf(OpdsServer.GUTENBERG),
    /** Null while the list of servers is shown. */
    val server: OpdsServer? = null,
    /** Opened lists, the current one last. */
    val feeds: List<OpdsFeed> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val downloading: Set<String> = emptySet(),
    val downloaded: Set<String> = emptySet(),
    val report: SecurityReport? = null,
    val librarySearch: LibrarySearch? = null,
    val isAdding: Boolean = false,
    val isCheckingServer: Boolean = false,
    val addError: String? = null,
) {
    val feed: OpdsFeed? get() = feeds.lastOrNull()
    val canSearch: Boolean
        get() = server?.searchTemplate != null ||
            feeds.firstOrNull()?.let { it.searchTemplate ?: it.searchDescriptionUrl } != null
}

internal class OpdsViewModel(
    private val repository: CapsaRepository,
    private val client: OpdsClient = OpdsClient(),
    private val importer: LocalFileImporter = LocalFileImporter(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(OpdsUiState())
    val uiState: StateFlow<OpdsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var addJob: Job? = null
    private var librarySearchJob: Job? = null

    init {
        viewModelScope.launch {
            repository.preferencesStore.opdsServers.collect { saved ->
                _uiState.update { it.copy(servers = saved + OpdsServer.GUTENBERG) }
            }
        }
    }

    fun openServer(server: OpdsServer) {
        _uiState.update { it.copy(server = server, feeds = emptyList()) }
        openFeed(server.url)
    }

    fun openFeed(url: String) = load { server ->
        val feed = client.fetchFeed(server, url)
        _uiState.update { it.copy(feeds = it.feeds + feed) }
    }

    fun loadMore() {
        val next = _uiState.value.feed?.nextUrl ?: return
        load { server ->
            val more = client.fetchFeed(server, next)
            _uiState.update {
                val current = it.feeds.last()
                val merged = current.copy(entries = current.entries + more.entries, nextUrl = more.nextUrl)
                it.copy(feeds = it.feeds.dropLast(1) + merged)
            }
        }
    }

    fun search(query: String) {
        val root = _uiState.value.feeds.firstOrNull() ?: return
        if (query.isBlank()) return
        load { server ->
            val results = client.search(server, root, query).copy(title = "Results for “${query.trim()}”")
            _uiState.update { it.copy(feeds = listOf(it.feeds.first(), results)) }
        }
    }

    /**
     * Searches each of [servers] once. Call it only when the reader asks: Project Gutenberg blocks addresses that
     * look automated, which searching on each keystroke would.
     */
    fun searchLibraries(query: String, servers: List<OpdsServer>) {
        val words = query.trim()
        if (words.isEmpty() || servers.isEmpty() || _uiState.value.librarySearch?.query == words) return
        librarySearchJob?.cancel()
        _uiState.update { it.copy(librarySearch = LibrarySearch(words, pending = servers.size), error = null) }
        librarySearchJob = viewModelScope.launch {
            servers.forEach { server -> launch { searchLibrary(server, words) } }
        }
    }

    fun clearLibrarySearch() {
        librarySearchJob?.cancel()
        _uiState.update { it.copy(librarySearch = null) }
    }

    private suspend fun searchLibrary(server: OpdsServer, words: String) {
        val found = try {
            client.findBooks(server, words).take(MAX_MATCHES_PER_LIBRARY).map { LibraryMatch(server, it) }
        } catch (_: ServerException) {
            null
        }
        _uiState.update { state ->
            val search = state.librarySearch?.takeIf { it.query == words } ?: return@update state
            state.copy(
                librarySearch = search.copy(
                    matches = search.matches + found.orEmpty(),
                    pending = search.pending - 1,
                    failed = if (found == null) search.failed + server.name else search.failed,
                ),
            )
        }
    }

    /** False when there is nothing left to go back to on this screen. */
    fun goBack(): Boolean {
        if (_uiState.value.server == null) return false
        loadJob?.cancel()
        _uiState.update {
            val remaining = it.feeds.dropLast(1)
            it.copy(
                server = it.server.takeIf { remaining.isNotEmpty() },
                feeds = remaining,
                isLoading = false,
                error = null,
            )
        }
        return true
    }

    fun retry() {
        val state = _uiState.value
        if (state.feeds.isEmpty()) state.server?.let(::openServer) else _uiState.update { it.copy(error = null) }
    }

    private fun load(block: suspend (OpdsServer) -> Unit) {
        val server = _uiState.value.server ?: return
        loadJob?.cancel()
        _uiState.update { it.copy(isLoading = true, error = null) }
        loadJob = viewModelScope.launch {
            try {
                block(server)
                _uiState.update { it.copy(isLoading = false) }
            } catch (e: ServerException) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun download(context: Context, server: OpdsServer, entry: OpdsEntry) {
        val bookUrl = entry.bookUrl ?: return
        if (bookUrl in _uiState.value.downloading) return
        val appContext = context.applicationContext
        _uiState.update { it.copy(downloading = it.downloading + bookUrl, error = null) }

        viewModelScope.launch {
            val folder = File(appContext.cacheDir, "opds_downloads/${System.nanoTime()}").apply { mkdirs() }
            // The import falls back to the file name when a file carries no title.
            val name = entry.title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim().take(80).ifEmpty { "Book" }
            try {
                val offer = client.resolveDownload(server, entry)
                val file = File(folder, "$name.${offer.extension}")
                client.download(server, offer.url, file)
                val report = importer.importUri(appContext, Uri.fromFile(file), repository)
                _uiState.update {
                    val isStored = report.workId != null || report.isDuplicate
                    it.copy(
                        report = report,
                        downloaded = if (isStored) it.downloaded + bookUrl else it.downloaded,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = (e as? ServerException)?.message ?: "The download of “${entry.title}” failed."
                _uiState.update { it.copy(error = message) }
            } finally {
                folder.deleteRecursively()
                _uiState.update { it.copy(downloading = it.downloading - bookUrl) }
            }
        }
    }

    fun dismissReport() = _uiState.update { it.copy(report = null) }

    fun startAdding() = _uiState.update { it.copy(isAdding = true, addError = null) }

    fun cancelAdding() {
        addJob?.cancel()
        _uiState.update { it.copy(isAdding = false, isCheckingServer = false, addError = null) }
    }

    /** Saves the server only once it has answered, so a typo shows up while it can still be corrected. */
    fun addServer(name: String, address: String, username: String, password: String) {
        val url = normalizeServerUrl(address)
        if (url == null) {
            _uiState.update { it.copy(addError = "Enter an address such as https://books.example.org/opds") }
            return
        }
        val candidate = OpdsServer(
            name = name.trim(),
            url = url,
            username = username.trim().ifEmpty { null },
            password = password.ifEmpty { null },
        )
        addJob?.cancel()
        _uiState.update { it.copy(isCheckingServer = true, addError = null) }
        addJob = viewModelScope.launch {
            try {
                val feed = client.fetchFeed(candidate, url)
                val server = candidate.copy(name = candidate.name.ifEmpty { feed.title.ifEmpty { "My server" } })
                repository.preferencesStore.updateOpdsServers { saved -> saved.filter { it.url != url } + server }
                _uiState.update { it.copy(isAdding = false, isCheckingServer = false) }
            } catch (e: ServerException) {
                val hint = if ("://" in address) "" else " If it isn't encrypted, start the address with http://"
                _uiState.update { it.copy(isCheckingServer = false, addError = e.message + hint) }
            }
        }
    }

    fun removeServer(server: OpdsServer) {
        viewModelScope.launch { repository.preferencesStore.updateOpdsServers { it - server } }
    }

    companion object {
        private const val MAX_MATCHES_PER_LIBRARY = 5

        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = OpdsViewModel(repository) as T
            }
    }
}
