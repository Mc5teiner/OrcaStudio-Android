package app.orcaandroid.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/**
 * Notify-only check for a newer release of the upstream app (BaIanced/OrcaStudio-Android), the "normal" app this
 * build is based on. It never downloads or installs anything (that was removed on purpose for this private fork);
 * it only shows a dismissible hint with the release's changelog, so the owner can read it and ask for a rebuild.
 * "Newer" = a non-draft release published after this build was made (BuildConfig.BUILD_TIME_MS, stamped by Gradle).
 */
object UpstreamUpdate {
    // Releases of the upstream project, newest first; the /latest endpoint is skipped because upstream marks its
    // builds as pre-releases, which that endpoint hides.
    private const val API = "https://api.github.com/repos/BaIanced/OrcaStudio-Android/releases?per_page=10"
    private const val RELEASES_PAGE = "https://github.com/BaIanced/OrcaStudio-Android/releases"

    data class Release(val tag: String, val url: String, val notes: String, val publishedMs: Long)

    /** The newest upstream release when it is newer than this build, else null. Blocking; call off the main thread. */
    fun latestIfNewer(): Release? = runCatching {
        val u = URL(API)
        if (u.protocol != "https" || u.host != "api.github.com") return null
        val c = (u.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000; readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "OrcaStudio-Android")
        }
        try {
            if (c.responseCode != 200) return null
            val body = c.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            var best: Release? = null
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optBoolean("draft")) continue
                val tag = o.optString("tag_name").ifEmpty { continue }
                val published = o.optString("published_at").ifEmpty { continue }
                val ms = runCatching { Instant.parse(published).toEpochMilli() }.getOrNull() ?: continue
                if (best == null || ms > best!!.publishedMs)
                    best = Release(tag, o.optString("html_url").ifEmpty { RELEASES_PAGE }, o.optString("body"), ms)
            }
            best?.takeIf { it.publishedMs > BuildConfig.BUILD_TIME_MS }
        } finally { c.disconnect() }
    }.getOrNull()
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

    if (showNotes) AlertDialog(
        onDismissRequest = { showNotes = false },
        title = { Text(stringResource(R.string.upstream_update_notes_title, rel.tag)) },
        text = {
            val notes = rel.notes.ifBlank { stringResource(R.string.upstream_update_no_notes) }
            Text(notes, Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall)
        },
        confirmButton = { TextButton(onClick = { showNotes = false; openPage() }) { Text(stringResource(R.string.upstream_open_page)) } },
        dismissButton = { TextButton(onClick = { showNotes = false }) { Text(stringResource(R.string.upstream_close)) } }
    )
}

private const val KEY_DISMISSED = "dismissed_upstream_tag"