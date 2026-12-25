package com.ventouxlabs.netlens.feature.ipinfo.di

import android.content.Context
import android.net.ConnectivityManager
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import com.ventouxlabs.netlens.feature.ipinfo.data.ActiveNetwork
import com.ventouxlabs.netlens.feature.ipinfo.data.IpInfoRepository
import com.ventouxlabs.netlens.feature.ipinfo.data.IpInfoRepositoryImpl
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IpInfoHttpClient

@Module
@InstallIn(SingletonComponent::class)
abstract class IpInfoBindsModule {

    @Binds
    @Singleton
    abstract fun bindIpInfoRepository(
        impl: IpInfoRepositoryImpl,
    ): IpInfoRepository
}

@Module
@InstallIn(SingletonComponent::class)
object IpInfoProvidesModule {

    private const val TIMEOUT_MS = 10_000L

    @Provides
    fun provideActiveNetwork(@ApplicationContext context: Context): ActiveNetwork {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        return ActiveNetwork { connectivity.activeNetwork?.networkHandle }
    }

    // SSRF note: unlike feature/httptester's HttpRequesterImpl, this client is left with Ktor's
    // default auto-follow-redirects behavior. Both current call sites (IpInfoRepositoryImpl,
    // ReputationClient) only ever request fixed, hardcoded hosts (ipinfo.io, v6.ipinfo.io, api.abuseipdb.com);
    // the only user-derived value passed through this client is a query-string parameter, never
    // part of the request URL/host. If a future call site routes a user-supplied URL or host
    // through this client, disable followRedirects and re-validate each hop via SsrfGuard first,
    // mirroring HttpRequesterImpl.kt's configureSecureDefaults().
    @Provides
    @Singleton
    @IpInfoHttpClient
    fun provideHttpClient(): HttpClient = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                },
            )
        }
        install(HttpTimeout) {
            connectTimeoutMillis = TIMEOUT_MS
            requestTimeoutMillis = TIMEOUT_MS
        }
    }
}
