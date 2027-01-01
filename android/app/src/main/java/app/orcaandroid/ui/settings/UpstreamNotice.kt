package app.orcaandroid.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.orcaandroid.BuildConfig
import app.orcaandroid.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Notify-only check for a newer release of the upstream app (BaIanced/OrcaStudio-Android), the "normal" app this
 * build is based on. It never downloads or installs anything (that was removed on purpose for this private fork);
 * it only shows a dismissible hint with the release's changelog, so the owner can read it and ask for a rebuild.
 * "Newer" = a non-draft release whose run number (android-v0.2.0-r742) is above the one this build is based on
 * (BuildConfig.UPSTREAM_TAG). Upstream's release notes name no changes, so the changelog is the list of commits between
 * the two releases, without merges and documentation.
 */
object UpstreamUpdate {
    // Releases of the upstream project, newest first; the /latest endpoint is skipped because upstream marks its
    // builds as pre-releases, which that endpoint hides.
    private const val API = "https://api.github.com/repos/BaIanced/OrcaStudio-Android/releases?per_page=10"
    private const val RELEASES_PAGE = "https://github.com/BaIanced/OrcaStudio-Android/releases"

    private const val COMPARE = "https://api.github.com/repos/BaIanced/OrcaStudio-Android/compare/"
    private val runNumber = Regex("-r(\\d+)$")

    data class Release(val tag: String, val url: String, val notes: String)

    /** The newest upstream release when it is newer than this build, else null. Blocking; call off the main thread. */
    fun latestIfNewer(): Release? = runCatching { get(API)?.let { newest(JSONArray(it), BuildConfig.UPSTREAM_TAG) } }.getOrNull()

    /** What changed between this build's upstream release and [rel], else the release's own notes. Blocking. */
    fun changelog(rel: Release): String =
        runCatching { get("$COMPARE${BuildConfig.UPSTREAM_TAG}...${rel.tag}")?.let { changes(JSONObject(it)) } }.getOrNull()
            .orEmpty().ifEmpty { rel.notes }

    internal fun run(tag: String): Int? = runNumber.find(tag)?.groupValues?.get(1)?.toIntOrNull()

    /** The release with the highest run number in [releases] when that is above [base]'s, else null. */
    internal fun newest(releases: JSONArray, base: String): Release? {
        val own = run(base) ?: return null
        return (0 until releases.length()).map(releases::getJSONObject)
            .filter { !it.optBoolean("draft") && (run(it.optString("tag_name")) ?: 0) > own }
            .maxByOrNull { run(it.optString("tag_name")) ?: 0 }
            ?.let { Release(it.optString("tag_name"), it.optString("html_url").ifEmpty { RELEASES_PAGE }, it.optString("body")) }
    }

    /** The commit titles of a GitHub comparison as a list, newest first, without merges and documentation. */
    internal fun changes(compare: JSONObject): String {
        val commits = compare.optJSONArray("commits") ?: return ""
        return (commits.length() - 1 downTo 0)
            .map { commits.getJSONObject(it).getJSONObject("commit").optString("message").substringBefore('\n').trim() }
            .filter { it.isNotEmpty() && !it.startsWith("Merge ") && !it.startsWith("docs:", ignoreCase = true) }
            .joinToString("\n") { "• $it" }
    }

    private fun get(url: String): String? {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000; readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "OrcaStudio-Android")
        }
        return try {
            if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
        } finally { c.disconnect() }
    }
}

/**
 * A small dismissible card (composed once over the app, where the old self-updater's card sat) that appears when the
 * upstream app has a newer release. Tapping it opens a dialog with that release's changelog, from which the owner can
 * open the full release page; Dismiss hides it until a newer one appears. It never installs anything.
 */
@Composable
fun UpstreamUpdateCard() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("updates", Context.MODE_PRIVATE) }
    var release by remember { mutableStateOf<UpstreamUpdate.Release?>(null) }
    var dismissedTag by remember { mutableStateOf(prefs.getString(KEY_DISMISSED, "")) }
    var showNotes by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { release = withContext(Dispatchers.IO) { UpstreamUpdate.latestIfNewer() } }
    val rel = release ?: return
    if (rel.tag == dismissedTag) return

    fun openPage() = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rel.url))) }

    Card(onClick = { showNotes = true }, modifier = Modifier.padding(12.dp)) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.upstream_update_available, rel.tag), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { prefs.edit().putString(KEY_DISMISSED, rel.tag).apply(); dismissedTag = rel.tag }) {
                Text(stringResource(R.string.update_dismiss))
            }
        }
    }

    var changes by remember(rel.tag) { mutableStateOf<String?>(null) }
    if (showNotes) LaunchedEffect(rel.tag) { if (changes == null) changes = withContext(Dispatchers.IO) { UpstreamUpdate.changelog(rel) } }
    if (showNotes) AlertDialog(
        onDismissRequest = { showNotes = false },
        title = { Text(stringResource(R.string.upstream_update_notes_title, rel.tag)) },
        text = {
            val notes = when (val c = changes) {
                null -> stringResource(R.string.upstream_update_loading)
                else -> c.ifBlank { stringResource(R.string.upstream_update_no_notes) }
            }
            SelectionContainer(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                Text(notes, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { showNotes = false; openPage() }) { Text(stringResource(R.string.upstream_open_page)) } },
        dismissButton = { TextButton(onClick = { showNotes = false }) { Text(stringResource(R.string.upstream_close)) } }
    )
}

private const val KEY_DISMISSED = "dismissed_upstream_tag"
