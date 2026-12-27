package app.mystery0.nodeflow.feature.notification

import androidx.paging.PagingData
import app.mystery0.nodeflow.core.model.ImageShareTarget
import app.mystery0.nodeflow.core.model.Notification
import app.mystery0.nodeflow.domain.notification.NotificationRepository
import app.mystery0.nodeflow.domain.topic.ImageShareRepository
import app.mystery0.nodeflow.domain.topic.PrepareImageShareUseCase
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationViewModelTest {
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
    fun notifications_initialLoadAndRefreshResubscribePaging() = runTest(testDispatcher) {
        val repository = FakeNotificationRepository()
        val viewModel = NotificationViewModel(repository, PrepareImageShareUseCase(FakeShareRepository()))
        val collectJob = launch { viewModel.notifications.collect {} }

        advanceUntilIdle()
        assertThat(repository.pagingCalls).isEqualTo(1)

        viewModel.onEvent(NotificationUiEvent.Refresh)
        advanceUntilIdle()
        assertThat(repository.pagingCalls).isEqualTo(2)

        collectJob.cancel()
    }

    @Test
    fun shareLocksImmediatelyAndConsumesPreparedImageOnce() = runTest(testDispatcher) {
        val images = FakeShareRepository()
        val viewModel = NotificationViewModel(FakeNotificationRepository(), PrepareImageShareUseCase(images))
        viewModel.onEvent(NotificationUiEvent.ShareImage("first"))
        viewModel.onEvent(NotificationUiEvent.ShareImage("second"))
        assertThat(viewModel.uiState.value).isEqualTo(NotificationUiState(isSharingImage = true))
        advanceUntilIdle()
        assertThat(images.requests).containsExactly("first")
        assertThat(viewModel.uiState.value).isEqualTo(
            NotificationUiState(shareTarget = ImageShareTarget("content://test/first", "image/png")),
        )
        viewModel.onEvent(NotificationUiEvent.ShareTargetConsumed)
        assertThat(viewModel.uiState.value).isEqualTo(NotificationUiState())
    }

    @Test
    fun failedShareCanBeConsumedAndRetried() = runTest(testDispatcher) {
        val images = FakeShareRepository()
        val viewModel = NotificationViewModel(FakeNotificationRepository(), PrepareImageShareUseCase(images))
        viewModel.onEvent(NotificationUiEvent.ShareImage("missing"))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value).isEqualTo(NotificationUiState(shareError = "图片不存在"))
        viewModel.onEvent(NotificationUiEvent.ShareErrorConsumed)
        assertThat(viewModel.uiState.value).isEqualTo(NotificationUiState())
        viewModel.onEvent(NotificationUiEvent.ShareImage("retry"))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.shareTarget).isEqualTo(ImageShareTarget("content://test/retry", "image/png"))
    }

    private class FakeShareRepository : ImageShareRepository {
        val requests = mutableListOf<String>()

        override suspend fun prepareImageShare(imageUrl: String): Result<ImageShareTarget> {
            requests += imageUrl
            return if (imageUrl == "missing") Result.failure(IllegalStateException("图片不存在"))
            else Result.success(ImageShareTarget("content://test/$imageUrl", "image/png"))
        }
    }

    private class FakeNotificationRepository : NotificationRepository {
        var pagingCalls = 0
            private set

        override fun notificationsPaging(): Flow<PagingData<Notification>> {
            pagingCalls += 1
            return flowOf(PagingData.empty())
        }
    }
}
