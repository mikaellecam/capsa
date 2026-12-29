package app.capsa.core.model

/** A file of the reader's Capsa Server on its way to this device. Once it is here, its source has a path instead. */
sealed interface FileDownload {
    data object Waiting : FileDownload

    /** [percent] is null while the size is not known. */
    data class Running(val percent: Int?) : FileDownload

    data class Failed(val reason: String) : FileDownload

    val isActive: Boolean get() = this !is Failed
}
