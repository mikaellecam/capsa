package app.capsa.feature.reader.book.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import app.capsa.feature.reader.book.BookReaderUiState
import app.capsa.feature.reader.book.BookReaderViewModel
import app.capsa.feature.reader.book.ReaderTextSelection
import app.capsa.feature.reader.book.copyToClipboard
import app.capsa.feature.reader.book.dictionary.ExternalDictionaryLauncher
import app.capsa.feature.reader.book.dictionary.OWN_DEFINITION_LABEL
import app.capsa.feature.reader.book.highlightColorHexToCssClass

/** The Translate and Define popovers, wired to the reader. */
@Composable
internal fun ReaderWordPopovers(
    uiState: BookReaderUiState,
    readerContainerSize: IntSize,
    palette: ReaderChromePalette,
    context: Context,
    epubController: PaginatedEpubController,
    viewModel: BookReaderViewModel,
    onOpenDictionaries: () -> Unit,
) {
    var isWritingDefinition by remember(uiState.activeDefinition?.word) { mutableStateOf(false) }

    fun closeAndClearSelection() {
        epubController.clearSelection()
        viewModel.onSelectionChanged(null)
    }

    fun saveAsNote(selection: ReaderTextSelection, note: String) {
        val existing = viewModel.annotations.findExistingAnnotationForSelection(selection)
        val colorHex = existing?.colorHex ?: "#818CF8"
        val newId = viewModel.annotations.addSelectionNote(
            selection = selection,
            quote = selection.text,
            note = note,
            colorHex = colorHex,
        )
        epubController.highlightSelection(
            cssClass = highlightColorHexToCssClass(colorHex),
            annotationId = newId,
            hasNote = true,
        )
        viewModel.onSelectionChanged(null)
    }

    uiState.activeTranslation?.let { translation ->
        ReaderTranslationPopover(
            popover = translation,
            containerSize = readerContainerSize,
            palette = palette,
            onSelectSourceLanguage = viewModel.translation::changeSourceLanguage,
            onSelectTargetLanguage = viewModel.translation::changeTargetLanguage,
            onRetry = viewModel.translation::retry,
            onAllowOnline = viewModel.translation::allowOnlineTranslation,
            onDownloadDictionary = viewModel.translation::downloadOfferedDictionary,
            onSaveAsNote = { saveAsNote(translation.selection, it) },
            onCopy = {
                copyToClipboard(context, it)
                viewModel.showFeedback("Translation copied")
            },
            onOpenExternal = {
                if (!ExternalDictionaryLauncher.launchTranslation(context, translation.selection.text)) {
                    viewModel.showFeedback("No translator app installed")
                }
                closeAndClearSelection()
            },
            onDismiss = ::closeAndClearSelection,
        )
    }

    uiState.activeDefinition?.let { definition ->
        ReaderDefinitionPopover(
            popover = definition,
            containerSize = readerContainerSize,
            palette = palette,
            onSelectSuggestion = { viewModel.dictionary.define(definition.selection, it) },
            onGetDictionaries = onOpenDictionaries,
            onWriteOwnDefinition = { isWritingDefinition = true },
            onSaveAsNote = { saveAsNote(definition.selection, it) },
            onCopy = {
                copyToClipboard(context, it)
                viewModel.showFeedback("Definition copied")
            },
            onOpenExternal = {
                if (!ExternalDictionaryLauncher.launchLookup(context, definition.word)) {
                    viewModel.showFeedback("No dictionary app installed")
                }
                closeAndClearSelection()
            },
            onDismiss = ::closeAndClearSelection,
        )

        if (isWritingDefinition) {
            SelectionNoteDialog(
                selectedQuote = definition.word,
                palette = palette,
                title = "Your definition",
                placeholder = "What does it mean?",
                showColors = false,
                initialNoteText = definition.sections.firstOrNull { it.source == OWN_DEFINITION_LABEL }?.text.orEmpty(),
                onSave = { text, _ ->
                    viewModel.dictionary.saveGlossaryTerm(definition.word, text)
                    isWritingDefinition = false
                },
                onDismiss = { isWritingDefinition = false },
            )
        }
    }
}
