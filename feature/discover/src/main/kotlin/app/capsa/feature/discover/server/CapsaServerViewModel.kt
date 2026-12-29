package app.capsa.feature.discover.server

import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.CapsaServer
import app.capsa.core.model.MediaType
import app.capsa.core.model.SecurityReport
import app.capsa.source.server.CapsaServerClient
import app.capsa.source.server.NotPairedException
import app.capsa.source.server.PasswordChangeNeededException
import app.capsa.source.server.ServerException
import app.capsa.source.server.ServerFile
import app.capsa.source.server.ServerPart
import app.capsa.source.server.ServerTitle
import app.capsa.source.server.ServerTitleDetails
import app.capsa.source.server.UnreachableException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.HttpUrl

internal data class ServerProblem(val message: String, val isNotPaired: Boolean)

internal data class CapsaServerUiState(
    /** False until the saved connection has been read. */
    val isReady: Boolean = false,
    val server: CapsaServer? = null,
    /** Suggested when connecting again. */
    val lastAddress: String = "",
    val isConnecting: Boolean = false,
    val connectMessage: String? = null,
    /** The password was right, but only for the first time. */
    val needsNewPassword: Boolean = false,
    /** From a scanned QR code, until the user has decided. */
    val invitation: ServerInvitation? = null,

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
    /** Whether the open title is in the library, or null while that is not known. */
    val isInLibrary: Boolean? = null,
    val isAdding: Boolean = false,

    /** The part whose book is being downloaded. */
    val downloadingPartId: String? = null,
    /** Why the last part could not be opened. */
    val openMessage: String? = null,
    /** What the Security Gate says about a file that it refused. */
    val report: SecurityReport? = null,
    /** For the screen to open, once. */
    val readerTarget: ReaderTarget? = null,
)

