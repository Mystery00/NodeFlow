package app.mystery0.nodeflow.feature.notification

sealed interface NotificationUiEvent {
    data object Refresh : NotificationUiEvent
    data class ShareImage(val imageUrl: String) : NotificationUiEvent
    data object ShareTargetConsumed : NotificationUiEvent
    data object ShareErrorConsumed : NotificationUiEvent
}
