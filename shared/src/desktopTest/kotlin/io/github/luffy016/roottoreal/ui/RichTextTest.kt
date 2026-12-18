package io.github.luffy016.roottoreal.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import kotlin.test.Test
import kotlin.test.assertEquals

class RichTextTest {
    @Test fun markdownSubset() {
        val t = richText("Watch **Burp basics** first\n- open `proxy`\n- read [docs](https://portswigger.net/burp)", Color.Red)
        assertEquals("Watch Burp basics first\n• open proxy\n• read docs", t.text)
        val links = t.getLinkAnnotations(0, t.length)
        assertEquals(1, links.size)
        assertEquals("https://portswigger.net/burp", (links[0].item as LinkAnnotation.Url).url)
    }

    @Test fun onlyWebLinksAreTappable() {
        val t = richText("[evil](javascript:alert(1)) and plain", Color.Red)
        assertEquals(0, t.getLinkAnnotations(0, t.length).size)    // stays as written text
    }
}
