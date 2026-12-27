package app.mystery0.nodeflow.core.designsystem.component

import android.text.SpannableStringBuilder
import android.text.method.LinkMovementMethod
import android.text.style.URLSpan
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.text.HtmlCompat
import app.mystery0.nodeflow.core.link.ImageHostMatcher
import app.mystery0.nodeflow.core.model.containsBase64
import app.mystery0.nodeflow.core.parser.RichContentParser
import app.mystery0.nodeflow.core.parser.linkifyContentLinks
import app.mystery0.nodeflow.core.parser.recognizeContentText
import app.mystery0.nodeflow.core.parser.ContentTextKind
import app.mystery0.nodeflow.core.parser.safeContentUrl
import app.mystery0.nodeflow.core.parser.imageDimension
import coil3.compose.AsyncImagePainter
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import coil3.request.ImageRequest
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import kotlin.math.min

internal val LocalReplyHtmlCache = staticCompositionLocalOf<ReplyHtmlCache?> { null }

internal class ReplyHtmlCache(val capacity: Int = 256) {
    init {
        require(capacity > 0)
    }

    private data class Key(val html: String, val hosts: Set<String>, val contentKey: String?)

    private val entries = LinkedHashMap<Key, Lazy<ReplyHtmlPresentation>>(16, 0.75f, true)

    fun get(html: String, customImageHosts: Set<String>, contentKey: String?): ReplyHtmlPresentation {
        val key = Key(html, customImageHosts, contentKey)
        // 同一条回复只解析一次。解析在锁外执行，预热其他楼层时不阻塞可见项读取。
        val entry = synchronized(entries) {
            entries.getOrPut(key) {
                if (entries.size >= capacity) entries.remove(entries.keys.first())
                lazy { parseReplyHtml(html, customImageHosts, contentKey) }
            }
        }
        return entry.value
    }
}

private fun parseReplyHtml(html: String, customImageHosts: Set<String>, contentKey: String?): ReplyHtmlPresentation {
    val document = Jsoup.parseBodyFragment(html, V2EX_BASE_URL)
    val hasCandidate = contentKey != null && document.body().getAllElements().any { element ->
        element.textNodes().any { node -> recognizeContentText(node.wholeText).any { it.kind == ContentTextKind.Base64 } }
    }
    val imageSpecs = extractHtmlImageSpecs(document, customImageHosts)
    if (hasCandidate) {
        val rich = RichContentParser.parseDocument(
            document, html, customImageHosts, contentKey.orEmpty(),
            imageOverrides = imageSpecs.associate { it.url to it.compact },
        )
        if (rich.containsBase64()) return ReplyHtmlPresentation("", emptyList(), rich)
    }
    document.linkifyContentLinks()
    return ReplyHtmlPresentation(htmlWithoutImages(document), imageSpecs, null)
}

private class RenderedHtmlState(val contentHtml: String, var onUrlClick: (String) -> Boolean)

