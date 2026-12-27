package app.mystery0.nodeflow.di

import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.mystery0.nodeflow.core.network.ech.EchRouting
import app.mystery0.nodeflow.data.notification.UnreadNotificationStore
import app.mystery0.nodeflow.data.search.Sov2exRemoteDataSource
import app.mystery0.nodeflow.domain.domainModule
import app.mystery0.nodeflow.domain.history.BrowsingHistoryRepository
import app.mystery0.nodeflow.domain.membertag.MemberTagRepository
import app.mystery0.nodeflow.domain.search.SearchRepository
import app.mystery0.nodeflow.domain.settings.EchConnection
import app.mystery0.nodeflow.domain.settings.SettingsRepository
import app.mystery0.nodeflow.feature.featureModule
import app.mystery0.nodeflow.feature.settings.SettingsViewModel
import app.mystery0.nodeflow.imagehosting.registry.DefaultImageHostRegistry
import app.mystery0.nodeflow.imagehosting.registry.ImageHostRegistry
import app.mystery0.nodeflow.testing.*
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.*
import org.junit.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.verify.definition
import org.koin.test.verify.injectedParameters
import org.koin.test.verify.verify

@OptIn(KoinExperimentalAPI::class)
class NodeFlowKoinModuleTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun settingsFactoryResolvesHistoryUseCasesFromProductionModules() = runTest {
        val application = koinApplication {
            modules(featureModule, domainModule, module {
                single<Context> { ContextWrapper(null) }
                single<SettingsRepository> { FakeSettingsRepository() }
                single<MemberTagRepository> { FakeMemberTagRepository() }
                single<ImageHostRegistry> { DefaultImageHostRegistry(emptyList()) }
                single<EchConnection> { FakeEchConnection() }
                single<BrowsingHistoryRepository> { FakeBrowsingHistoryRepository() }
                single<SearchRepository> { FakeSearchRepository(listOf("test")) }
            })
        }
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val vm = application.koin.get<SettingsViewModel>()
            try {
                advanceUntilIdle()
                assertThat(vm.uiState.value.searchHistoryCount).isEqualTo(1)
            } finally {
                vm.viewModelScope.cancel()
            }
        } finally {
            Dispatchers.resetMain()
            application.close()
        }
    }

    @Test
    fun nodeFlowModulesResolveRequiredDependencies() {
        module {
            includes(nodeFlowModules)
        }.verify(
            // 工厂从 SessionStore 提供会话流，store 自己拥有应用级协程作用域。
            injections = injectedParameters(
                // 搜索工厂直接传入 Android 字符串资源读取函数，地址使用构造函数默认值。
                definition<Sov2exRemoteDataSource>(Function1::class, String::class),
                // 路由在应用作用域内监听开关和备用 DNS 变更。
                definition<EchRouting>(CoroutineScope::class),
                definition<UnreadNotificationStore>(Flow::class, CoroutineScope::class),
                definition<app.mystery0.nodeflow.data.account.AccountActivityStore>(Flow::class, CoroutineScope::class),
            ),
            extraTypes = listOf(
                Context::class,
                SavedStateHandle::class,
            ),
        )
    }
}
