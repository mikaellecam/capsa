package app.capsa.feature.discover.server

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.CapsaServer
import app.capsa.core.model.MediaType
import app.capsa.source.server.CapsaServerClient
import app.capsa.source.server.NotPairedException
import app.capsa.source.server.ServerException
import app.capsa.source.server.ServerTitle
import app.capsa.source.server.ServerTitleDetails
import app.capsa.source.server.UnreachableException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ServerProblem(val message: String, val isNotPaired: Boolean)

internal data class CapsaServerUiState(
    /** False until the saved connection has been read. */
    val isReady: Boolean = false,
    val server: CapsaServer? = null,
    /** Suggested when connecting again. */
    val lastAddress: String = "",
    val isConnecting: Boolean = false,
    val connectMessage: String? = null,

    val query: String = "",
    /** Null for everything. */
    val kind: MediaType? = null,
    val titles: List<ServerTitle> = emptyList(),
    /** Where the next titles start, or null when all of them are here. */
    val nextOffset: Int? = 0,
    val isLoading: Boolean = false,
    val problem: ServerProblem? = null,

    val openTitle: ServerTitle? = null,
    val details: ServerTitleDetails? = null,
    val detailsProblem: ServerProblem? = null,
)

internal class CapsaServerViewModel(private val repository: CapsaRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(CapsaServerUiState())
    val uiState: StateFlow<CapsaServerUiState> = _uiState.asStateFlow()

    /** Null while no server is connected. */
    var client: CapsaServerClient? = null
        private set

    private var connectJob: Job? = null
    private var titlesJob: Job? = null
    private var detailsJob: Job? = null

    init {
        viewModelScope.launch {
            repository.preferencesStore.capsaServer.collect { server ->
                titlesJob?.cancel()
                detailsJob?.cancel()
                client = server?.let(::CapsaServerClient)
                _uiState.update {
                    CapsaServerUiState(
                        isReady = true,
                        server = server,
                        lastAddress = it.server?.url ?: it.lastAddress,
                        connectMessage = it.connectMessage.takeIf { server == null },
                    )
                }
                loadMore()
            }
        }
    }

    fun connect(address: String, code: String) {
        val url = CapsaServerClient.parseAddress(address)
        if (url == null) {
            _uiState.update { it.copy(connectMessage = "Enter an address such as 192.168.1.10") }
            return
        }
        connectJob?.cancel()
        _uiState.update { it.copy(isConnecting = true, connectMessage = null) }
        connectJob = viewModelScope.launch {
            try {
                val server = CapsaServerClient.pair(url, code.trim(), Build.MODEL)
                repository.preferencesStore.setCapsaServer(server)
            } catch (e: UnreachableException) {
                val hint = if ("://" in address) "" else " If it uses https, start the address with https://"
                _uiState.update { it.copy(connectMessage = e.message + hint) }
            } catch (e: ServerException) {
                _uiState.update { it.copy(connectMessage = e.message) }
            }
            _uiState.update { it.copy(isConnecting = false) }
        }
    }

    /** Always works on this side: a server that is gone for good must not stay connected. */
    fun disconnect() {
        val server = _uiState.value.server ?: return
        val current = client ?: return
        viewModelScope.launch {
            try {
                current.disconnect(server.deviceId)
            } catch (_: NotPairedException) {
                // The server has already removed this device.
            } catch (e: ServerException) {
                _uiState.update { it.copy(connectMessage = "${e.message} It still lists this device.") }
            }
            repository.preferencesStore.setCapsaServer(null)
        }
    }

    fun search(query: String) = restart { it.copy(query = query.trim()) }

    fun selectKind(kind: MediaType?) = restart { it.copy(kind = kind) }

    fun retry() {
        _uiState.update { it.copy(problem = null) }
        loadMore()
    }

    private fun restart(change: (CapsaServerUiState) -> CapsaServerUiState) {
        titlesJob?.cancel()
        _uiState.update { change(it).copy(titles = emptyList(), nextOffset = 0, isLoading = false, problem = null) }
        loadMore()
    }

    fun loadMore() {
        val state = _uiState.value
        val offset = state.nextOffset ?: return
        val current = client ?: return
        if (state.isLoading || state.problem != null) return
        _uiState.update { it.copy(isLoading = true) }
        titlesJob = viewModelScope.launch {
            try {
                val page = current.titles(state.query, state.kind, offset)
                val next = offset + page.titles.size
                _uiState.update {
                    it.copy(
                        // A scan between two pages can move a title from one to the other.
                        titles = (it.titles + page.titles).distinctBy(ServerTitle::id),
                        nextOffset = next.takeIf { page.titles.isNotEmpty() && next < page.total },
                        isLoading = false,
                    )
                }
            } catch (e: ServerException) {
                _uiState.update { it.copy(isLoading = false, problem = e.toProblem()) }
            }
        }
    }

    fun open(title: ServerTitle) {
        val current = client ?: return
        detailsJob?.cancel()
        _uiState.update { it.copy(openTitle = title, details = null, detailsProblem = null) }
        detailsJob = viewModelScope.launch {
            try {
                val details = current.title(title.id)
                _uiState.update { it.copy(details = details) }
            } catch (e: ServerException) {
                _uiState.update { it.copy(detailsProblem = e.toProblem()) }
            }
        }
    }

    fun closeTitle() {
        detailsJob?.cancel()
        _uiState.update { it.copy(openTitle = null, details = null, detailsProblem = null) }
    }

    /** Forgets a connection that the server refuses, to make a new one. */
    fun connectAgain() {
        viewModelScope.launch { repository.preferencesStore.setCapsaServer(null) }
    }

    private fun ServerException.toProblem() = ServerProblem(message, isNotPaired = this is NotPairedException)

    companion object {
        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = CapsaServerViewModel(repository) as T
            }
    }
}
