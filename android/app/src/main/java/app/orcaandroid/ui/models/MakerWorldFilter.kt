package app.orcaandroid.ui.models

/**
 * MakerWorld's printer filter in its search and category lists: the site keeps it in the address as
 * `devModelNames`, with Bambu's internal model code ("N1" = A1 mini; seen on the site on 2026-12-29).
 */
object MakerWorldFilter {
    const val A1_MINI = "N1"
    private const val KEY = "devModelNames"
    private val listPath = Regex("^/(?:[a-z]{2}(?:-[a-z]{2,4})?/)?(?:3d-models(?:/.*)?|search/models)/?$", RegexOption.IGNORE_CASE)

    /** [url] with the A1 mini filter, or null when it isn't a MakerWorld model list or already names a printer. */
    fun add(url: String): String? {
        val (base, query, fragment) = listParts(url) ?: return null
        if (query.any { it.substringBefore('=') == KEY }) return null
        return join(base, query + "$KEY=$A1_MINI", fragment)
    }

    /** [url] without a printer filter, or null when it isn't a MakerWorld model list or has none. */
    fun remove(url: String): String? {
        val (base, query, fragment) = listParts(url) ?: return null
        val rest = query.filterNot { it.substringBefore('=') == KEY }
        return if (rest.size == query.size) null else join(base, rest, fragment)
    }

    private fun listParts(url: String): Triple<String, List<String>, String>? {
        val u = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val host = u.host?.lowercase() ?: return null
        if (u.scheme?.lowercase() != "https" || host != "makerworld.com" && host != "www.makerworld.com") return null
        if (!listPath.matches(u.rawPath.orEmpty())) return null
        return Triple("https://$host${u.rawPath}", u.rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }, u.rawFragment.orEmpty())
    }

    private fun join(base: String, query: List<String>, fragment: String) =
        base + (if (query.isEmpty()) "" else "?" + query.joinToString("&")) + (if (fragment.isEmpty()) "" else "#$fragment")
}