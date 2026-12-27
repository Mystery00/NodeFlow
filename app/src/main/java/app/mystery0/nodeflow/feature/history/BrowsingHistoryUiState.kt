package app.mystery0.nodeflow.feature.history

import app.mystery0.nodeflow.core.model.BrowsingHistoryItem

data class BrowsingHistoryUiState(
    val items: List<BrowsingHistoryItem> = emptyList(),
    val query: String = "",
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val deletionFailed: Boolean = false,
) {
    val visibleItems: List<BrowsingHistoryItem> = query.trim().let { keyword ->
        if (keyword.isEmpty()) items else items.filter {
            it.title.contains(keyword, ignoreCase = true) ||
                it.nodeName.contains(keyword, ignoreCase = true) ||
                it.nodeTitle.contains(keyword, ignoreCase = true) ||
                it.authorUsername.contains(keyword, ignoreCase = true)
        }
    }
}
