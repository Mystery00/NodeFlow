package app.mystery0.nodeflow.core.designsystem.component

import android.graphics.Bitmap
import android.graphics.drawable.Animatable
import android.util.Base64
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.platform.app.InstrumentationRegistry
import app.mystery0.nodeflow.core.parser.RichContentParser
import coil3.SingletonImageLoader
import coil3.asDrawable
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.io.File

class RichContentInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun replyTracksBodyTypographyWhenOnlyThemeChanges() {
        val body = mutableStateOf(TextStyle(fontSize = 16.sp, lineHeight = 24.sp))
        composeRule.setContent {
            MaterialTheme(typography = Typography(bodyLarge = body.value)) {
                HtmlText("普通回复")
            }
        }
        fun checkTypography() {
            composeRule.waitForIdle()
            onView(withText("普通回复")).check { view, _ ->
                val text = view as TextView
                with(composeRule.density) {
                    assertThat(text.textSize).isWithin(1f).of(body.value.fontSize.toPx())
                    assertThat(text.lineHeight).isEqualTo(body.value.lineHeight.roundToPx())
                }
            }
        }
        checkTypography()
        composeRule.runOnIdle { body.value = TextStyle(fontSize = 20.sp, lineHeight = 32.sp) }
        checkTypography()
    }

    @Test
    fun darkThemeProtectsPlainTextAndPreservesPairedLinkColors() {
        val colors = darkColorScheme(surface = Color.Black, onSurface = Color.White)
        val document = RichContentParser.parse(
            """<span style="color:#333">正文</span><a href="/t/1" style="color:#000;background-color:#fff">链接</a>""",
        )
        composeRule.setContent {
            MaterialTheme(colorScheme = colors) { RichContent(document) }
        }
        val results = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("正文链接").assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val spans = results.single().layoutInput.text.spanStyles
        assertThat(spans.any { it.start == 0 && it.end == 2 && it.item.color == Color.White }).isTrue()
        assertThat(spans.any {
            it.start == 2 && it.end == 4 && it.item.color == Color.Black && it.item.background == Color.White
        }).isTrue()
    }

    @Test
    fun unchangedReplyReusesSpansButDispatchesToLatestHandler() {
        val handlerId = mutableStateOf(1)
        val calls = mutableListOf<Int>()
        composeRule.setContent {
            val id = handlerId.value
            HtmlText(
                html = """<a href="https://example.com/topic">查看引用</a>""",
                onUrlClick = { calls.add(id) },
            )
        }
        lateinit var original: CharSequence
        onView(withText("查看引用")).check { view, _ ->
            original = (view as TextView).text
            view.urls.single().onClick(view)
        }
        composeRule.runOnIdle { handlerId.value = 2 }
        composeRule.waitForIdle()
        onView(withText("查看引用")).check { view, _ ->
            assertThat((view as TextView).text).isSameInstanceAs(original)
            view.urls.single().onClick(view)
        }
        assertThat(calls).containsExactly(1, 2).inOrder()
    }

    @Test
    fun replyImageUsesDecodedPixelsOnFirstLayoutAfterReattach() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("reply-", ".png", context.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(300, 150, Bitmap.Config.ARGB_8888)
            try {
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally {
                bitmap.recycle()
            }
            val html = """<img src="${file.toURI()}" alt="回复配图">"""
            val url = extractHtmlImageSpecs(html).single().url
            val cache = RichContentImageSizeCache()
            val generation = mutableStateOf(0)
            val heights = mutableListOf<Int>()
            composeRule.setContent {
                CompositionLocalProvider(LocalRichContentImageSizeCache provides cache) {
                    key(generation.value) {
                        HtmlText(html, modifier = Modifier.onSizeChanged { heights.add(it.height) })
                    }
                }
            }
            composeRule.waitUntil(5_000) { composeRule.runOnIdle { cache.sizePx(url) != null } }
            val bounds = composeRule.onNodeWithContentDescription("回复配图").fetchSemanticsNode().boundsInRoot
            assertThat(bounds.width).isWithin(1f).of(300f)
            assertThat(bounds.height).isWithin(1f).of(150f)
            val loadedHeight = composeRule.runOnIdle {
                assertThat(cache.sizePx(url)).isEqualTo(IntSize(300, 150))
                val height = heights.last()
                heights.clear()
                generation.value++
                height
            }
            composeRule.runOnIdle {
                // 同步内存命中也必须从第一次测量起就保持真实高度。
                assertThat(heights.first()).isEqualTo(loadedHeight)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun richContent_rendersTableVideoPosterAndIframePlaceholder() {
        val document = RichContentParser.parse(
            """
            <table>
              <caption>参数</caption>
              <tr><th colspan="2">标题</th></tr>
              <tr><td rowspan="2">A</td><td>B</td></tr>
              <tr><td>C</td></tr>
              <tr><td colspan="2"><video><source src="https://media.invalid/nested.mp4"></video></td></tr>
              <tr><td colspan="2"><table><tr><td>内表</td></tr></table></td></tr>
            </table>
            <video><source src="https://example.com/movie.mp4" type="video/mp4"></video>
            <iframe title="外部演示" src="https://example.com/embed/1"></iframe>
            <a href="https://example.com/original"><img class="embedded_image" src="https://example.com/thumb.jpg"></a>
            """.trimIndent(),
        )

        composeRule.setContent {
            MaterialTheme {
                RichContent(document = document, modifier = Modifier.fillMaxWidth())
            }
        }

        composeRule.onNodeWithText("参数").assertIsDisplayed()
        composeRule.onNodeWithText("标题").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("播放视频").assertIsDisplayed()
        composeRule.onNodeWithText("外部演示").assertIsDisplayed()
        composeRule.onNodeWithText("example.com").assertIsDisplayed()
        composeRule.onNode(
            SemanticsMatcher.expectValue(
                SemanticsProperties.CollectionInfo,
                CollectionInfo(rowCount = 5, columnCount = 2),
            ),
        ).assertExists()
        composeRule.onNodeWithText("表格内视频请在浏览器中打开").assertExists()
        composeRule.onNodeWithText("暂不支持嵌套表格").assertExists()
        composeRule.onNodeWithContentDescription("打开图片原链接").assertExists()
    }

    @Test
    fun imageLoader_decodesPngWithOriginalDimensions() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pngFile = File.createTempFile("coil-image-", ".png", context.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(8, 6, Bitmap.Config.ARGB_8888)
            try {
                pngFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally {
                bitmap.recycle()
            }
            val result = SingletonImageLoader.get(context).execute(
                ImageRequest.Builder(context).data(pngFile).build(),
            )
            assertThat(result).isInstanceOf(SuccessResult::class.java)
            val image = (result as SuccessResult).image
            assertThat(image.width).isEqualTo(8)
            assertThat(image.height).isEqualTo(6)
        } finally {
            pngFile.delete()
        }
    }

    @Test
    fun imageLoader_decodesAnimatedGifAsAnimatableDrawable() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val gifFile = File(context.cacheDir, "rich-content-animated.gif")
        gifFile.writeBytes(Base64.decode(ANIMATED_GIF_BASE64, Base64.DEFAULT))

        try {
            val result = SingletonImageLoader.get(context).execute(
                ImageRequest.Builder(context)
                    .data(gifFile)
                    .build(),
            )

            assertThat(result).isInstanceOf(SuccessResult::class.java)
            assertThat((result as SuccessResult).image.asDrawable(context.resources)).isInstanceOf(Animatable::class.java)
        } finally {
            gifFile.delete()
        }
    }

    private companion object {
        const val ANIMATED_GIF_BASE64 =
            "R0lGODlhAgACAIEAAP8AAAAAAAAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQACgAAACwAAAAAAgACAAAIBgABCAQQEAAh+QQBCgABACwAAAAAAgACAIEAAP8AAAAAAAAAAAAIBgABCAQQEAA7"
    }
}
