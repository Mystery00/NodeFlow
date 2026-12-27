package app.mystery0.nodeflow.feature.notification

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import app.mystery0.nodeflow.domain.notification.NotificationRepository
import app.mystery0.nodeflow.domain.topic.PrepareImageShareUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NotificationViewModel(
    private val repository: NotificationRepository,
    private val prepareImageShareUseCase: PrepareImageShareUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(NotificationUiState())
    val uiState = _uiState.asStateFlow()

    private val refreshRequests = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val notifications = refreshRequests
        .flatMapLatest { repository.notificationsPaging() }
        .cachedIn(viewModelScope)

    fun onEvent(event: NotificationUiEvent) {
        when (event) {
            NotificationUiEvent.Refresh -> refreshRequests.update { it + 1 }
            is NotificationUiEvent.ShareImage -> shareImage(event.imageUrl)
            NotificationUiEvent.ShareTargetConsumed -> _uiState.update { it.copy(shareTarget = null) }
            NotificationUiEvent.ShareErrorConsumed -> _uiState.update { it.copy(shareError = null) }
        }
    }

    private fun shareImage(imageUrl: String) {
        if (_uiState.value.isSharingImage) return
        _uiState.value = NotificationUiState(isSharingImage = true)
        viewModelScope.launch {
            _uiState.value = prepareImageShareUseCase(imageUrl).fold(
                onSuccess = { NotificationUiState(shareTarget = it) },
                onFailure = { NotificationUiState(shareError = it.message ?: "准备图片失败，请稍后重试") },
            )
        }
    }
}
