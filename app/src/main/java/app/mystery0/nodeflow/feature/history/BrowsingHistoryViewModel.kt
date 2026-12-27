package app.mystery0.nodeflow.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mystery0.nodeflow.domain.history.ClearBrowsingHistoryUseCase
import app.mystery0.nodeflow.domain.history.ObserveBrowsingHistoryUseCase
import app.mystery0.nodeflow.domain.history.RemoveBrowsingHistoryItemUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BrowsingHistoryViewModel(
    private val observeHistory: ObserveBrowsingHistoryUseCase,
    private val removeItem: RemoveBrowsingHistoryItemUseCase,
    private val clearHistory: ClearBrowsingHistoryUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BrowsingHistoryUiState())
    val uiState = _uiState.asStateFlow()
    private var observation: Job? = null

    init {
        load()
    }

    fun onEvent(event: BrowsingHistoryUiEvent) {
        when (event) {
            is BrowsingHistoryUiEvent.QueryChanged -> _uiState.update { it.copy(query = event.query) }
            is BrowsingHistoryUiEvent.Remove -> delete { removeItem(event.topicId) }
            BrowsingHistoryUiEvent.ClearAll -> delete { clearHistory() }
            BrowsingHistoryUiEvent.Retry -> load()
            BrowsingHistoryUiEvent.DeletionErrorShown -> _uiState.update { it.copy(deletionFailed = false) }
        }
    }

    private fun load() {
        observation?.cancel()
        observation = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadFailed = false) }
            try {
                observeHistory().collect { items ->
                    _uiState.update { it.copy(items = items, isLoading = false) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(items = emptyList(), isLoading = false, loadFailed = true) }
            }
        }
    }

    private fun delete(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(deletionFailed = true) }
            }
        }
    }
}
