package app.capsa.core.model

import kotlinx.serialization.Serializable

/** An OPDS catalog: a public library or the user's own server. The address itself may hold a secret key. */
@Serializable
data class OpdsServer(
    val name: String,
    val url: String,
    val username: String? = null,
    val password: String? = null,
    /** Overrides the search the catalog advertises. */
    val searchTemplate: String? = null,
) {
    companion object {
        val GUTENBERG = OpdsServer(
            name = "Project Gutenberg",
            url = "https://www.gutenberg.org/ebooks.opds/",
            // The search description its catalog links to is a dead page.
            searchTemplate = "https://www.gutenberg.org/ebooks/search.opds/?query={searchTerms}",
        )
    }
}
