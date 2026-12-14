package com.ventouxlabs.netlens.core.iperf

import android.app.Application
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.net.InetAddress

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [29])
class ConnectivityLanNetworkSourceTest {
    private val connectivity = ApplicationProvider.getApplicationContext<Application>()
        .getSystemService(ConnectivityManager::class.java)
    private val source = ConnectivityLanNetworkSource(connectivity)

    @Before
    fun noNetworks() {
        shadowOf(connectivity).clearAllNetworks()
    }

    @Test
    fun `without a Wi-Fi network there are no subnets and no handle`() {
        val mobile = network(ConnectivityManager.TYPE_MOBILE, listOf(NetworkCapabilities.TRANSPORT_CELLULAR), "10.20.30.40" to 24)
        makeDefault(ConnectivityManager.TYPE_MOBILE)

        assertEquals(LanSnapshot(LanNetworkState(emptyList(), defaultNetworkIsVpn = false), 0L), source.snapshot())
        assertEquals(1, connectivity.allNetworks.count { it == mobile })
    }

    @Test
    fun `reports the Wi-Fi IPv4 subnets and handle, skipping IPv6`() {
        val wifi = network(
            ConnectivityManager.TYPE_WIFI,
            listOf(NetworkCapabilities.TRANSPORT_WIFI),
            "fe80::1" to 64,
            "192.168.1.245" to 24,
        )
        makeDefault(ConnectivityManager.TYPE_WIFI)

        val snapshot = source.snapshot()

        // Packed the same way the policy packs the typed target, high bit included.
        assertEquals(listOf(LinkSubnet(ip("192.168.1.245"), 24)), snapshot.state.wifiSubnets)
        assertEquals(wifi.networkHandle, snapshot.wifiNetworkHandle)
        assertEquals(false, snapshot.state.defaultNetworkIsVpn)
    }

    @Test
    fun `a Wi-Fi link with only IPv6 has nothing to bind to`() {
        network(ConnectivityManager.TYPE_WIFI, listOf(NetworkCapabilities.TRANSPORT_WIFI), "fe80::1" to 64)
        makeDefault(ConnectivityManager.TYPE_WIFI)

        val snapshot = source.snapshot()

        assertEquals(emptyList<LinkSubnet>(), snapshot.state.wifiSubnets)
        assertEquals(0L, snapshot.wifiNetworkHandle)
    }

    @Test
    fun `a default VPN is reported, and its Wi-Fi transport is not taken for the Wi-Fi link`() {
        // A VPN over Wi-Fi carries both transports; its tunnel address must not count as the LAN.
        val vpn = network(
            ConnectivityManager.TYPE_VPN,
            listOf(NetworkCapabilities.TRANSPORT_VPN, NetworkCapabilities.TRANSPORT_WIFI),
            "100.64.0.2" to 32,
        )
        val wifi = network(ConnectivityManager.TYPE_WIFI, listOf(NetworkCapabilities.TRANSPORT_WIFI), "10.0.0.7" to 16)
        makeDefault(ConnectivityManager.TYPE_VPN)
        // Unless the VPN comes first, picking the first Wi-Fi transport would pass this test too.
        assertEquals(vpn, connectivity.allNetworks.first())

        val snapshot = source.snapshot()

        assertEquals(true, snapshot.state.defaultNetworkIsVpn)
        assertEquals(listOf(LinkSubnet(ip("10.0.0.7"), 16)), snapshot.state.wifiSubnets)
        assertEquals(wifi.networkHandle, snapshot.wifiNetworkHandle)
    }

    private fun ip(text: String) = LanTargetPolicy.parseIpv4(text)!!

    /** Robolectric resolves the default network by matching its netId to the active NetworkInfo's type. */
    private fun network(type: Int, transports: List<Int>, vararg addresses: Pair<String, Int>): Network {
        val network = ShadowNetwork.newInstance(type)
        val shadow = shadowOf(connectivity)
        shadow.addNetwork(network, info(type))

        val capabilities = ShadowNetworkCapabilities.newInstance()
        transports.forEach { shadowOf(capabilities).addTransportType(it) }
        shadow.setNetworkCapabilities(network, capabilities)

        val properties = ReflectionHelpers.callConstructor(LinkProperties::class.java)
        for ((host, prefix) in addresses) {
            val link = ReflectionHelpers.callConstructor(
                LinkAddress::class.java,
                ClassParameter.from(InetAddress::class.java, InetAddress.getByName(host)),
                ClassParameter.from(Int::class.javaPrimitiveType!!, prefix),
            )
            ReflectionHelpers.callInstanceMethod<Boolean>(properties, "addLinkAddress", ClassParameter.from(LinkAddress::class.java, link))
        }
        shadow.setLinkProperties(network, properties)
        return network
    }

    private fun makeDefault(type: Int) = shadowOf(connectivity).setActiveNetworkInfo(info(type))

    private fun info(type: Int): NetworkInfo =
        ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED, type, 0, true, NetworkInfo.State.CONNECTED)
}
