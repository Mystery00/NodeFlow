package app.mystery0.nodeflow.feature.search

import app.mystery0.nodeflow.core.model.SearchQuery
import app.mystery0.nodeflow.core.model.SearchSortMode
import app.mystery0.nodeflow.domain.search.ClearSearchHistoryUseCase
import app.mystery0.nodeflow.domain.search.ObserveSearchHistoryUseCase
import app.mystery0.nodeflow.domain.search.RecordSearchQueryUseCase
import app.mystery0.nodeflow.domain.search.RemoveSearchQueryUseCase
import app.mystery0.nodeflow.domain.search.SearchTopicsPagingUseCase
import app.mystery0.nodeflow.testing.FakeSearchRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = FakeSearchRepository(listOf("Android", "Compose"))
    private lateinit var vm: SearchViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(dispatcher)
        vm = SearchViewModel(
            SearchTopicsPagingUseCase(repo),
            ObserveSearchHistoryUseCase(repo),
            RecordSearchQueryUseCase(repo),
            RemoveSearchQueryUseCase(repo),
            ClearSearchHistoryUseCase(repo),
        )
    }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun submitsOnlyTrimmedNonBlankKeywordsAndClearsResultsOnBlank() = runTest(dispatcher) {
        vm.onEvent(SearchUiEvent.KeywordChanged("  "))
        vm.onEvent(SearchUiEvent.Submit)
        vm.onEvent(SearchUiEvent.KeywordChanged("  Kotlin "))
        runCurrent()
        assertThat(repo.queries).isEmpty()
        assertThat(repo.records).isEmpty()
        vm.onEvent(SearchUiEvent.Submit)
        runCurrent()
        assertThat(repo.queries).containsExactly(SearchQuery("Kotlin"))
        assertThat(repo.records).containsExactly("Kotlin")
        assertThat(vm.uiState.value.recentQueries.first()).isEqualTo("Kotlin")
        assertThat(vm.uiState.value.results).isNotNull()
        vm.onEvent(SearchUiEvent.KeywordChanged(""))
        repo.totals.single()(100)
        assertThat(vm.uiState.value.results).isNull()
        assertThat(vm.uiState.value.total).isNull()
    }

    @Test
    fun selectingRecentSearchesAndEachChangedFilterRestartsWithCurrentCriteria() = runTest(dispatcher) {
        vm.onEvent(SearchUiEvent.NodeChanged(" create "))
        assertThat(repo.queries).isEmpty()
        vm.onEvent(SearchUiEvent.SelectRecent("Compose"))
        assertThat(vm.uiState.value.input.keyword).isEqualTo("Compose")
        vm.onEvent(SearchUiEvent.SortChanged(SearchSortMode.Latest))
        vm.onEvent(SearchUiEvent.NodeChanged(" android "))
        vm.onEvent(SearchUiEvent.AuthorChanged(" Alice "))
        vm.onEvent(SearchUiEvent.AuthorChanged("Alice"))
        runCurrent()
        val initial = SearchQuery("Compose", node = "create")
        val latest = initial.copy(sort = SearchSortMode.Latest)
        val android = latest.copy(node = "android")
        assertThat(repo.queries).containsExactly(initial, latest, android, android.copy(username = "Alice")).inOrder()
        repo.totals.last()(3)
        repo.totals.first()(42)
        assertThat(vm.uiState.value.total).isEqualTo(3)
    }

    @Test
    fun removingAndClearingHistoryDoesNotSearch() = runTest(dispatcher) {
        runCurrent()
        assertThat(vm.uiState.value.recentQueries).containsExactly("Android", "Compose").inOrder()
        vm.onEvent(SearchUiEvent.RemoveRecent("Android"))
        runCurrent()
        assertThat(vm.uiState.value.recentQueries).containsExactly("Compose")
        vm.onEvent(SearchUiEvent.ClearHistory)
        runCurrent()
        assertThat(vm.uiState.value.recentQueries).isEmpty()
        assertThat(repo.queries).isEmpty()
    }
}