internal class CapsaServerViewModel(
    private val repository: CapsaRepository,
    private val sync: ServerSync,
) : ViewModel() {

    private val opener = ServerTitleOpener(repository)

    private val _uiState = MutableStateFlow(CapsaServerUiState())
    val uiState: StateFlow<CapsaServerUiState> = _uiState.asStateFlow()

    /** Null while no server is connected. */
    var client: CapsaServerClient? = null
        private set

    private var connectJob: Job? = null
    private var titlesJob: Job? = null
    private var detailsJob: Job? = null
    private var readJob: Job? = null
    private var libraryJob: Job? = null

    init {
        viewModelScope.launch {
            repository.preferencesStore.capsaServer.collect { server ->
                titlesJob?.cancel()
                detailsJob?.cancel()
                readJob?.cancel()
                libraryJob?.cancel()
                client = server?.let(::CapsaServerClient)
                _uiState.update {
                    CapsaServerUiState(
                        isReady = true,
                        server = server,
                        lastAddress = it.server?.url ?: it.lastAddress,
                        connectMessage = it.connectMessage.takeIf { server == null },
                        invitation = it.invitation,
                    )
                }
                loadMore()
            }
        }
    }

    fun signIn(address: String, username: String, password: String, newPassword: String?) =
        connect(address) { CapsaServerClient.login(it, username.trim(), password, newPassword, Build.MODEL) }

    /** Asks first: a link can come from anywhere. */
    fun onInvitation(invitation: ServerInvitation) = _uiState.update { it.copy(invitation = invitation) }

    fun declineInvitation() = _uiState.update { it.copy(invitation = null) }

    fun acceptInvitation() {
        val invitation = _uiState.value.invitation ?: return
        _uiState.update { it.copy(invitation = null, lastAddress = invitation.address) }
        connect(invitation.address) { CapsaServerClient.pair(it, invitation.code, Build.MODEL) }
    }

    private fun connect(address: String, exchange: suspend (HttpUrl) -> CapsaServer) {
        val url = CapsaServerClient.parseAddress(address)
        if (url == null) {
            _uiState.update { it.copy(connectMessage = "Enter an address such as 192.168.1.10") }
            return
        }
        connectJob?.cancel()
        _uiState.update { it.copy(isConnecting = true, connectMessage = null) }
        connectJob = viewModelScope.launch {
            try {
                repository.preferencesStore.setCapsaServer(exchange(url))
                sync.start()
            } catch (e: UnreachableException) {
                val hint = if ("://" in address) "" else " If it uses https, start the address with https://"
                _uiState.update { it.copy(connectMessage = e.message + hint) }
            } catch (e: PasswordChangeNeededException) {
                _uiState.update { it.copy(connectMessage = e.message, needsNewPassword = true) }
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
        libraryJob?.cancel()
        _uiState.update { it.copy(openTitle = title, details = null, detailsProblem = null, isInLibrary = null) }
        libraryJob = viewModelScope.launch {
            repository.observeWork(title.id).collect { work -> _uiState.update { it.copy(isInLibrary = work != null) } }
        }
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
        readJob?.cancel()
        libraryJob?.cancel()
        _uiState.update {
            it.copy(
                openTitle = null,
                details = null,
                detailsProblem = null,
                downloadingPartId = null,
                openMessage = null,
                report = null,
            )
        }
    }

    fun addToLibrary() {
        val details = _uiState.value.details ?: return
        val current = client ?: return
        if (_uiState.value.isAdding) return
        _uiState.update { it.copy(isAdding = true, openMessage = null) }
        viewModelScope.launch {
            // First, or a deletion that the server has not heard of yet would take the title out again.
            val problem = sync.start().await() ?: addAndWait(current, details)
            _uiState.update { it.copy(isAdding = false, openMessage = problem ?: it.openMessage) }
        }
    }

    /** Returns what went wrong. */
    private suspend fun addAndWait(client: CapsaServerClient, details: ServerTitleDetails): String? {
        try {
            client.addToLibrary(details.id)
        } catch (e: ServerException) {
            return e.message
        }
        sync.start().await()?.let { return it }
        opener.keepWhatWasRead(details)
        sync.start()
        return null
    }

    /** Opens [part], or for null the title where it was left. */
    fun read(part: ServerPart?, context: Context) {
        val details = _uiState.value.details ?: return
        val current = client ?: return
        val chosen = part ?: details.parts.firstOrNull() ?: return
        val file = details.files.firstOrNull { it.id == chosen.fileId } ?: return
        readJob?.cancel()
        _uiState.update { it.copy(downloadingPartId = null, openMessage = null, report = null) }
        readJob = viewModelScope.launch {
            sync.bringUpToDate(details.id)
            val target = if (file.isComic) {
                opener.openComic(details, part)
            } else {
                opener.findInLibrary(file) ?: download(current, chosen, file, context.applicationContext)
            }
            _uiState.update { it.copy(readerTarget = target) }
        }
    }

    private suspend fun download(
        client: CapsaServerClient,
        part: ServerPart,
        file: ServerFile,
        context: Context,
    ): ReaderTarget? {
        _uiState.update { it.copy(downloadingPartId = part.id) }
        return try {
            val report = opener.importBook(client, file, context)
            val target = report.workId?.let { opener.targetOf(it) }
            if (target == null) _uiState.update { it.copy(report = report) }
            target
        } catch (e: ServerException) {
            _uiState.update { it.copy(openMessage = e.message) }
            null
        } finally {
            // When it was replaced by another download, that one has its own mark.
            _uiState.update { if (it.downloadingPartId == part.id) it.copy(downloadingPartId = null) else it }
        }
    }

    fun onReaderOpened() = _uiState.update { it.copy(readerTarget = null) }

    fun dismissReport() = _uiState.update { it.copy(report = null) }

    /** Forgets a connection that the server refuses, to make a new one. */
    fun connectAgain() {
        viewModelScope.launch { repository.preferencesStore.setCapsaServer(null) }
    }

    private fun ServerException.toProblem() = ServerProblem(message, isNotPaired = this is NotPairedException)

    companion object {
        fun factory(repository: CapsaRepository, sync: ServerSync): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    CapsaServerViewModel(repository, sync) as T
            }
    }
}
