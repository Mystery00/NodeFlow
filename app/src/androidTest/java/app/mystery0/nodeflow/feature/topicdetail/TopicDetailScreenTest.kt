package app.mystery0.nodeflow.feature.topicdetail

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowTheme
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.Node
import app.mystery0.nodeflow.core.model.Reply
import app.mystery0.nodeflow.core.model.ReplyReference
import app.mystery0.nodeflow.core.model.Topic
import app.mystery0.nodeflow.core.model.TopicDetail
import app.mystery0.nodeflow.core.model.User
import app.mystery0.nodeflow.feature.replyeditor.ReplyEditorUiEvent
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Rule
import org.junit.Test

class TopicDetailScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val users = mutableListOf<String>()
    private val nodes = mutableListOf<String>()
    private val editorEvents = mutableListOf<ReplyEditorUiEvent>()

    private fun show(
        thanked: Boolean = false,
        rendered: String = "<p>内容</p>",
        initialReplyFloor: Int? = null,
        replyFloorTarget: Int? = null,
    ) {
        val topic = Topic(1, "主题标题", "/t/1", Node(name = "test", title = "测试节点"), User(username = "owner"))
        val reply = Reply(2, 1, 7, User(username = "reader"), "内容", rendered, isThanked = thanked)
        val replies = if (initialReplyFloor != null || replyFloorTarget != null) {
            (1..80).map { floor ->
                reply.copy(
                    id = floor.toLong(),
                    floor = floor,
                    author = User(username = "reader$floor"),
                    reference = if (floor == 60) ReplyReference(10, 10, User(username = "reader10"), "引用内容") else null,
                )
            }
        } else listOf(reply)
        val detail = TopicDetail(topic, "", "", replies, viewCount = 12, thankOnce = "token")
        rule.setContent {
            NodeFlowTheme(AppSettings()) {
                TopicDetailScreen(
                    state = TopicDetailUiState(isLoading = false, detail = detail, replyFloorTarget = replyFloorTarget),
                    initialReplyFloor = initialReplyFloor,
                    onEvent = {},
                    onBackClick = {},
                    onNodeClick = nodes::add,
                    onUserClick = users::add,
                    onReplyEditorEvent = editorEvents::add,
                )
            }
        }
    }

    @Test
    fun longTagsLeaveFullSummaryVisibleAtNormalAndDoubleFontScale() {
        val scale = mutableFloatStateOf(1f)
        val topic = Topic(1, "主题", "/t/1", Node(name = "dev", title = "开发"), User(username = "alice"), replyCount = 1234)
        val reply = Reply(2, 1, 1, User(username = "bob"), "回复", "回复")
        val detail = TopicDetail(
            topic, "", "", listOf(reply), hotReplyCount = 12,
            tags = listOf("Android", "Jetpack Compose", "Material Design", "Kotlin"),
        )
        rule.setContent {
            NodeFlowTheme(AppSettings()) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.floatValue)) {
                    TopicDetailScreen(
                        state = TopicDetailUiState(isLoading = false, detail = detail, hasMoreReplies = true),
                        onEvent = {}, onBackClick = {}, onNodeClick = {}, onUserClick = {},
                        modifier = Modifier.width(320.dp),
                    )
                }
            }
        }

        val summary = "共 1234 条回复 · 已加载 1 条 · 12 条热门回复"
        for (fontScale in listOf(1f, 2f)) {
            rule.runOnIdle { scale.floatValue = fontScale }
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(summary))
            val results = mutableListOf<TextLayoutResult>()
            val text = rule.onNodeWithText(summary).assertIsDisplayed()
            text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val layout = results.single()
            val bounds = text.fetchSemanticsNode().boundsInRoot
            val details = "字号 $fontScale，排版 ${layout.size}，段落宽度 ${layout.multiParagraph.width}，可见区域 $bounds"
            assertWithMessage(details).that(layout.didOverflowHeight).isFalse()
            assertWithMessage(details).that(bounds.height).isAtLeast(layout.size.height.toFloat())
            // 段落可能占满可用宽度，逐行比较实际文字边界与可见区域。
            repeat(layout.lineCount) { line ->
                assertWithMessage(details).that(layout.isLineEllipsized(line)).isFalse()
                assertWithMessage(details).that(layout.getLineLeft(line)).isAtLeast(0f)
                assertWithMessage(details).that(layout.getLineRight(line)).isAtMost(bounds.width)
            }
            assertThat(layout.getLineEnd(layout.lineCount - 1, visibleEnd = true)).isEqualTo(summary.length)
            rule.onNodeWithText("Android").assertIsDisplayed()
        }
    }

    @Test
    fun notificationJumpKeepsReplyFabVisible() {
        show(initialReplyFloor = 60)
        rule.onNodeWithText("reader60").assertIsDisplayed()
        rule.onNodeWithContentDescription("回复主题").assertIsDisplayed()
        rule.onNodeWithText("引用内容").performClick()
        rule.onNodeWithText("reader10").assertIsDisplayed()
        rule.onNodeWithContentDescription("回复主题").assertIsDisplayed()
    }

    @Test
    fun draggingTowardLaterRepliesHidesFabAndReversingShowsIt() {
        show(initialReplyFloor = 30)
        val list = rule.onNode(hasScrollToIndexAction())
        val fab = rule.onNodeWithContentDescription("回复主题")
        fab.assertIsDisplayed()
        list.performTouchInput { swipeUp(height * 0.7f, height * 0.35f) }
        fab.assertDoesNotExist()
        list.performTouchInput { swipeDown(height * 0.35f, height * 0.7f) }
        fab.assertIsDisplayed()
    }

    @Test
    fun postedReplyJumpKeepsReplyFabVisible() {
        show(replyFloorTarget = 80)
        rule.onNodeWithText("reader80").assertIsDisplayed()
        rule.onNodeWithContentDescription("回复主题").assertIsDisplayed()
    }

    @Test
    fun authorAndReplyIncludeAvatarAndMetadataInSeparateAccessibleTargets() {
        show()
        rule.onNodeWithContentDescription("owner", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("owner").assertHasClickAction().assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithText("12 次点击").assertIsDisplayed()
        rule.onNodeWithText("测试节点").performClick()
        rule.onNodeWithText("reader").assertHasClickAction().assertHeightIsAtLeast(48.dp).performClick()
        rule.runOnIdle {
            assertThat(users).containsExactly("owner", "reader").inOrder()
            assertThat(nodes).containsExactly("test")
        }
    }

    @Test
    fun replyMenuShowsContextAndActionsAndClosesBeforeOpeningEditor() {
        show()
        rule.onNodeWithContentDescription("更多操作").performClick()
        rule.onNodeWithText("#7 · @reader").assertIsDisplayed()
        rule.onNodeWithText("感谢回复者 · 10 铜币").assertIsEnabled()
        rule.onNodeWithText("复制回复内容").assertIsDisplayed().assertHasClickAction()
        rule.onNodeWithText("回复该楼层").assertIsDisplayed().performClick()
        rule.onNodeWithText("#7 · @reader").assertDoesNotExist()
        rule.runOnIdle {
            assertThat(users).isEmpty()
            assertThat(editorEvents.filterIsInstance<ReplyEditorUiEvent.OpenFloorReply>())
                .containsExactly(ReplyEditorUiEvent.OpenFloorReply("reader", 7))
        }
    }

    @Test
    fun copyClosesMenuAndWritesRenderedReplyAsPlainText() {
        show(rendered = """<p>第一行<br>第二行</p><div><a href="/t/1">链接</a>&nbsp;&amp; 正文</div>""")
        val clipboard = requireNotNull(rule.activity.getSystemService(ClipboardManager::class.java))
        // 避免重复运行时上一次复制的结果让断言误通过。
        rule.runOnIdle { clipboard.setPrimaryClip(ClipData.newPlainText("test", "复制前")) }
        rule.onNodeWithContentDescription("更多操作").performClick()
        rule.onNodeWithText("#7 · @reader").assertIsDisplayed()
        rule.onNodeWithText("复制回复内容").assertIsDisplayed().performClick()
        rule.onNodeWithText("#7 · @reader").assertDoesNotExist()
        rule.onNodeWithText("复制回复内容").assertDoesNotExist()
        rule.runOnIdle {
            val clip = requireNotNull(clipboard.primaryClip)
            assertThat(clip.description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)).isTrue()
            assertThat(clip.itemCount).isEqualTo(1)
            assertThat(clip.getItemAt(0).text.toString()).isEqualTo("第一行\n第二行\n链接 & 正文")
        }
    }

    @Test
    fun thankedReplyCannotBeThankedAgain() {
        show(thanked = true)
        rule.onNodeWithContentDescription("更多操作").performClick()
        rule.onNodeWithText("感谢已发送").assertIsNotEnabled()
        rule.onNodeWithText("复制回复内容").assertIsEnabled()
    }
}
