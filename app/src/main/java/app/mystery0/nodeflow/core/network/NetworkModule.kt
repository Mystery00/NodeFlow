package app.mystery0.nodeflow.core.network

import java.util.concurrent.TimeUnit
import android.content.Context
import android.net.ConnectivityManager
import app.mystery0.nodeflow.core.network.ech.AndroidEchNetwork
import app.mystery0.nodeflow.core.network.ech.EchNetwork
import app.mystery0.nodeflow.core.network.ech.EchRouting
import app.mystery0.nodeflow.domain.settings.EchConnection
import app.mystery0.nodeflow.BuildConfig
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.koin.core.qualifier.named
import org.koin.dsl.module
import retrofit2.Retrofit

val networkModule = module {
    // 第三方搜索不继承主站客户端的会话、认证或路由。
    single(named("sov2exClient")) {
        val logging = HttpLoggingInterceptor().apply {
            redactQueryParams("q", "node", "username")
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    single {
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }

    single {
        AuthInterceptor(get(), get())
    }

    single<V2exCookieStorage> {
        EncryptedV2exCookieStorage(get())
    }

    single {
        V2exCookieJar(get())
    }

    single { get<Context>().getSystemService(ConnectivityManager::class.java) }
    single<EchNetwork> { AndroidEchNetwork(get()) }
    single { EchRouting(get(), get()) }
    single<EchConnection> { get<EchRouting>() }

    single {
        UserAgentInterceptor()
    }

    single {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            redactQueryParams("once")
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
        OkHttpClient.Builder()
            .cookieJar(get<V2exCookieJar>())
            .addInterceptor(get<EchRouting>())
            .addInterceptor(get<UserAgentInterceptor>())
            .addInterceptor(get<AuthInterceptor>())
            .addInterceptor(loggingInterceptor)
            .build()
    }

    single {
        Retrofit.Builder()
            .baseUrl("https://www.v2ex.com/")
            .client(get<OkHttpClient>())
            .build()
    }

    single {
        get<Retrofit>().create(V2exRawApi::class.java)
    }

    single {
        Retrofit.Builder()
            .baseUrl("https://www.v2ex.com/")
            .client(get(named("v2exWriteClient")))
            .build()
            .create(V2exThankApi::class.java)
    }

    single(named("v2exWriteClient")) {
        get<OkHttpClient>().newBuilder()
            .retryOnConnectionFailure(false)
            .build()
    }

    single {
        Retrofit.Builder()
            .baseUrl("https://www.v2ex.com/")
            .client(get(named("v2exWriteClient")))
            .build()
            .create(V2exWriteApi::class.java)
    }
}
