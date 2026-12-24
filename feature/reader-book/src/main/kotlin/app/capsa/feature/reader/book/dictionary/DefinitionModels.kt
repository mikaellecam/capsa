package app.capsa.feature.reader.book.dictionary

import app.capsa.feature.reader.book.ReaderTextSelection

internal data class ActiveDefinitionPopover(
    val selection: ReaderTextSelection,
    val word: String,
    val isLoading: Boolean = true,
    val sections: List<DefinitionSection> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val hasDictionaries: Boolean = true,
)

internal data class DefinitionSection(
    val source: String,
    val text: String,
)

internal const val OWN_DEFINITION_LABEL = "Your definition"

/** The reader's own definition comes first, then real definitions, then translations. */
internal fun buildDefinitionSections(ownDefinition: String?, hits: List<StarDictHit>): List<DefinitionSection> {
    val own = ownDefinition?.takeIf { it.isNotBlank() }?.let { DefinitionSection(OWN_DEFINITION_LABEL, it) }
    val fromDictionaries = hits
        .sortedBy { it.translations != null }
        .groupBy { it.dictionaryId }
        .values
        .map { entries ->
            DefinitionSection(
                source = entries.first().dictionaryName,
                text = entries.map { it.translations ?: it.definition }.distinct().joinToString("\n\n"),
            )
        }
    return listOfNotNull(own) + fromDictionaries
}
