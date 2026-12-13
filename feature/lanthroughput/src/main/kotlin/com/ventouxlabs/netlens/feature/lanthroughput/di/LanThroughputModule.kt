package com.ventouxlabs.netlens.feature.lanthroughput.di

import android.content.Context
import android.net.ConnectivityManager
import com.ventouxlabs.netlens.core.iperf.ConnectivityLanNetworkSource
import com.ventouxlabs.netlens.core.iperf.LanNetworkSource
import com.ventouxlabs.netlens.core.iperf.ThroughputEngine
import com.ventouxlabs.netlens.core.iperf.ThroughputRunner
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LanThroughputModule {

    @Provides
    fun provideLanNetworkSource(@ApplicationContext context: Context): LanNetworkSource =
        ConnectivityLanNetworkSource(context.getSystemService(ConnectivityManager::class.java))

    // One engine for the whole app: the native session is global, so its single-run guard must be too.
    @Provides
    @Singleton
    fun provideThroughputRunner(networks: LanNetworkSource): ThroughputRunner = ThroughputEngine(networks)
}
