package app.mystery0.nodeflow.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import app.mystery0.nodeflow.core.model.SearchQuery
import app.mystery0.nodeflow.domain.search.ClearSearchHistoryUseCase
import app.mystery0.nodeflow.domain.search.ObserveSearchHistoryUseCase
import app.mystery0.nodeflow.domain.search.RecordSearchQueryUseCase
import app.mystery0.nodeflow.domain.search.RemoveSearchQueryUseCase
import app.mystery0.nodeflow.domain.search.SearchTopicsPagingUseCase
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

class SearchViewModel(
    private val searchTopics: SearchTopicsPagingUseCase,
    observeHistory: ObserveSearchHistoryUseCase,
    private val recordQuery: RecordSearchQueryUseCase,
    private val removeQuery: RemoveSearchQueryUseCase,
    private val clearHistory: ClearSearchHistoryUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState = _uiState.asStateFlow()
    private var searchJob: Job? = null

    init {
        historyAction {
            observeHistory().collect { queries -> _uiState.update { it.copy(recentQueries = queries) } }
        }
    }

    fun onEvent(event: SearchUiEvent) {
        val input = uiState.value.input
        when (event) {
            is SearchUiEvent.KeywordChanged -> {
                val draft = input.copy(keyword = event.value)
                if (event.value.isBlank()) {
                    searchJob?.cancel()
                    _uiState.update { it.copy(input = draft, results = null, total = null) }
                } else {
                    _uiState.update { it.copy(input = draft) }
                }
            }
            SearchUiEvent.Submit -> submit(input)
            is SearchUiEvent.SortChanged -> filter(input.copy(sort = event.sort))
            is SearchUiEvent.NodeChanged -> filter(input.copy(node = event.value.trim()))
            is SearchUiEvent.AuthorChanged -> filter(input.copy(username = event.value.trim()))
            is SearchUiEvent.SelectRecent -> submit(input.copy(keyword = event.keyword))
            is SearchUiEvent.RemoveRecent -> historyAction { removeQuery(event.keyword) }
            SearchUiEvent.ClearHistory -> historyAction { clearHistory() }
            SearchUiEvent.HistoryErrorShown -> _uiState.update { it.copy(historyError = false) }
        }
    }

    private fun filter(query: SearchQuery) {
        if (query == uiState.value.input) return
        if (query.keyword.isBlank()) {
            _uiState.update { it.copy(input = query) }
        } else {
            submit(query)
        }
    }

    private fun submit(input: SearchQuery) {
        val query = input.copy(keyword = input.keyword.trim())
        if (query.keyword.isEmpty()) return
        searchJob?.cancel()
        // 每次搜索独立缓存，返回详情前的列表时复用，切换查询时取消旧请求。
        val job = Job(viewModelScope.coroutineContext[Job])
        searchJob = job
        _uiState.update { it.copy(input = query, total = null) }
        val results = searchTopics(query) { total ->
            _uiState.update { if (job.isActive) it.copy(total = total) else it }
        }.cachedIn(viewModelScope + job)
        _uiState.update { it.copy(results = results) }
        historyAction { recordQuery(query.keyword) }
    }

    private fun historyAction(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (_: IOException) {
                _uiState.update { it.copy(historyError = true) }
            }
        }
    }
}
