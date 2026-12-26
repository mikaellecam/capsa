package app.capsa.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.ThemePreferencesStore
import app.capsa.core.model.MediaType
import app.capsa.core.model.SearchSite
import app.capsa.core.security.BrowserSecurityGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.util.Locale

private const val MAX_TEMPLATE_LENGTH = 500
private val SEARCH_PARAMS = setOf("s", "q", "query", "search", "keyword", "keywords", "term")
private val SEARCH_FOLDERS = setOf("search", "find")

/** Reads how the open site is searched: from its search box, or from the search address it gives to search engines. */
internal val FIND_SEARCH_SCRIPT = """
(function () {
  var NAMES = /^(s|q|query|search|keyword|keywords|term|k|word)$/i;
  var IGNORED = /^(submit|button|image|reset|file|password)$/;
  function fromForm(form) {
    if ((form.getAttribute('method') || 'get').toLowerCase() !== 'get') return '';
    var fields = Array.prototype.slice.call(form.elements).filter(function (e) { return e.name && !e.disabled; });
    var box = fields.filter(function (e) {
      return e.type === 'search' || (e.type === 'text' && NAMES.test(e.name));
    })[0];
    if (!box) return '';
    var target;
    try { target = new URL(form.getAttribute('action') || location.href, document.baseURI); } catch (e) { return ''; }
    var values = fields.filter(function (e) {
      if (e === box) return true;
      if (IGNORED.test(e.type) || /csrf|token|nonce/i.test(e.name) || !e.value) return false;
      return (e.type !== 'checkbox' && e.type !== 'radio') || e.checked;
    }).map(function (e) {
      return encodeURIComponent(e.name) + '=' + (e === box ? '{query}' : encodeURIComponent(e.value));
    });
    return target.origin.replace(/^http:/, 'https:') + target.pathname + '?' + values.join('&');
  }
  function fromMetadata() {
    var scripts = document.querySelectorAll('script[type="application/ld+json"]');
    for (var i = 0; i < scripts.length; i++) {
      var text = scripts[i].textContent.replace(/\\\//g, '/');
      var match = /"(https:[^"\s]*)\{search_term(?:_string)?\}([^"\s{]*)"/.exec(text);
      if (match) return match[1] + '{query}' + match[2];
    }
    return '';
  }
  var template = '';
  for (var i = 0; i < document.forms.length && !template; i++) template = fromForm(document.forms[i]);
  return { url: location.href, template: template || fromMetadata() };
})()
""".trimIndent()

@Serializable
private data class ScannedSearch(val url: String, val template: String)

/** How [host] is searched. [isProven] when it comes from a search the reader made. */
internal data class FoundSearch(val host: String, val template: String, val isProven: Boolean)

/** Null when the page does not tell. The answer comes from the page, so it may only point back to the same site. */
internal fun parseFoundSearch(json: String?): FoundSearch? {
    val scanned = json?.let { runCatching { Json.decodeFromString<ScannedSearch>(it) }.getOrNull() } ?: return null
    val host = siteHost(scanned.url) ?: return null
    val proven = searchTemplateFromAddress(scanned.url)
    val template = proven ?: scanned.template
    val isUsable = template.length <= MAX_TEMPLATE_LENGTH && SearchSite.isValidTemplate(template) &&
        siteHost(template)?.let { isSameSite(it, host) } == true
    return if (isUsable) FoundSearch(host, template, isProven = proven != null) else null
}

/** Turns the address of a results page, such as `https://example.org/?s=one+piece`, into a search template. */
internal fun searchTemplateFromAddress(url: String): String? {
    if (!url.startsWith("https://")) return null
    val address = url.substringBefore('#')
    val base = address.substringBefore('?')
    val params = address.substringAfter('?', "").split('&')
    val box = params.indexOfFirst {
        it.substringBefore('=').lowercase(Locale.ROOT) in SEARCH_PARAMS && it.substringAfter('=', "").isNotBlank()
    }
    if (box >= 0) {
        val template = params.mapIndexed { index, param ->
            if (index == box) "${param.substringBefore('=')}=${SearchSite.QUERY}" else param
        }
        return "$base?${template.joinToString("&")}"
    }
    val parts = base.split('/')
    // The first three parts are the scheme and the host.
    val folder = (3 until parts.size - 1).firstOrNull {
        parts[it].lowercase(Locale.ROOT) in SEARCH_FOLDERS && parts[it + 1].isNotBlank()
    } ?: return null
    return (parts.take(folder + 1) + SearchSite.QUERY).joinToString("/")
}

