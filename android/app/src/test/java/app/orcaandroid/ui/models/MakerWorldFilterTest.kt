package app.orcaandroid.ui.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MakerWorldFilterTest {
    private val f = MakerWorldFilter

    @Test fun addsToLists() {
        assertEquals("https://makerworld.com/en/3d-models?devModelNames=N1", f.add("https://makerworld.com/en/3d-models"))
        assertEquals("https://makerworld.com/de/search/models?keyword=box&devModelNames=N1", f.add("https://makerworld.com/de/search/models?keyword=box"))
        assertEquals("https://makerworld.com/en/3d-models/100-art?a=1&devModelNames=N1", f.add("https://makerworld.com/en/3d-models/100-art?a=1"))
    }

    @Test fun keepsEncodedKeywords() =
        assertEquals("https://makerworld.com/en/search/models?keyword=box%20mit%20deckel&devModelNames=N1", f.add("https://makerworld.com/en/search/models?keyword=box%20mit%20deckel"))

    @Test fun neverAddsTwice() {
        assertNull(f.add(f.add("https://makerworld.com/en/3d-models")!!))
        assertNull("a printer picked on the site stays", f.add("https://makerworld.com/en/3d-models?devModelNames=X9"))
    }

    @Test fun leavesOtherPagesAlone() {
        for (u in listOf("https://makerworld.com/en", "https://makerworld.com/en/models/123", "https://makerworld.com/en/search/users?keyword=a",
            "https://evil.example/en/3d-models", "https://makerworld.com.evil.example/en/3d-models", "http://makerworld.com/en/3d-models", "not a url")) {
            assertNull(u, f.add(u)); assertNull(u, f.remove(u))
        }
    }

    @Test fun removes() {
        assertEquals("https://makerworld.com/en/3d-models", f.remove("https://makerworld.com/en/3d-models?devModelNames=N1"))
        assertEquals("https://makerworld.com/en/search/models?keyword=a&orderBy=b", f.remove("https://makerworld.com/en/search/models?keyword=a&devModelNames=N1&orderBy=b"))
        assertNull(f.remove("https://makerworld.com/en/3d-models"))
    }
}