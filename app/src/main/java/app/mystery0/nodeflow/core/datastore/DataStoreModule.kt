package app.mystery0.nodeflow.core.datastore

import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val dataStoreModule = module {
    single { androidContext().nodeFlowDataStore }
    single { SearchHistoryStore(get()) }

    single {
        SessionStore(get())
    }

    single {
        SettingsStore(androidContext())
    }

    single {
        MemberTagStore(androidContext())
    }
}