@Composable
fun HtmlText(
    html: String,
    modifier: Modifier = Modifier,
    contentKey: String? = null,
    onUrlClick: (String) -> Boolean = { false },
    onImageClick: (String) -> Unit = {},
) {
    val bodyStyle = MaterialTheme.typography.bodyLarge
    val lineHeightPx = with(LocalDensity.current) { bodyStyle.lineHeight.roundToPx() }
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val linkColor = MaterialTheme.colorScheme.primary.toArgb()
    val customImageHosts = LocalCustomImageHosts.current
    val cache = LocalReplyHtmlCache.current
    val presentation = remember(cache, html, customImageHosts, contentKey) {
        cache?.get(html, customImageHosts, contentKey) ?: parseReplyHtml(html, customImageHosts, contentKey)
    }
    val contentHtml = presentation.html
    val images = presentation.images
    val richDocument = presentation.richDocument
    Column(modifier = modifier) {
        if (richDocument != null) {
            RichContent(
                richDocument,
                onUrlClick = onUrlClick,
                onImageClick = onImageClick,
                imageSizeCache = LocalRichContentImageSizeCache.current ?: rememberRichContentImageSizeCache(richDocument),
            )
        } else AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { context ->
                TextView(context).apply {
                    movementMethod = LinkMovementMethod.getInstance()
                    typeface = android.graphics.Typeface.DEFAULT
                }
            },
            onReset = { view ->
                view.text = null
                view.tag = null
            },
            update = { view ->
                view.setTextSize(TypedValue.COMPLEX_UNIT_SP, bodyStyle.fontSize.value)
                // 按主题目标行高设置基线距离，避免对字体自带的行距重复放大。
                view.setLineHeight(lineHeightPx)
                view.setTextColor(textColor)
                view.setLinkTextColor(linkColor)
                val rendered = view.tag as? RenderedHtmlState
                if (rendered != null && rendered.contentHtml == contentHtml) {
                    rendered.onUrlClick = onUrlClick
                } else {
                    val state = RenderedHtmlState(contentHtml, onUrlClick)
                    val spanned = HtmlCompat.fromHtml(contentHtml, HtmlCompat.FROM_HTML_MODE_COMPACT)
                    view.text = spanned.withUrlClickHandler { state.onUrlClick(it) }
                    view.tag = state
                }
            },
        )
        images.forEach { image ->
            Spacer(Modifier.height(12.dp))
            HtmlImage(
                image = image,
                onImageClick = onImageClick,
            )
        }
    }
}

