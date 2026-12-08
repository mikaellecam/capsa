package app.capsa.feature.reader.book.dictionary

import android.content.Context
import android.content.Intent

/**
 * Delegates word lookup to installed Android offline dictionary apps (Aard2, GoldenDict,
 * ColorDict, DictTango, Livio Offline Dictionary, or Android system PROCESS_TEXT / DEFINE).
 *
 * Zero network calls, zero extra permissions.
 */
internal object ExternalDictionaryLauncher {

    private const val ACTION_COLORDICT_SEARCH = "colordict.intent.action.SEARCH"
    private const val EXTRA_COLORDICT_QUERY = "EXTRA_QUERY"
    private const val ACTION_AARD2_LOOKUP = "aard2.lookup"
    private const val ACTION_DEFINE = "android.intent.action.DEFINE"
    private const val ACTION_TRANSLATE = "android.intent.action.TRANSLATE"

    fun launchLookup(context: Context, rawWord: String): Boolean {
        val word = rawWord.trim()
        if (word.isEmpty()) return false

        val candidates = listOf(
            Intent(ACTION_COLORDICT_SEARCH).apply {
                putExtra(EXTRA_COLORDICT_QUERY, word)
            },
            Intent(ACTION_AARD2_LOOKUP).apply {
                putExtra(Intent.EXTRA_TEXT, word)
            },
            Intent(ACTION_DEFINE).apply {
                putExtra(Intent.EXTRA_TEXT, word)
            },
            Intent(Intent.ACTION_PROCESS_TEXT).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_PROCESS_TEXT, word)
                putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            },
        )
        return tryLaunchFirstResolved(context, candidates)
    }

    fun launchTranslation(context: Context, rawText: String): Boolean {
        val text = rawText.trim()
        if (text.isEmpty()) return false

        val candidates = listOf(
            Intent(ACTION_TRANSLATE).apply {
                putExtra(Intent.EXTRA_TEXT, text)
            },
            Intent(Intent.ACTION_PROCESS_TEXT).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_PROCESS_TEXT, text)
                putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            },
        )
        return tryLaunchFirstResolved(context, candidates)
    }

    private fun tryLaunchFirstResolved(context: Context, candidates: List<Intent>): Boolean {
        val pm = context.packageManager
        for (intent in candidates) {
            if (intent.resolveActivity(pm) != null) {
                val launched = runCatching {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (launched) return true
            }
        }
        return false
    }
}
