package app.mystery0.nodeflow.data

import app.mystery0.nodeflow.data.search.DefaultSearchRepository
import app.mystery0.nodeflow.domain.search.SearchRepository
import androidx.core.content.FileProvider
import app.mystery0.nodeflow.core.common.IO_DISPATCHER
import app.mystery0.nodeflow.core.datastore.MemberTagStore
import app.mystery0.nodeflow.core.datastore.SessionStore
import app.mystery0.nodeflow.data.account.AccountOverviewRepositoryImpl
import app.mystery0.nodeflow.data.auth.AuthRepositoryImpl
import app.mystery0.nodeflow.data.history.DefaultBrowsingHistoryRepository
import app.mystery0.nodeflow.data.membertag.DataStoreMemberTagCache
import app.mystery0.nodeflow.data.membertag.MemberTagRemoteDataSource
import app.mystery0.nodeflow.data.membertag.MemberTagRepositoryImpl
import app.mystery0.nodeflow.data.node.NodeRepositoryImpl
import app.mystery0.nodeflow.data.notification.NotificationRepositoryImpl
import app.mystery0.nodeflow.data.reply.ImageUploadRepositoryImpl
import app.mystery0.nodeflow.data.reply.ReplyDraftRepositoryImpl
import app.mystery0.nodeflow.data.reply.ReplyRepositoryImpl
import app.mystery0.nodeflow.data.settings.SettingsRepositoryImpl
import app.mystery0.nodeflow.data.topic.FavoriteTopicsRepositoryImpl
import app.mystery0.nodeflow.data.topic.ImageShareRepositoryImpl
import app.mystery0.nodeflow.data.topic.TopicRepositoryImpl
import app.mystery0.nodeflow.data.user.UserRepositoryImpl
import app.mystery0.nodeflow.domain.account.AccountOverviewRepository
import app.mystery0.nodeflow.domain.auth.AuthRepository
import app.mystery0.nodeflow.domain.history.BrowsingHistoryRepository
import app.mystery0.nodeflow.domain.membertag.MemberTagRepository
import app.mystery0.nodeflow.domain.node.NodeRepository
import app.mystery0.nodeflow.domain.notification.NotificationRepository
import app.mystery0.nodeflow.domain.reply.ImageUploadRepository
import app.mystery0.nodeflow.domain.reply.ReplyDraftRepository
import app.mystery0.nodeflow.domain.reply.ReplyRepository
import app.mystery0.nodeflow.domain.settings.SettingsRepository
import app.mystery0.nodeflow.domain.topic.FavoriteTopicsRepository
import app.mystery0.nodeflow.domain.topic.ImageShareRepository
import app.mystery0.nodeflow.domain.topic.TopicRepository
import app.mystery0.nodeflow.domain.user.UserRepository
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

val repositoryModule = module {
    single<SearchRepository> { DefaultSearchRepository(get(), get()) }

    single<BrowsingHistoryRepository> { DefaultBrowsingHistoryRepository(get()) }

    single<FavoriteTopicsRepository> {
        FavoriteTopicsRepositoryImpl(get(), get(named(IO_DISPATCHER)))
    }

    single<TopicRepository> {
        TopicRepositoryImpl(get(), get(), get(named(IO_DISPATCHER)))
    }

    single<NodeRepository> {
        NodeRepositoryImpl(get(), get(), get(), get(named(IO_DISPATCHER)))
    }

    single<UserRepository> {
        UserRepositoryImpl(get(), get(), get(named(IO_DISPATCHER)))
    }

    single<SettingsRepository> {
        SettingsRepositoryImpl(get(), get(), get(), get())
    }

    single<AuthRepository> {
        AuthRepositoryImpl(
            sessionStore = get(),
            webAuthRemoteDataSource = get(),
            cookieJar = get(),
            clearMemberTags = get<MemberTagStore>()::clear,
            ioDispatcher = get(named(IO_DISPATCHER)),
        )
    }

    single<AccountOverviewRepository> {
        AccountOverviewRepositoryImpl(get(), get(named(IO_DISPATCHER)))
    }

    single<NotificationRepository> {
        NotificationRepositoryImpl(get(), get(), get(named(IO_DISPATCHER)))
    }

    single {
        MemberTagRemoteDataSource(get(), get())
    }

    single<MemberTagRepository> {
        val remote = get<MemberTagRemoteDataSource>()
        MemberTagRepositoryImpl(
            sessionFlow = get<SessionStore>().session,
            cache = DataStoreMemberTagCache(get()),
            fetchRemoteTags = { remote.fetchMemberTags() },
            updateRemoteTags = { username, tags, avatarUrl ->
                remote.updateMemberTags(username, tags, avatarUrl)
            },
            ioDispatcher = get(named(IO_DISPATCHER)),
        )
    }

    single<ReplyRepository> { ReplyRepositoryImpl(get(), get(named(IO_DISPATCHER))) }
    single<ReplyDraftRepository> { ReplyDraftRepositoryImpl(get(), get(named(IO_DISPATCHER))) }
    single<ImageUploadRepository> {
        ImageUploadRepositoryImpl(
            get<app.mystery0.nodeflow.data.reply.ImageContentReader>(),
            get<app.mystery0.nodeflow.imagehosting.registry.ImageHostRegistry>(),
            get(named(IO_DISPATCHER)),
        )
    }
    single<ImageShareRepository> {
        ImageShareRepositoryImpl(
            imageDownloader = get(),
            cacheDirProvider = { androidContext().cacheDir },
            contentUriProvider = { file ->
                FileProvider.getUriForFile(
                    androidContext(),
                    "${androidContext().packageName}.fileprovider",
                    file,
                ).toString()
            },
            ioDispatcher = get(named(IO_DISPATCHER)),
        )
    }
}

