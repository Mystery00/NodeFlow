package app.mystery0.nodeflow.feature.topicdetail

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReplyClipboardTextTest {
    @Test
    fun keepsLineBreaksAndLinkLabelWithoutMarkup() {
        val html = """  <p>第一行<br>第二行</p><p><a href="/t/1">A &amp; B</a> &lt;3</p>  """
        assertThat(extractPlainReplyText(html)).isEqualTo("第一行\n第二行\nA & B <3")
    }

    @Test
    fun nestedBlocksAndListItemsUseSingleLineBoundaries() {
        val html = """
            开头<div>段落<p>第一行</p><p>第二行</p></div>
            <ul><li>选项 <b>A</b></li><li>选项 B</li></ul>结尾
        """.trimIndent()
        assertThat(extractPlainReplyText(html)).isEqualTo("开头\n段落\n第一行\n第二行\n选项 A\n选项 B\n结尾")
    }

    @Test
    fun normalizesNonBreakingSpacesAndPreservesExplicitBlankLines() {
        val html = "&nbsp;甲&nbsp;<a href='/member/user'>乙</a>\u00A0丙<br><br>丁&#160;"
        assertThat(extractPlainReplyText(html)).isEqualTo("甲 乙 丙\n\n丁")
    }

    @Test
    fun whitespaceAndEmptyMarkupProduceNoClipboardText() {
        assertThat(extractPlainReplyText("  <br> &nbsp; <br>  ")).isEmpty()
    }
}
