package app.mystery0.nodeflow.feature.notification

import app.mystery0.nodeflow.core.model.ImageShareTarget

data class NotificationUiState(
    val isSharingImage: Boolean = false,
    val shareTarget: ImageShareTarget? = null,
    val shareError: String? = null,
)
