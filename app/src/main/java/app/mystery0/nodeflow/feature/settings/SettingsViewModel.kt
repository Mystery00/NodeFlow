package app.mystery0.nodeflow.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.notification.NotificationScheduler
import app.mystery0.nodeflow.domain.history.ClearBrowsingHistoryUseCase
import app.mystery0.nodeflow.domain.history.ObserveBrowsingHistoryCountUseCase
import app.mystery0.nodeflow.domain.membertag.ObserveMemberTagSyncedAtUseCase
import app.mystery0.nodeflow.domain.membertag.RefreshMemberTagsUseCase
import app.mystery0.nodeflow.domain.search.ClearSearchHistoryUseCase
import app.mystery0.nodeflow.domain.search.ObserveSearchHistoryUseCase
import app.mystery0.nodeflow.domain.settings.ClearCacheUseCase
import app.mystery0.nodeflow.domain.settings.EchConnection
import app.mystery0.nodeflow.domain.settings.ObserveSettingsUseCase
import app.mystery0.nodeflow.domain.settings.UpdateSettingsUseCase
import app.mystery0.nodeflow.imagehosting.registry.ImageHostRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    observeSettings: ObserveSettingsUseCase,
    observeMemberTagSyncedAt: ObserveMemberTagSyncedAtUseCase,
    private val updateSettings: UpdateSettingsUseCase,
    private val clearCache: ClearCacheUseCase,
    private val refreshMemberTags: RefreshMemberTagsUseCase,
    private val applicationContext: Context,
    imageHostRegistry: ImageHostRegistry,
    private val ech: EchConnection,
    observeBrowsingHistoryCount: ObserveBrowsingHistoryCountUseCase,
    observeSearchHistory: ObserveSearchHistoryUseCase,
    private val clearBrowsingHistory: ClearBrowsingHistoryUseCase,
    private val clearSearchHistory: ClearSearchHistoryUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        SettingsUiState(imageHostDescriptors = imageHostRegistry.descriptors()),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var measurement: Job? = null
    private var inspection: Job? = null

    init {
        viewModelScope.launch {
            ech.snapshot.collect { snapshot ->
                _uiState.update { it.copy(echSnapshot = snapshot) }
            }
        }
        viewModelScope.launch {
            observeBrowsingHistoryCount()
                .catch { showMessage(R.string.history_load_error) }
                .collect { count -> _uiState.update { it.copy(browsingHistoryCount = count) } }
        }
        viewModelScope.launch {
            observeSearchHistory().map { it.size }
                .catch { showMessage(R.string.search_history_error) }
                .collect { count -> _uiState.update { it.copy(searchHistoryCount = count) } }
        }
        measurement = launchEch { ech.check() }
        viewModelScope.launch {
            observeSettings().collectLatest { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            observeMemberTagSyncedAt().collectLatest { syncedAt ->
                _uiState.update { it.copy(memberTagSyncedAtEpochSeconds = syncedAt) }
            }
        }
    }

    fun onEvent(event: SettingsUiEvent) {
        when (event) {
            is SettingsUiEvent.EchChanged -> configureEch { updateSettings.setEchEnabled(event.enabled) }
            is SettingsUiEvent.EchDnsChanged -> configureEch { updateSettings.setEchFallbackDns(event.server.trim()) }
            SettingsUiEvent.CheckEch -> measure { ech.check(force = true) }
            SettingsUiEvent.RunEchSpeedTest -> measure { ech.speedTest() }
            is SettingsUiEvent.SelectEchNode -> launchEch { ech.selectNode(event.ip) }
            SettingsUiEvent.InspectEchDomains -> {
                if (inspection?.isCompleted != false && !ech.snapshot.value.isInspectingDomains) {
                    inspection = launchEch { ech.inspectDomains() }
                }
            }
            SettingsUiEvent.CancelEchDomainInspection -> inspection?.cancel()
            is SettingsUiEvent.ThemeModeChanged -> viewModelScope.launch {
                updateSettings.setThemeMode(event.mode)
            }
            is SettingsUiEvent.DynamicColorChanged -> viewModelScope.launch {
                updateSettings.setDynamicColor(event.enabled)
            }
            is SettingsUiEvent.ReplyImageHostChanged -> viewModelScope.launch {
                updateSettings.setReplyImageHost(event.hostId)
            }
            is SettingsUiEvent.AddCustomImageHost -> viewModelScope.launch {
                when (val result = addCustomImageHost(
                    current = _uiState.value.settings.customImageHosts,
                    input = event.input,
                )) {
                    is AddImageHostResult.Added ->
                        updateSettings.setCustomImageHosts(result.hosts)
                    AddImageHostResult.Invalid ->
                        _uiState.update { it.copy(message = R.string.settings_host_invalid) }
                    AddImageHostResult.Duplicate ->
                        _uiState.update { it.copy(message = R.string.settings_host_duplicate) }
                }
            }
            is SettingsUiEvent.RemoveCustomImageHost -> viewModelScope.launch {
                updateSettings.setCustomImageHosts(
                    _uiState.value.settings.customImageHosts - event.host,
                )
            }
            is SettingsUiEvent.MemberTagVisibilityChanged -> viewModelScope.launch {
                updateSettings.setShowMemberTags(event.enabled)
            }
            is SettingsUiEvent.NotificationReminderChanged -> viewModelScope.launch {
                updateSettings.setNotificationReminder(event.enabled)
                NotificationScheduler.updateSchedule(applicationContext, event.enabled)
            }
            SettingsUiEvent.SyncMemberTags -> runAction(
                busy = uiState.value.isSyncingMemberTags,
                setBusy = { copy(isSyncingMemberTags = it) },
                success = R.string.settings_tags_synced,
                failure = R.string.settings_tags_failed,
            ) { refreshMemberTags(force = true).getOrThrow() }
            SettingsUiEvent.ClearCache -> runAction(
                busy = uiState.value.isClearingCache,
                setBusy = { copy(isClearingCache = it) },
                success = R.string.settings_cache_cleared,
                failure = R.string.settings_cache_failed,
            ) { clearCache() }
            SettingsUiEvent.ClearBrowsingHistory -> runAction(
                busy = uiState.value.isClearingHistory,
                setBusy = { copy(isClearingHistory = it) },
                success = R.string.settings_history_cleared,
                failure = R.string.settings_history_failed,
            ) { clearBrowsingHistory() }
            SettingsUiEvent.ClearSearchHistory -> runAction(
                busy = uiState.value.isClearingSearchHistory,
                setBusy = { copy(isClearingSearchHistory = it) },
                success = R.string.settings_search_cleared,
                failure = R.string.settings_search_failed,
            ) { clearSearchHistory() }
            SettingsUiEvent.MessageShown -> _uiState.update { it.copy(message = null) }
        }
    }

    private fun showMessage(id: Int) = _uiState.update { it.copy(message = id) }

    private fun launchEch(action: suspend () -> Unit) = viewModelScope.launch {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            showMessage(R.string.settings_ech_failed)
        }
    }

    private fun measure(action: suspend () -> Unit) {
        if (measurement?.isActive == true || ech.snapshot.value.isSpeedTesting) return
        measurement = launchEch(action)
    }

    // 先完成设置写入，再替换旧配置下的探测，避免快速切换时取消尚未落盘的写入。
    private fun configureEch(save: suspend () -> Unit) {
        launchEch {
            save()
            inspection?.cancel()
            measurement?.cancel()
            measurement = launchEch { ech.check() }
        }
    }

    private fun runAction(
        busy: Boolean,
        setBusy: SettingsUiState.(Boolean) -> SettingsUiState,
        success: Int,
        failure: Int,
        action: suspend () -> Unit,
    ) {
        if (busy) return
        _uiState.update { it.setBusy(true).copy(message = null) }
        viewModelScope.launch {
            try {
                action()
                showMessage(success)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                showMessage(failure)
            } finally {
                _uiState.update { it.setBusy(false) }
            }
        }
    }
}
