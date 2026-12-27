package app.mystery0.nodeflow.core.designsystem.component

import androidx.compose.ui.unit.IntSize
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HtmlTextTest {
    @Test
    fun decodedPixelsUseScreenDensityBeforeClamping() {
        for (density in listOf(1f, 2.625f, 3f)) {
            val size = calculateHtmlImageLayoutSize(300, 150, 360f, compact = false, density = density)
            assertThat(size.widthDp).isWithin(0.001f).of(300f / density)
            assertThat(size.heightDp).isWithin(0.001f).of(150f / density)
        }
        val wide = calculateHtmlImageLayoutSize(2400, 600, 320f, compact = false, density = 3f)
        assertThat(wide).isEqualTo(HtmlImageLayoutSize(320f, 80f))
        val tall = calculateHtmlImageLayoutSize(600, 2400, 320f, compact = false, density = 3f)
        assertThat(tall).isEqualTo(HtmlImageLayoutSize(90f, 360f))
    }

    @Test
    fun declaredCssPixelsAreLogicalUntilDecodedSizeIsKnown() {
        val image = extractHtmlImageSpecs("""<img src="/a.jpg" width="300" height="200">""").single()
        assertThat(image.layoutSize(null, 360f, 3f)).isEqualTo(HtmlImageLayoutSize(300f, 200f))
        assertThat(image.layoutSize(IntSize(300, 150), 360f, 3f)).isEqualTo(HtmlImageLayoutSize(100f, 50f))
    }

    @Test
    fun replyCacheReusesOnlyMatchingHtmlHostsAndContentKey() {
        val cache = ReplyHtmlCache()
        val html = """<a href="https://img.example.com/abc">链接</a>"""
        val first = cache.get(html, emptySet(), "reply:1:1")
        assertThat(first.images).isEmpty()
        assertThat(cache.get(html, emptySet(), "reply:1:1")).isSameInstanceAs(first)
        assertThat(cache.get(html, setOf("example.com"), "reply:1:1").images.single().url)
            .isEqualTo("https://img.example.com/abc")
        assertThat(cache.get(html, emptySet(), "reply:1:2")).isNotSameInstanceAs(first)
        assertThat(cache.get("已编辑", emptySet(), "reply:1:1").html).isEqualTo("已编辑")
    }

    @Test
    fun replyCacheEvictsLeastRecentlyUsedEntry() {
        val cache = ReplyHtmlCache(capacity = 2)
        fun read(key: String) = cache.get("内容", emptySet(), key)
        val first = read("1")
        val second = read("2")
        assertThat(read("1")).isSameInstanceAs(first)
        read("3")
        assertThat(read("1")).isSameInstanceAs(first)
        assertThat(read("2")).isNotSameInstanceAs(second)
    }

    @Test
    fun htmlWithoutImages_removesImageTagsAndEmptyImageLinks() {
        val html = """文字<a href="https://i.imgur.com/a.png"><img src="https://i.imgur.com/a.png" /></a>结束"""

        val cleaned = htmlWithoutImages(html)

        assertThat(cleaned).doesNotContain("<img")
        assertThat(cleaned).doesNotContain("https://i.imgur.com/a.png")
        assertThat(cleaned).contains("文字")
        assertThat(cleaned).contains("结束")
    }

    @Test
    fun extractHtmlImageSpecs_marksUnknownInlineImageAsCompact() {
        val html = """
            问了我 3W<a href="https://i.imgur.com/N9E3iZ2.png">
                <img src="https://i.imgur.com/N9E3iZ2.png" rel="noreferrer">
            </a>。这标准还没上实木
        """.trimIndent()

        val images = extractHtmlImageSpecs(html)

        assertThat(images).hasSize(1)
        assertThat(images.single().url).isEqualTo("https://i.imgur.com/N9E3iZ2.png")
        assertThat(images.single().compact).isTrue()
    }

    @Test
    fun extractHtmlImageSpecs_keepsEmbeddedImageAfterReplyTextAsContentImage() {
        val html = """
            @<a href="/member/qbqbqbqb">qbqbqbqb</a> #8 因为他们认为 DNS 泄露不是问题
            <a href="https://i.imgur.com/HhIXhII.png" rel="nofollow noopener">
                <img src="https://i.imgur.com/HhIXhII.png" class="embedded_image" rel="noreferrer">
            </a>
        """.trimIndent()

        val images = extractHtmlImageSpecs(html)

        assertThat(images).hasSize(1)
        assertThat(images.single().url).isEqualTo("https://i.imgur.com/HhIXhII.png")
        assertThat(images.single().compact).isFalse()
    }

    @Test
    fun extractHtmlImageSpecs_keepsImageAfterLineBreakAsContentImage() {
        val html = """
            content before image<br>
            <a href="https://i.imgur.com/content.png">
                <img src="https://i.imgur.com/content.png" class="embedded_image" rel="noreferrer">
            </a>
        """.trimIndent()

        val images = extractHtmlImageSpecs(html)

        assertThat(images).hasSize(1)
        assertThat(images.single().compact).isFalse()
    }

    @Test
    fun calculateHtmlImageLayoutSize_capsCompactImages() {
        val size = calculateHtmlImageLayoutSize(
            sourceWidthPx = 640,
            sourceHeightPx = 640,
            maxWidthDp = 360f,
            compact = true,
        )

        assertThat(size.widthDp).isEqualTo(56f)
        assertThat(size.heightDp).isEqualTo(56f)
    }

    @Test
    fun calculateHtmlImageLayoutSize_preservesLargeImageAspectRatio() {
        val size = calculateHtmlImageLayoutSize(
            sourceWidthPx = 1200,
            sourceHeightPx = 800,
            maxWidthDp = 360f,
            compact = false,
        )

        assertThat(size.widthDp).isEqualTo(360f)
        assertThat(size.heightDp).isEqualTo(240f)
    }

    @Test
    fun extractHtmlImageSpecs_treatsCustomHostAnchorAsImage() {
        val html = """<a href="https://img.example.com/abc">https://img.example.com/abc</a>"""

        val specs = extractHtmlImageSpecs(html, customImageHosts = setOf("example.com"))

        assertThat(specs).hasSize(1)
        assertThat(specs[0].url).isEqualTo("https://img.example.com/abc")
        assertThat(specs[0].compact).isFalse()
    }

    @Test
    fun extractHtmlImageSpecs_ignoresAnchorNotMatchingCustomHosts() {
        val html = """<a href="https://other.com/abc">link</a>"""

        assertThat(extractHtmlImageSpecs(html, customImageHosts = setOf("example.com"))).isEmpty()
    }

    @Test
    fun extractHtmlImageSpecs_withoutCustomHostsKeepsLegacyBehavior() {
        val html = """<a href="https://other.com/pic.png">pic</a>"""

        val specs = extractHtmlImageSpecs(html)

        assertThat(specs).hasSize(1)
        assertThat(specs[0].url).isEqualTo("https://other.com/pic.png")
    }
}
