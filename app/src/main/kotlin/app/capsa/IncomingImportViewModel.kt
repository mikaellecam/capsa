package app.capsa

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.SecurityReport
import app.capsa.feature.discover.server.ServerInvitation
import app.capsa.source.local.LocalFileImporter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Takes files and server links opened with Capsa from other apps, independently of activity recreation. */
internal class IncomingImportViewModel(
    private val appContext: Context,
    private val importer: LocalFileImporter,
    private val repository: CapsaRepository,
) : ViewModel() {

    private val _report = MutableStateFlow<SecurityReport?>(null)
    val report: StateFlow<SecurityReport?> = _report.asStateFlow()

    private val _invitation = MutableStateFlow<ServerInvitation?>(null)
    val invitation: StateFlow<ServerInvitation?> = _invitation.asStateFlow()

    fun open(uri: Uri) {
        if (uri.scheme == "capsa") {
            _invitation.value = ServerInvitation.from(uri)
            return
        }
        viewModelScope.launch {
            _report.value = importer.importUri(context = appContext, uri = uri, repository = repository)
        }
    }

    fun onInvitationShown() {
        _invitation.value = null
    }

    fun dismissReport() {
        _report.value = null
    }
}
