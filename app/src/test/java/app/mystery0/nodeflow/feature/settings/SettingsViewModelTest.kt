package app.mystery0.nodeflow.feature.settings

import android.content.ContextWrapper
import androidx.lifecycle.viewModelScope
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.model.BrowsingHistoryItem
import app.mystery0.nodeflow.domain.history.*
import app.mystery0.nodeflow.domain.membertag.ObserveMemberTagSyncedAtUseCase
import app.mystery0.nodeflow.domain.membertag.RefreshMemberTagsUseCase
import app.mystery0.nodeflow.domain.search.*
import app.mystery0.nodeflow.domain.settings.ClearCacheUseCase
import app.mystery0.nodeflow.domain.settings.EchConnection
import app.mystery0.nodeflow.domain.settings.EchStatus
import app.mystery0.nodeflow.domain.settings.ObserveSettingsUseCase
import app.mystery0.nodeflow.domain.settings.UpdateSettingsUseCase
import app.mystery0.nodeflow.imagehosting.contract.*
import app.mystery0.nodeflow.imagehosting.registry.DefaultImageHostRegistry
import app.mystery0.nodeflow.testing.FakeBrowsingHistoryRepository
import app.mystery0.nodeflow.testing.FakeEchConnection
import app.mystery0.nodeflow.testing.FakeMemberTagRepository
import app.mystery0.nodeflow.testing.FakeSearchRepository
import app.mystery0.nodeflow.testing.FakeSettingsRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun uiState_exposesRegistryDescriptorsWithoutProviderSpecificBranches() = runTest(testDispatcher) {
        val descriptor = ImageHostDescriptor(
            id = ImageHostId("custom"),
            displayName = "Custom host",
            capabilities = ImageHostCapabilities(emptySet(), 0),
            enabled = false,
        )
        val viewModel = createViewModel(
            imageHostRegistry = DefaultImageHostRegistry(listOf(object : ImageHostAdapter {
                override val descriptor = descriptor
                override suspend fun upload(image: UploadImage): UploadResult = UploadResult.Failure(
                    UploadFailure(
                        descriptor.id,
                        FailureCategory.InteractionRequired,
                        RequestStage.Preparation,
                        ResultCertainty.NotSubmitted,
                    ),
                )
            })),
        )

        assertThat(viewModel.uiState.value.imageHostDescriptors).containsExactly(descriptor)
    }

    @Test
    fun clearCache_failurePublishesFailureMessageAndStopsLoading() = runTest(testDispatcher) {
        val viewModel = createViewModel(clearCacheError = IllegalStateException("disk"))

        viewModel.onEvent(SettingsUiEvent.ClearCache)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.isClearingCache).isFalse()
        assertThat(viewModel.uiState.value.message).isEqualTo(R.string.settings_cache_failed)
    }

    @Test
    fun clearCache_cancellationRethrowsAndStopsLoading() = runTest(testDispatcher) {
        val viewModel = createViewModel(clearCacheError = CancellationException("cancelled"))
        advanceUntilIdle()
        val jobsBeforeClear = viewModel.viewModelScope.coroutineContext[Job]!!.children.toSet()

        viewModel.onEvent(SettingsUiEvent.ClearCache)
        val clearCacheJob = viewModel.viewModelScope.coroutineContext[Job]!!
            .children
            .first { it !in jobsBeforeClear }
        var completionCause: Throwable? = null
        clearCacheJob.invokeOnCompletion { completionCause = it }
        advanceUntilIdle()

        assertThat(completionCause).isInstanceOf(CancellationException::class.java)
        assertThat(viewModel.uiState.value.isClearingCache).isFalse()
        assertThat(viewModel.uiState.value.message).isNull()
    }

    @Test
    fun clearCache_successPublishesSuccessMessageAndStopsLoading() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(SettingsUiEvent.ClearCache)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.isClearingCache).isFalse()
        assertThat(viewModel.uiState.value.message).isEqualTo(R.string.settings_cache_cleared)
    }

    @Test
    fun retryForcesCheckAndPublishesLegacyStatus() = runTest(testDispatcher) {
        val ech = FakeEchConnection()
        val viewModel = createViewModel(ech = ech)
        advanceUntilIdle()
        assertThat(ech.checks).containsExactly(false)
        viewModel.onEvent(SettingsUiEvent.CheckEch)
        advanceUntilIdle()
        assertThat(ech.checks).containsExactly(false, true).inOrder()
        assertThat(viewModel.uiState.value.echStatus).isEqualTo(EchStatus.Ready)
    }

    @Test
    fun enableAndDnsChangesCheckAgainAndSpeedTestRejectsConcurrentRequests() = runTest(testDispatcher) {
        val ech = FakeEchConnection()
        val vm = createViewModel(ech)
        advanceUntilIdle()
        vm.onEvent(SettingsUiEvent.EchChanged(true))
        advanceUntilIdle()
        assertThat(vm.uiState.value.settings.echEnabled).isTrue()
        vm.onEvent(SettingsUiEvent.EchDnsChanged(" 192.0.2.3 "))
        advanceUntilIdle()
        assertThat(vm.uiState.value.settings.echFallbackDns).isEqualTo("192.0.2.3")
        assertThat(ech.checks).containsExactly(false, false, false)

        repeat(2) { vm.onEvent(SettingsUiEvent.RunEchSpeedTest) }
        runCurrent()
        assertThat(vm.uiState.value.echSnapshot.isSpeedTesting).isTrue()
        assertThat(vm.uiState.value.echStatus).isEqualTo(EchStatus.Checking)
        vm.onEvent(SettingsUiEvent.RunEchSpeedTest)
        ech.speedGate.complete(Unit)
        advanceUntilIdle()
        assertThat(ech.speedCalls).isEqualTo(1)
        assertThat(vm.uiState.value.echStatus).isEqualTo(EchStatus.Ready)
        vm.onEvent(SettingsUiEvent.RunEchSpeedTest)
        advanceUntilIdle()
        assertThat(ech.speedCalls).isEqualTo(2)
    }

    @Test
    fun selectionForwardsManualIpThenRestoresAutomaticRouting() = runTest(testDispatcher) {
        val ech = FakeEchConnection()
        val vm = createViewModel(ech)
        for (ip in listOf("192.0.2.1", "")) {
            vm.onEvent(SettingsUiEvent.SelectEchNode(ip))
            advanceUntilIdle()
            assertThat(vm.uiState.value.echSnapshot.manualIp).isEqualTo(ip)
        }
        assertThat(ech.selections).containsExactly("192.0.2.1", "").inOrder()
    }

    @Test
    fun inspectionStreamsPartialResultsAndAllowsRestartAfterCancellation() = runTest(testDispatcher) {
        val ech = FakeEchConnection()
        val vm = createViewModel(ech)
        repeat(2) { vm.onEvent(SettingsUiEvent.InspectEchDomains) }
        runCurrent()
        assertThat(vm.uiState.value.echSnapshot.isInspectingDomains).isTrue()
        assertThat(vm.uiState.value.echSnapshot.domainTraces.single().host).isEqualTo("www.v2ex.com")
        vm.onEvent(SettingsUiEvent.CancelEchDomainInspection)
        runCurrent()
        assertThat(ech.inspections).isEqualTo(1)
        assertThat(ech.cancelled).isTrue()
        assertThat(vm.uiState.value.echSnapshot.isInspectingDomains).isFalse()
        ech.inspectionGate.complete(Unit)
        vm.onEvent(SettingsUiEvent.InspectEchDomains)
        advanceUntilIdle()
        assertThat(vm.uiState.value.echSnapshot.domainTraces.map { it.host }).containsExactly(
            "www.v2ex.com", "cdn.v2ex.com", "i.v2ex.co", "i.v2ex.com",
        ).inOrder()
    }

    @Test
    fun historyActionsLockIndependentlyAndCountsFollowRepositories() = runTest(testDispatcher) {
        val history = FakeBrowsingHistoryRepository(listOf(BrowsingHistoryItem(1, "主题", "n", "节点", "user", null, 0, 1)))
        val search = FakeSearchRepository(listOf("a", "b"))
        val gate = CompletableDeferred<Unit>()
        var browsingCalls = 0
        var searchCalls = 0
        val vm = createViewModel(
            history = object : BrowsingHistoryRepository by history {
                override suspend fun clearAll() {
                    browsingCalls++
                    gate.await()
                    history.clearAll()
                }
            },
            search = object : SearchRepository by search {
                override suspend fun clearHistory() {
                    searchCalls++
                    gate.await()
                    search.clearHistory()
                }
            },
        )
        advanceUntilIdle()
        assertThat(vm.uiState.value.browsingHistoryCount).isEqualTo(1)
        assertThat(vm.uiState.value.searchHistoryCount).isEqualTo(2)
        repeat(2) {
            vm.onEvent(SettingsUiEvent.ClearBrowsingHistory)
            vm.onEvent(SettingsUiEvent.ClearSearchHistory)
        }
        runCurrent()
        assertThat(vm.uiState.value.isClearingHistory).isTrue()
        assertThat(vm.uiState.value.isClearingSearchHistory).isTrue()
        gate.complete(Unit)
        advanceUntilIdle()
        assertThat(browsingCalls).isEqualTo(1)
        assertThat(searchCalls).isEqualTo(1)
        assertThat(vm.uiState.value.browsingHistoryCount).isEqualTo(0)
        assertThat(vm.uiState.value.searchHistoryCount).isEqualTo(0)
        assertThat(vm.uiState.value.isClearingHistory).isFalse()
        assertThat(vm.uiState.value.isClearingSearchHistory).isFalse()
    }

    @Test
    fun failedDeletionPreservesHistoryAndUnlocksRetry() = runTest(testDispatcher) {
        val history = FakeBrowsingHistoryRepository().apply { deleteFailure = IllegalStateException() }
        val search = FakeSearchRepository(listOf("query"))
        var fail = true
        val vm = createViewModel(history = history, search = object : SearchRepository by search {
            override suspend fun clearHistory() {
                if (fail) error("disk")
                search.clearHistory()
            }
        })
        vm.onEvent(SettingsUiEvent.ClearBrowsingHistory)
        advanceUntilIdle()
        assertThat(vm.uiState.value.message).isEqualTo(R.string.settings_history_failed)
        history.deleteFailure = null
        vm.onEvent(SettingsUiEvent.ClearBrowsingHistory)
        advanceUntilIdle()
        assertThat(vm.uiState.value.message).isEqualTo(R.string.settings_history_cleared)
        vm.onEvent(SettingsUiEvent.ClearSearchHistory)
        advanceUntilIdle()
        assertThat(vm.uiState.value.message).isEqualTo(R.string.settings_search_failed)
        assertThat(vm.uiState.value.searchHistoryCount).isEqualTo(1)
        fail = false
        vm.onEvent(SettingsUiEvent.ClearSearchHistory)
        advanceUntilIdle()
        assertThat(vm.uiState.value.message).isEqualTo(R.string.settings_search_cleared)
        assertThat(vm.uiState.value.searchHistoryCount).isEqualTo(0)
    }

    private fun createViewModel(
        ech: EchConnection = FakeEchConnection(),
        history: BrowsingHistoryRepository = FakeBrowsingHistoryRepository(),
        search: SearchRepository = FakeSearchRepository(),
        clearCacheError: Throwable? = null,
        imageHostRegistry: DefaultImageHostRegistry = DefaultImageHostRegistry(emptyList()),
    ): SettingsViewModel {
        val settingsRepository = object : FakeSettingsRepository() {
            override suspend fun clearCache() {
                clearCacheError?.let { throw it }
            }
        }
        val memberTagRepository = FakeMemberTagRepository()
        return SettingsViewModel(
            ech = ech,
            observeBrowsingHistoryCount = ObserveBrowsingHistoryCountUseCase(history),
            observeSearchHistory = ObserveSearchHistoryUseCase(search),
            clearBrowsingHistory = ClearBrowsingHistoryUseCase(history),
            clearSearchHistory = ClearSearchHistoryUseCase(search),
            observeSettings = ObserveSettingsUseCase(settingsRepository),
            observeMemberTagSyncedAt = ObserveMemberTagSyncedAtUseCase(memberTagRepository),
            updateSettings = UpdateSettingsUseCase(settingsRepository),
            clearCache = ClearCacheUseCase(settingsRepository),
            refreshMemberTags = RefreshMemberTagsUseCase(memberTagRepository),
            applicationContext = ContextWrapper(null),
            imageHostRegistry = imageHostRegistry,
        )
    }
}
