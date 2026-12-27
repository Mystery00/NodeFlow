package app.mystery0.nodeflow.feature.search

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowTheme
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.SearchQuery
import app.mystery0.nodeflow.core.model.SearchSortMode
import app.mystery0.nodeflow.core.model.SearchTopicHit
import app.mystery0.nodeflow.domain.search.*
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test

class SearchScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val repository = DeviceSearchRepository()
    private val opened = mutableListOf<Long>()

    private fun show() {
        rule.setContent {
            NodeFlowTheme(AppSettings()) {
                val vm = viewModel {
                    SearchViewModel(
                        SearchTopicsPagingUseCase(repository),
                        ObserveSearchHistoryUseCase(repository),
                        RecordSearchQueryUseCase(repository),
                        RemoveSearchQueryUseCase(repository),
                        ClearSearchHistoryUseCase(repository),
                    )
                }
                val state by vm.uiState.collectAsStateWithLifecycle()
                SearchScreen(state, vm::onEvent, {}, opened::add)
            }
        }
    }

    @Test
    fun historyCanBeRemovedSelectedAndCleared() {
        show()
        awaitText("Android")
        rule.onNodeWithContentDescription("删除搜索记录 Android").performClick()
        rule.onNodeWithText("Android").assertDoesNotExist()
        rule.onNodeWithText("Kotlin").performClick()
        awaitText("Kotlin 入门")
        rule.onNode(hasSetTextAction()).assertTextContains("Kotlin")
        rule.onNodeWithContentDescription("清除输入").performClick()
        rule.onNodeWithText("清空").performClick()
        rule.onNodeWithText("最近搜索").assertDoesNotExist()
        rule.onNodeWithText("SOV2EX", substring = true).assertIsDisplayed()
    }

    @Test
    fun imeSubmitsAndResultOpensItsTopic() {
        show()
        rule.onNode(hasSetTextAction()).performTextInput("Compose")
        rule.onNode(hasSetTextAction()).performImeAction()
        awaitText("Compose 入门")
        rule.onNodeWithText("共约 1 条结果").assertIsDisplayed()
        rule.onNodeWithText("正文摘要").assertIsDisplayed()
        rule.onNodeWithText("Alice").assertIsDisplayed()
        rule.onNodeWithText("12").assertIsDisplayed()
        rule.onNodeWithText("Compose 入门").performClick()
        rule.runOnIdle { assertThat(opened).containsExactly(42L) }
    }

    @Test
    fun filtersUpdateResultsAndCanBeReset() {
        show()
        rule.onNodeWithText("Kotlin").performClick()
        awaitText("Kotlin 入门")
        rule.onNodeWithText("最新").performClick()
        awaitText("Kotlin 最新")
        editFilter("节点", "android")
        awaitText("Kotlin 最新 android")
        editFilter("作者", "Alice")
        awaitText("Kotlin 最新 android Alice")
        rule.onNodeWithText("节点：android").performScrollTo().performClick()
        rule.onNodeWithText("清空").performClick()
        awaitText("Kotlin 最新 Alice")
    }

    @Test
    fun emptyAndFailedSearchCanRecoverByRetrying() {
        show()
        rule.onNode(hasSetTextAction()).performTextReplacement("无结果")
        rule.onNodeWithContentDescription("搜索").performClick()
        awaitText("没有找到相关主题")
        rule.onNode(hasSetTextAction()).performTextReplacement("重试示例")
        rule.onNodeWithContentDescription("搜索").performClick()
        awaitText("搜索暂时失败")
        rule.onNodeWithText("重试").performClick()
        awaitText("重试示例 入门")
    }

    private fun editFilter(label: String, value: String) {
        rule.onNodeWithText(label).performScrollTo().performClick()
        rule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement(value)
        rule.onNodeWithText("应用").performClick()
    }

    private fun awaitText(text: String) {
        rule.waitUntil(5_000) { rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(text).assertIsDisplayed()
    }
}

private class DeviceSearchRepository : SearchRepository {
    private val recent = MutableStateFlow(listOf("Android", "Kotlin"))
    override fun observeRecentQueries() = recent
    override suspend fun recordQuery(query: String) { recent.value = listOf(query) + (recent.value - query) }
    override suspend fun removeQuery(query: String) { recent.value -= query }
    override suspend fun clearHistory() { recent.value = emptyList() }

    override fun searchTopicsPaging(query: SearchQuery, onTotalKnown: (Int) -> Unit) = Pager(
        PagingConfig(pageSize = 20, enablePlaceholders = false),
    ) {
        object : PagingSource<Int, SearchTopicHit>() {
            private var failOnce = query.keyword == "重试示例"
            override fun getRefreshKey(state: PagingState<Int, SearchTopicHit>): Int? = null

            override suspend fun load(params: LoadParams<Int>): LoadResult<Int, SearchTopicHit> {
                if (failOnce) {
                    failOnce = false
                    return LoadResult.Error(IllegalStateException("搜索暂时失败"))
                }
                val suffix = if (query.sort == SearchSortMode.Latest) "最新" else "入门"
                val title = listOf(query.keyword, suffix, query.node, query.username)
                    .filter { it.isNotEmpty() }.joinToString(" ")
                val items = if (query.keyword == "无结果") emptyList() else listOf(
                    SearchTopicHit(42, title, "正文摘要", "Alice", 12, null),
                )
                onTotalKnown(items.size)
                return LoadResult.Page(items, null, null)
            }
        }
    }.flow
}
