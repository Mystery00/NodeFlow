package app.mystery0.nodeflow.feature

import app.mystery0.nodeflow.feature.search.SearchViewModel
import app.mystery0.nodeflow.AppViewModel
import app.mystery0.nodeflow.domain.settings.ObserveSettingsUseCase
import app.mystery0.nodeflow.feature.account.AccountViewModel
import app.mystery0.nodeflow.feature.auth.AuthViewModel
import app.mystery0.nodeflow.feature.favorites.FavoriteTopicsViewModel
import app.mystery0.nodeflow.feature.history.BrowsingHistoryViewModel
import app.mystery0.nodeflow.feature.home.HomeViewModel
import app.mystery0.nodeflow.feature.node.NodeListViewModel
import app.mystery0.nodeflow.feature.node.NodeViewModel
import app.mystery0.nodeflow.feature.notification.NotificationViewModel
import app.mystery0.nodeflow.feature.profile.ProfileViewModel
import app.mystery0.nodeflow.feature.replyeditor.ReplyEditorViewModel
import app.mystery0.nodeflow.feature.settings.SettingsViewModel
import app.mystery0.nodeflow.feature.topicdetail.TopicDetailViewModel
import app.mystery0.nodeflow.imagehosting.registry.ImageHostRegistry
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val featureModule = module {
    viewModel { SearchViewModel(get(), get(), get(), get(), get()) }

    viewModel { BrowsingHistoryViewModel(get(), get(), get()) }
    viewModel { FavoriteTopicsViewModel(get(), get()) }

    viewModel {
        AppViewModel(get(), get(), get())
    }

    viewModel {
        HomeViewModel(get(), get(), get())
    }

    viewModel {
        NodeViewModel(get(), get(), get(), get(), get(), get(), get())
    }

    viewModel {
        NodeListViewModel(get())
    }

    viewModel {
        TopicDetailViewModel(get(), get(), get(), get(), get(), get(), get())
    }


    viewModel {
        ProfileViewModel(get(), get(), get(), get(), get())
    }

    viewModel {
        SettingsViewModel(
            observeSettings = get(),
            observeMemberTagSyncedAt = get(),
            updateSettings = get(),
            clearCache = get(),
            refreshMemberTags = get(),
            applicationContext = androidContext(),
            imageHostRegistry = get(),
            ech = get(),
            observeBrowsingHistoryCount = get(),
            observeSearchHistory = get(),
            clearBrowsingHistory = get(),
            clearSearchHistory = get(),
        )
    }

    viewModel {
        AccountViewModel(get(), get(), get(), get(), get(), get(), get())
    }

    viewModel {
        AuthViewModel(get())
    }

    viewModel {
        NotificationViewModel(get(), get())
    }

    viewModel {
        ReplyEditorViewModel(
            get(), get(), get(), get(), get(), get(), get(), get(), get(),
            get<ObserveSettingsUseCase>(), get<ImageHostRegistry>(),
        )
    }
}
