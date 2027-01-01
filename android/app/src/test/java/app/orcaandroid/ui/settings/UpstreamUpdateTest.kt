package app.orcaandroid.ui.settings

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpstreamUpdateTest {
    private fun rel(tag: String, draft: Boolean = false) = JSONObject().put("tag_name", tag).put("draft", draft).put("body", "notes $tag")
    private fun commit(message: String) = JSONObject().put("commit", JSONObject().put("message", message))

    @Test fun picksTheHighestRunAboveTheBase() {
        val list = JSONArray(listOf(rel("android-v0.2.0-r739"), rel("android-v0.3.0-r751"), rel("android-v0.2.0-r1000", draft = true), rel("nightly")))
        assertEquals("android-v0.3.0-r751", UpstreamUpdate.newest(list, "android-v0.2.0-r742")?.tag)
        assertNull(UpstreamUpdate.newest(list, "android-v0.3.0-r751"))
    }

    @Test fun theBuiltInBaseHasARunNumber() = assertNotNull(UpstreamUpdate.run(app.orcaandroid.BuildConfig.UPSTREAM_TAG))

    @Test fun listsChangesNewestFirstWithoutMergesAndDocs() {
        val commits = JSONArray(listOf(commit("first fix\n\nlong text"), commit("docs: a note"), commit("Docs: another"), commit("Merge pull request #1"), commit("second fix")))
        assertEquals("• second fix\n• first fix", UpstreamUpdate.changes(JSONObject().put("commits", commits)))
        assertEquals("", UpstreamUpdate.changes(JSONObject()))
    }
}