@Composable
private fun HtmlImage(
    image: HtmlImageSpec,
    modifier: Modifier = Modifier,
    onImageClick: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val cache = LocalRichContentImageSizeCache.current
    var decodedSize by remember(cache, image.url) {
        mutableStateOf(cache?.sizePx(image.url))
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val layoutSize = image.layoutSize(decodedSize, maxWidth.value, LocalDensity.current.density)
        val zoomable = !image.compact
        // 解码上限取自容器，避免 16:9 占位高度限制竖图采样，或重挂时再次缩小。
        val requestSize = with(LocalDensity.current) {
            val bounds = htmlImageBounds(maxWidth.value, image.compact)
            IntSize(bounds.widthDp.dp.roundToPx(), bounds.heightDp.dp.roundToPx())
        }
        val request = remember(context, image.url, requestSize) {
            ImageRequest.Builder(context)
                .data(image.url)
                .size(requestSize.width, requestSize.height)
                .build()
        }
        SubcomposeAsyncImage(
            model = request,
            contentDescription = image.alt,
            modifier = Modifier
                .width(layoutSize.widthDp.dp)
                .height(layoutSize.heightDp.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Fit,
        ) {
            val state by painter.state.collectAsState()
            val loaded = (state as? AsyncImagePainter.State.Success)?.result?.image
            if (loaded != null && loaded.width > 0 && loaded.height > 0) {
                LaunchedEffect(cache, image.url, loaded) {
                    decodedSize = IntSize(loaded.width, loaded.height)
                    cache?.put(image.url, loaded.width, loaded.height)
                }
            }
            when (state) {
                is AsyncImagePainter.State.Loading ->
                    ContentImageLoadingPlaceholder(modifier = Modifier.matchParentSize())
                is AsyncImagePainter.State.Error ->
                    ContentImageErrorPlaceholder(
                        onRetry = { painter.restart() },
                        modifier = Modifier.matchParentSize(),
                    )
                else -> SubcomposeAsyncImageContent(
                    modifier = if (zoomable) {
                        Modifier.clickable { onImageClick(image.url) }
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}

private fun CharSequence.withUrlClickHandler(onUrlClick: (String) -> Boolean): CharSequence {
    val spannable = SpannableStringBuilder(this)
    spannable.getSpans(0, spannable.length, URLSpan::class.java).forEach { span ->
        val start = spannable.getSpanStart(span)
        val end = spannable.getSpanEnd(span)
        val flags = spannable.getSpanFlags(span)
        spannable.removeSpan(span)
        val safe = safeContentUrl(span.url) ?: return@forEach
        spannable.setSpan(
            object : URLSpan(safe) {
                override fun onClick(widget: View) {
                    if (!onUrlClick(url)) {
                        runCatching { super.onClick(widget) }
                    }
                }
            },
            start,
            end,
            flags,
        )
    }
    return spannable
}

internal data class ReplyHtmlPresentation(
    val html: String,
    val images: List<HtmlImageSpec>,
    val richDocument: app.mystery0.nodeflow.core.model.RichContentDocument?,
)

internal data class HtmlImageSpec(
    val url: String,
    val alt: String?,
    val cssWidth: Int?,
    val cssHeight: Int?,
    val compact: Boolean,
) {
    fun layoutSize(decodedPx: IntSize?, maxWidthDp: Float, density: Float): HtmlImageLayoutSize {
        // HTML 属性是 CSS 像素，按 dp 预占空间。只有解码尺寸是物理像素。
        return if (decodedPx != null) {
            calculateHtmlImageLayoutSize(decodedPx.width, decodedPx.height, maxWidthDp, compact, density)
        } else {
            calculateHtmlImageLayoutSize(cssWidth, cssHeight, maxWidthDp, compact)
        }
    }
}

internal data class HtmlImageLayoutSize(
    val widthDp: Float,
    val heightDp: Float,
)

internal fun htmlWithoutImages(html: String): String {
    return htmlWithoutImages(Jsoup.parseBodyFragment(html, V2EX_BASE_URL))
}

private fun htmlWithoutImages(document: org.jsoup.nodes.Document): String {
    document.select("img").forEach { image ->
        val parent = image.parent()
        if (parent != null && parent.tagName().equals("a", ignoreCase = true) && parent.text().isBlank()) {
            parent.remove()
        } else {
            image.remove()
        }
    }
    document.select("p").forEach { paragraph ->
        if (paragraph.text().isBlank() && paragraph.children().isEmpty()) {
            paragraph.remove()
        }
    }
    return document.body().html()
}

internal fun extractHtmlImageSpecs(
    html: String,
    customImageHosts: Collection<String> = emptySet(),
): List<HtmlImageSpec> {
    return extractHtmlImageSpecs(Jsoup.parseBodyFragment(html, V2EX_BASE_URL), customImageHosts)
}

private fun extractHtmlImageSpecs(document: org.jsoup.nodes.Document, customImageHosts: Collection<String>): List<HtmlImageSpec> {
    val imageSpecs = document.select("img[src]").mapNotNull { image ->
        val url = image.absUrl("src").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val width = image.imageDimension("width")
        val height = image.imageDimension("height")
        val compactByImage = image.isCompactImage(width, height)
        val compactByPlacement = image.isInlineImage() && !image.isExplicitContentImage()
        HtmlImageSpec(
            url = url,
            alt = image.attr("alt").takeIf { it.isNotBlank() },
            cssWidth = width,
            cssHeight = height,
            compact = compactByImage || compactByPlacement,
        )
    }
    val linkedImages = document.select("a[href]")
        .filter { link -> link.select("img[src]").isEmpty() }
        .mapNotNull { link ->
            val url = link.absUrl("href")
                .takeIf { it.isImageUrl() || ImageHostMatcher.shouldLoadAsImage(it, customImageHosts) }
                ?: return@mapNotNull null
            HtmlImageSpec(
                url = url,
                alt = link.text().takeIf { it.isNotBlank() },
                cssWidth = null,
                cssHeight = null,
                compact = false,
            )
        }
    return (imageSpecs + linkedImages).distinctBy { it.url }
}

private fun htmlImageBounds(maxWidthDp: Float, compact: Boolean) = HtmlImageLayoutSize(
    widthDp = (if (compact) min(maxWidthDp, CompactImageMaxDp) else maxWidthDp).coerceAtLeast(1f),
    heightDp = if (compact) CompactImageMaxDp else ContentImageMaxHeightDp,
)

internal fun calculateHtmlImageLayoutSize(
    sourceWidthPx: Int?,
    sourceHeightPx: Int?,
    maxWidthDp: Float,
    compact: Boolean,
    density: Float = 1f,
): HtmlImageLayoutSize {
    val sourceWidth = sourceWidthPx?.takeIf { it > 0 }?.div(density)
    val sourceHeight = sourceHeightPx?.takeIf { it > 0 }?.div(density)
    val ratio = if (sourceWidth != null && sourceHeight != null) {
        sourceWidth / sourceHeight
    } else {
        DefaultImageAspectRatio
    }
    val (maxWidth, maxHeight) = htmlImageBounds(maxWidthDp, compact)
    var width = min(sourceWidth ?: maxWidth, maxWidth)
    var height = width / ratio
    if (height > maxHeight) {
        height = maxHeight
        width = height * ratio
    }
    return HtmlImageLayoutSize(
        widthDp = width.coerceAtLeast(1f),
        heightDp = height.coerceAtLeast(1f),
    )
}


private fun Element.isInlineImage(): Boolean {
    val root = imageInlineRoot()
    return root.hasInlineTextSibling(previous = true) || root.hasInlineTextSibling(previous = false)
}

private fun Element.isExplicitContentImage(): Boolean =
    classNames().any { className ->
        className.equals(V2EX_EMBEDDED_IMAGE_CLASS, ignoreCase = true)
    }

private fun Element.isCompactImage(width: Int?, height: Int?): Boolean {
    val className = className().lowercase()
    val alt = attr("alt")
    val compactByClass = COMPACT_IMAGE_CLASS_HINTS.any { hint -> className.contains(hint) }
    val compactBySize = width != null && height != null && width <= CompactSourceMaxPx && height <= CompactSourceMaxPx
    val compactByAlt = alt.codePointCount(0, alt.length) in 1..2 && alt.any { !it.isLetterOrDigit() }
    return compactByClass || compactBySize || compactByAlt
}

private fun String.isImageUrl(): Boolean =
    IMAGE_URL_SUFFIXES.any { suffix -> substringBefore('?').lowercase().endsWith(suffix) }

private fun Element.imageInlineRoot(): Node {
    val parent = parent()
    return if (parent != null && parent.tagName().equals("a", ignoreCase = true)) {
        parent
    } else {
        this
    }
}

private fun Node.hasInlineTextSibling(previous: Boolean): Boolean {
    var sibling = if (previous) previousSibling() else nextSibling()
    while (sibling != null) {
        if (sibling.isLineBreakOrBlockElement()) return false
        if (sibling.hasVisibleText()) return true
        sibling = if (previous) sibling.previousSibling() else sibling.nextSibling()
    }
    return false
}

private fun Node.hasVisibleText(): Boolean = when (this) {
    is TextNode -> text().trim().isNotEmpty()
    is Element -> text().trim().isNotEmpty()
    else -> false
}

private fun Node.isLineBreakOrBlockElement(): Boolean =
    this is Element && (tagName().equals("br", ignoreCase = true) || tagName() in BLOCK_TAGS)

private const val V2EX_BASE_URL = "https://www.v2ex.com"
private const val CompactImageMaxDp = 56f
private const val ContentImageMaxHeightDp = 360f
private const val CompactSourceMaxPx = 96
private const val DefaultImageAspectRatio = 16f / 9f
private const val V2EX_EMBEDDED_IMAGE_CLASS = "embedded_image"
private val BLOCK_TAGS = setOf("p", "div", "li", "td", "blockquote")
private val COMPACT_IMAGE_CLASS_HINTS = listOf("emoji", "emoticon", "smilie", "smiley")
private val IMAGE_URL_SUFFIXES = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif")
