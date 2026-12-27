package app.mystery0.nodeflow.domain

import app.mystery0.nodeflow.domain.search.SearchTopicsPagingUseCase
import app.mystery0.nodeflow.domain.search.ObserveSearchHistoryUseCase
import app.mystery0.nodeflow.domain.search.RecordSearchQueryUseCase
import app.mystery0.nodeflow.domain.search.RemoveSearchQueryUseCase
import app.mystery0.nodeflow.domain.search.ClearSearchHistoryUseCase
import app.mystery0.nodeflow.domain.account.CheckInUseCase
import app.mystery0.nodeflow.domain.account.GetAccountOverviewUseCase
import app.mystery0.nodeflow.domain.auth.ObserveAuthSessionUseCase
import app.mystery0.nodeflow.domain.history.ClearBrowsingHistoryUseCase
import app.mystery0.nodeflow.domain.history.ObserveBrowsingHistoryCountUseCase
import app.mystery0.nodeflow.domain.history.ObserveBrowsingHistoryUseCase
import app.mystery0.nodeflow.domain.history.RecordBrowsingHistoryUseCase
import app.mystery0.nodeflow.domain.history.RemoveBrowsingHistoryItemUseCase
import app.mystery0.nodeflow.domain.membertag.ObserveMemberTagSyncedAtUseCase
import app.mystery0.nodeflow.domain.membertag.ObserveMemberTagsUseCase
import app.mystery0.nodeflow.domain.membertag.RefreshMemberTagsUseCase
import app.mystery0.nodeflow.domain.membertag.UpdateMemberTagsForUserUseCase
import app.mystery0.nodeflow.domain.node.BlockNodeUseCase
import app.mystery0.nodeflow.domain.node.GetNodePlanesUseCase
import app.mystery0.nodeflow.domain.node.GetNodeTopicsPagingUseCase
import app.mystery0.nodeflow.domain.node.GetNodeUseCase
import app.mystery0.nodeflow.domain.notification.ObserveUnreadNotificationCountUseCase
import app.mystery0.nodeflow.domain.reply.AddReplyDraftImageUseCase
import app.mystery0.nodeflow.domain.reply.ClearReplyDraftUseCase
import app.mystery0.nodeflow.domain.reply.CreateReplyUseCase
import app.mystery0.nodeflow.domain.reply.GetReplyConstraintsUseCase
import app.mystery0.nodeflow.domain.reply.LoadReplyDraftUseCase
import app.mystery0.nodeflow.domain.reply.SaveReplyDraftUseCase
import app.mystery0.nodeflow.domain.reply.UploadImageUseCase
import app.mystery0.nodeflow.domain.settings.ClearCacheUseCase
import app.mystery0.nodeflow.domain.settings.ObserveSettingsUseCase
import app.mystery0.nodeflow.domain.settings.UpdateSettingsUseCase
import app.mystery0.nodeflow.domain.topic.GetFavoriteTopicsPagingUseCase
import app.mystery0.nodeflow.domain.topic.GetLatestTopicsPagingUseCase
import app.mystery0.nodeflow.domain.topic.GetTopicDetailUseCase
import app.mystery0.nodeflow.domain.topic.PrepareImageShareUseCase
import app.mystery0.nodeflow.domain.topic.SetFavoriteUseCase
import app.mystery0.nodeflow.domain.topic.ThankReplyUseCase
import app.mystery0.nodeflow.domain.topic.ThankTopicUseCase
import app.mystery0.nodeflow.domain.user.GetUserProfileUseCase
import app.mystery0.nodeflow.domain.user.GetUserRecentActivityUseCase
import org.koin.dsl.module

val domainModule = module {
    factory { SearchTopicsPagingUseCase(get()) }
    factory { ObserveSearchHistoryUseCase(get()) }
    factory { RecordSearchQueryUseCase(get()) }
    factory { RemoveSearchQueryUseCase(get()) }
    factory { ClearSearchHistoryUseCase(get()) }

    factory { ObserveBrowsingHistoryUseCase(get()) }
    factory { ObserveBrowsingHistoryCountUseCase(get()) }
    factory { RecordBrowsingHistoryUseCase(get()) }
    factory { RemoveBrowsingHistoryItemUseCase(get()) }
    factory { ClearBrowsingHistoryUseCase(get()) }

    factory { ObserveUnreadNotificationCountUseCase(get()) }
    factory { GetFavoriteTopicsPagingUseCase(get()) }

    factory {
        GetLatestTopicsPagingUseCase(get())
    }

    factory {
        GetTopicDetailUseCase(get())
    }

    factory {
        SetFavoriteUseCase(get())
    }

    factory { PrepareImageShareUseCase(get()) }

    factory { ThankTopicUseCase(get()) }
    factory { ThankReplyUseCase(get()) }

    factory {
        GetNodeUseCase(get())
    }

    factory {
        GetNodePlanesUseCase(get())
    }

    factory {
        GetNodeTopicsPagingUseCase(get())
    }

    factory {
        BlockNodeUseCase(get())
    }

    factory {
        GetUserProfileUseCase(get())
    }

    factory {
        GetUserRecentActivityUseCase(get())
    }

    factory {
        GetAccountOverviewUseCase(get())
    }

    factory {
        CheckInUseCase(get())
    }

    factory {
        ObserveSettingsUseCase(get())
    }

    factory {
        UpdateSettingsUseCase(get())
    }

    factory {
        ClearCacheUseCase(get())
    }

    factory {
        ObserveAuthSessionUseCase(get())
    }

    factory {
        ObserveMemberTagsUseCase(get())
    }

    factory {
        ObserveMemberTagSyncedAtUseCase(get())
    }

    factory {
        RefreshMemberTagsUseCase(get())
    }

    factory {
        UpdateMemberTagsForUserUseCase(get())
    }

    factory { GetReplyConstraintsUseCase(get()) }
    factory { CreateReplyUseCase(get()) }
    factory { UploadImageUseCase(get()) }
    factory { LoadReplyDraftUseCase(get()) }
    factory { SaveReplyDraftUseCase(get()) }
    factory { AddReplyDraftImageUseCase(get()) }
    factory { ClearReplyDraftUseCase(get()) }
}
