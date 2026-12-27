package app.mystery0.nodeflow.feature.history

import app.mystery0.nodeflow.core.model.BrowsingHistoryItem
import app.mystery0.nodeflow.domain.history.ClearBrowsingHistoryUseCase
import app.mystery0.nodeflow.domain.history.ObserveBrowsingHistoryUseCase
import app.mystery0.nodeflow.domain.history.RemoveBrowsingHistoryItemUseCase
import app.mystery0.nodeflow.testing.FakeBrowsingHistoryRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrowsingHistoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val latest = BrowsingHistoryItem(2, "Compose 布局", "mobile", "Android", "Alice", null, 8, 100)
    private val older = BrowsingHistoryItem(9, "虚拟机", "dev", "开发", "Bob", null, 0, 50)
    private val repository = FakeBrowsingHistoryRepository(listOf(latest, older))

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = BrowsingHistoryViewModel(
        ObserveBrowsingHistoryUseCase(repository),
        RemoveBrowsingHistoryItemUseCase(repository),
        ClearBrowsingHistoryUseCase(repository),
    )

    @Test
    fun preservesRecencyOrderAndFiltersEachFieldIgnoringCase() = runTest(dispatcher) {
        val vm = viewModel()
        runCurrent()
        assertThat(vm.uiState.value.isLoading).isFalse()
        assertThat(vm.uiState.value.visibleItems).containsExactly(latest, older).inOrder()
        for (query in listOf(" PoSe ", "MOBI", "dRoid", "LiCE")) {
            vm.onEvent(BrowsingHistoryUiEvent.QueryChanged(query))
            assertThat(vm.uiState.value.visibleItems).containsExactly(latest)
        }
        vm.onEvent(BrowsingHistoryUiEvent.QueryChanged("未知"))
        assertThat(vm.uiState.value.visibleItems).isEmpty()
        vm.onEvent(BrowsingHistoryUiEvent.QueryChanged("  "))
        assertThat(vm.uiState.value.visibleItems).containsExactly(latest, older).inOrder()
    }

    @Test
    fun removalUpdatesFilteredResultsAndPreservesOtherRecords() = runTest(dispatcher) {
        val vm = viewModel()
        runCurrent()
        vm.onEvent(BrowsingHistoryUiEvent.QueryChanged("BOB"))
        vm.onEvent(BrowsingHistoryUiEvent.Remove(older.topicId))
        runCurrent()
        assertThat(vm.uiState.value.visibleItems).isEmpty()
        assertThat(vm.uiState.value.items).containsExactly(latest)
        assertThat(repository.observeCount().first()).isEqualTo(1)
    }

    @Test
    fun clearIncludesRecordsHiddenByFilter() = runTest(dispatcher) {
        val vm = viewModel()
        runCurrent()
        vm.onEvent(BrowsingHistoryUiEvent.QueryChanged("Alice"))
        vm.onEvent(BrowsingHistoryUiEvent.ClearAll)
        runCurrent()
        assertThat(repository.observeCount().first()).isEqualTo(0)
        assertThat(vm.uiState.value.items).isEmpty()
    }

    @Test
    fun failedDeletionKeepsListAndShowsDismissibleError() = runTest(dispatcher) {
        repository.deleteFailure = IllegalStateException()
        val vm = viewModel()
        runCurrent()
        vm.onEvent(BrowsingHistoryUiEvent.Remove(latest.topicId))
        runCurrent()
        assertThat(vm.uiState.value.deletionFailed).isTrue()
        assertThat(vm.uiState.value.visibleItems).containsExactly(latest, older).inOrder()
        vm.onEvent(BrowsingHistoryUiEvent.DeletionErrorShown)
        assertThat(vm.uiState.value.deletionFailed).isFalse()
    }
}
