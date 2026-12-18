package com.ventouxlabs.netlens.core.scan.di

import com.ventouxlabs.netlens.core.scan.DeviceInventoryRepository
import com.ventouxlabs.netlens.core.scan.AutoMergeSetting
import com.ventouxlabs.netlens.core.scan.DefaultAutoMergeSetting
import com.ventouxlabs.netlens.core.scan.DeviceInventoryRepositoryImpl
import com.ventouxlabs.netlens.core.scan.NewDeviceNotifier
import com.ventouxlabs.netlens.core.scan.NewDeviceNotifierImpl
import com.ventouxlabs.netlens.core.scan.engine.ArpTableReader
import com.ventouxlabs.netlens.core.scan.engine.ArpTableReaderImpl
import com.ventouxlabs.netlens.core.scan.engine.DeviceDiscoveryPipeline
import com.ventouxlabs.netlens.core.scan.engine.DeviceDiscoveryPipelineImpl
import com.ventouxlabs.netlens.core.scan.engine.DeviceFingerprinter
import com.ventouxlabs.netlens.core.scan.engine.DeviceFingerprinterImpl
import com.ventouxlabs.netlens.core.scan.engine.LanMdnsScanner
import com.ventouxlabs.netlens.core.scan.engine.LanMdnsScannerImpl
import com.ventouxlabs.netlens.core.scan.engine.LanNetworkBinder
import com.ventouxlabs.netlens.core.scan.engine.LanNetworkBinderImpl
import com.ventouxlabs.netlens.core.scan.engine.NetBiosProber
import com.ventouxlabs.netlens.core.scan.engine.NetBiosProberImpl
import com.ventouxlabs.netlens.core.scan.engine.PortScanner
import com.ventouxlabs.netlens.core.scan.engine.PortScannerImpl
import com.ventouxlabs.netlens.core.scan.engine.SsdpScanner
import com.ventouxlabs.netlens.core.scan.engine.SsdpScannerImpl
import com.ventouxlabs.netlens.core.scan.engine.SubnetScanner
import com.ventouxlabs.netlens.core.scan.engine.SubnetScannerImpl
import com.ventouxlabs.netlens.core.scan.network.AndroidNetworkLinkReader
import com.ventouxlabs.netlens.core.scan.network.AndroidGatewayLocator
import com.ventouxlabs.netlens.core.scan.network.GatewayIdentityProbe
import com.ventouxlabs.netlens.core.scan.network.GatewayIdentityProbeImpl
import com.ventouxlabs.netlens.core.scan.network.GatewayLocator
import com.ventouxlabs.netlens.core.scan.network.NetworkIdentity
import com.ventouxlabs.netlens.core.scan.network.NetworkLinkReader
import com.ventouxlabs.netlens.core.scan.network.NetworkIdentityImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ScanModule {

    @Binds
    @Singleton
    abstract fun bindNetworkLinkReader(impl: AndroidNetworkLinkReader): NetworkLinkReader

    @Binds
    @Singleton
    abstract fun bindNetworkIdentity(impl: NetworkIdentityImpl): NetworkIdentity

    @Binds
    abstract fun bindGatewayLocator(impl: AndroidGatewayLocator): GatewayLocator

    @Binds
    abstract fun bindGatewayIdentityProbe(impl: GatewayIdentityProbeImpl): GatewayIdentityProbe

    @Binds
    @Singleton
    abstract fun bindSubnetScanner(impl: SubnetScannerImpl): SubnetScanner

    @Binds
    @Singleton
    abstract fun bindLanNetworkBinder(impl: LanNetworkBinderImpl): LanNetworkBinder

    @Binds
    @Singleton
    abstract fun bindLanMdnsScanner(impl: LanMdnsScannerImpl): LanMdnsScanner

    @Binds
    @Singleton
    abstract fun bindSsdpScanner(impl: SsdpScannerImpl): SsdpScanner

    @Binds
    @Singleton
    abstract fun bindNetBiosProber(impl: NetBiosProberImpl): NetBiosProber

    @Binds
    @Singleton
    abstract fun bindArpTableReader(impl: ArpTableReaderImpl): ArpTableReader

    @Binds
    @Singleton
    abstract fun bindDeviceFingerprinter(impl: DeviceFingerprinterImpl): DeviceFingerprinter

    @Binds
    @Singleton
    abstract fun bindNewDeviceNotifier(impl: NewDeviceNotifierImpl): NewDeviceNotifier

    @Binds
    @Singleton
    abstract fun bindDeviceInventoryRepository(
        impl: DeviceInventoryRepositoryImpl,
    ): DeviceInventoryRepository

    @Binds
    @Singleton
    abstract fun bindAutoMergeSetting(impl: DefaultAutoMergeSetting): AutoMergeSetting

    @Binds
    abstract fun bindDeviceDiscoveryPipeline(impl: DeviceDiscoveryPipelineImpl): DeviceDiscoveryPipeline

    @Binds
    abstract fun bindPortScanner(impl: PortScannerImpl): PortScanner
}
