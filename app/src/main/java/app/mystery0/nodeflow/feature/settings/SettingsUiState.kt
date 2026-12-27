package app.mystery0.nodeflow.feature.settings

import androidx.annotation.StringRes
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.domain.settings.EchSnapshot
import app.mystery0.nodeflow.domain.settings.EchStatus
import app.mystery0.nodeflow.imagehosting.contract.ImageHostDescriptor

internal val EchSnapshot.testing: Boolean
    get() = isSpeedTesting || status == EchStatus.Checking

data class SettingsUiState(
    val echSnapshot: EchSnapshot = EchSnapshot(),
    val browsingHistoryCount: Int = 0,
    val searchHistoryCount: Int = 0,
    val isClearingHistory: Boolean = false,
    val isClearingSearchHistory: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val imageHostDescriptors: List<ImageHostDescriptor> = emptyList(),
    val isClearingCache: Boolean = false,
    @StringRes val message: Int? = null,
    val memberTagSyncedAtEpochSeconds: Long? = null,
    val isSyncingMemberTags: Boolean = false,
) {
    val echStatus: EchStatus get() = echSnapshot.status
}