/** The public host of an https address or search template, without "www.". */
internal fun siteHost(url: String): String? {
    val uri = runCatching { URI(url.replace(SearchSite.QUERY, "x")) }.getOrNull() ?: return null
    val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return null
    return host.takeIf { uri.scheme == "https" && !BrowserSecurityGuard.isPrivateOrLoopbackHost(it) }
}

/** Sites often read on a subdomain of the one they are searched on. */
internal fun isSameSite(a: String, b: String): Boolean = a == b || a.endsWith(".$b") || b.endsWith(".$a")

/** A web search has to be told that a comic is meant, while a comic site would then find nothing. */
internal fun browserSearchUrl(site: SearchSite, query: String, mediaType: MediaType): String {
    val isComicOnWeb = mediaType.isComic && site == SearchSite.WEB && query.isNotBlank()
    return site.searchUrl(if (isComicOnWeb) "${query.trim()} ${mediaType.name.lowercase(Locale.ROOT)}" else query)
}

internal enum class ComicSiteStep { OFFER, LEARNING, SAVED }

internal data class ComicSiteUiState(val host: String, val step: ComicSiteStep)

/** Offers to make a site the reader has just read a chapter on the one that manga are searched on. */
internal class ComicSiteViewModel(private val preferences: ThemePreferencesStore) : ViewModel() {
    private val _uiState = MutableStateFlow<ComicSiteUiState?>(null)
    val uiState: StateFlow<ComicSiteUiState?> = _uiState.asStateFlow()

    private val searches = mutableMapOf<String, FoundSearch>()

    fun onPageScanned(found: FoundSearch?) {
        if (found == null) return
        if (found.isProven || searches[found.host]?.isProven != true) searches[found.host] = found
        val state = _uiState.value ?: return
        if (state.step == ComicSiteStep.LEARNING && isSameSite(state.host, found.host)) save(state.host, found)
    }

    fun onChapterOpened(chapterUrl: String) {
        val host = siteHost(chapterUrl) ?: return
        viewModelScope.launch {
            val known = preferences.searchSites(comics = true).first().all.mapNotNull { siteHost(it.urlTemplate) }
            val declined = preferences.declinedComicSites.first()
            if ((known + declined).none { isSameSite(it, host) }) {
                _uiState.value = ComicSiteUiState(host, ComicSiteStep.OFFER)
            }
        }
    }

    fun accept() {
        val host = _uiState.value?.host ?: return
        val found = searches[host] ?: searches.values.firstOrNull { isSameSite(it.host, host) }
        if (found != null) save(host, found) else _uiState.update { it?.copy(step = ComicSiteStep.LEARNING) }
    }

    fun decline() {
        val host = _uiState.value?.host ?: return
        _uiState.value = null
        viewModelScope.launch { preferences.declineComicSite(host) }
    }

    fun dismiss() {
        _uiState.value = null
    }

    private fun save(host: String, found: FoundSearch) {
        _uiState.value = ComicSiteUiState(host, ComicSiteStep.SAVED)
        val site = SearchSite(name = host, urlTemplate = found.template)
        viewModelScope.launch {
            preferences.updateSearchSites(comics = true) { sites ->
                val others = sites.custom.filter { it.urlTemplate != site.urlTemplate }
                sites.copy(custom = others + site, defaultTemplate = site.urlTemplate)
            }
        }
    }

    companion object {
        fun factory(preferences: ThemePreferencesStore): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = ComicSiteViewModel(preferences) as T
            }
    }
}
