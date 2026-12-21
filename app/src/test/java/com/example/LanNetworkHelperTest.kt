package com.example

import com.example.data.remote.LanNetworkHelper
import com.example.data.remote.LanRouteChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LanNetworkHelperTest {

    @Before
    fun setUp() {
        LanNetworkHelper.clearRouteCacheForTesting()
    }

    @Test
    fun `private LAN hosts qualify for direct Wi-Fi binding`() {
        assertTrue(LanNetworkHelper.isDirectLanBindCandidate("192.168.1.10"))
        assertTrue(LanNetworkHelper.isDirectLanBindCandidate("10.0.0.5"))
        assertTrue(LanNetworkHelper.isDirectLanBindCandidate("172.16.8.9"))
        assertTrue(LanNetworkHelper.isDirectLanBindCandidate("172.31.255.1"))
        assertTrue(LanNetworkHelper.isDirectLanBindCandidate("169.254.12.3"))
        assertTrue(LanNetworkHelper.isDirectLanBindCandidate("nas.local"))
        assertTrue(LanNetworkHelper.isDirectLanBindCandidate("synology.lan"))
        assertTrue(LanNetworkHelper.isDirectLanBindCandidate("nas"))
        assertTrue(LanNetworkHelper.isDirectLanBindCandidate("[fe80::1]"))
    }

    @Test
    fun `tailscale fake-ip loopback and public hosts never bypass VPN`() {
        // Tailscale / CGNAT & MagicDNS
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("100.64.0.1"))
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("100.100.100.200"))
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("100.127.255.254"))
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("my-nas.tailnet.ts.net"))
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("[fd7a:115c:a1e0::1]"))
        assertTrue(LanNetworkHelper.isVpnOverlayHost("100.88.12.34"))
        assertTrue(LanNetworkHelper.isVpnOverlayHost("box.ts.net"))

        // Proxy Fake-IP range (198.18.0.0/15)
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("198.18.0.12"))
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("198.19.255.1"))
        assertTrue(LanNetworkHelper.isVpnOverlayHost("198.18.0.12"))

        // Loopback & public internet
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("localhost"))
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("127.0.0.1"))
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("127.0.0.9"))
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("[::1]"))
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("example.com"))
        assertFalse(LanNetworkHelper.isDirectLanBindCandidate("8.8.8.8"))

        // Self-signed TLS trust helper still treats Tailscale/loopback as local/private
        assertTrue(LanNetworkHelper.isLikelyLanHost("100.88.12.34"))
        assertTrue(LanNetworkHelper.isLikelyLanHost("my-nas.tailnet.ts.net"))
        assertTrue(LanNetworkHelper.isLikelyLanHost("localhost"))
        assertFalse(LanNetworkHelper.isLikelyLanHost("example.com"))
    }

    @Test
    fun `route ordering selects VPN-safe order and remembers winning route per endpoint`() {
        // Public or Tailscale hosts always go over SYSTEM_DEFAULT (VPN)
        assertEquals(
            listOf(LanRouteChoice.SYSTEM_DEFAULT),
            LanNetworkHelper.computeRouteOrder("100.64.10.2", isVpnActive = true, hasLanNetwork = true, cachedChoice = LanRouteChoice.LAN_DIRECT)
        )
        assertEquals(
            listOf(LanRouteChoice.SYSTEM_DEFAULT),
            LanNetworkHelper.computeRouteOrder("example.com", isVpnActive = true, hasLanNetwork = true, cachedChoice = null)
        )

        // No Wi-Fi/Ethernet network available -> SYSTEM_DEFAULT only
        assertEquals(
            listOf(LanRouteChoice.SYSTEM_DEFAULT),
            LanNetworkHelper.computeRouteOrder("192.168.1.10", isVpnActive = true, hasLanNetwork = false, cachedChoice = null)
        )

        // Without VPN: prefer LAN_DIRECT with SYSTEM_DEFAULT fallback
        assertEquals(
            listOf(LanRouteChoice.LAN_DIRECT, LanRouteChoice.SYSTEM_DEFAULT),
            LanNetworkHelper.computeRouteOrder("192.168.1.10", isVpnActive = false, hasLanNetwork = true, cachedChoice = LanRouteChoice.SYSTEM_DEFAULT)
        )

        // With VPN + uncached: try LAN_DIRECT first (fast probe), then SYSTEM_DEFAULT
        assertEquals(
            listOf(LanRouteChoice.LAN_DIRECT, LanRouteChoice.SYSTEM_DEFAULT),
            LanNetworkHelper.computeRouteOrder("192.168.50.10", isVpnActive = true, hasLanNetwork = true, cachedChoice = null)
        )

        // With VPN + cached SYSTEM_DEFAULT (e.g. strict VPN or remote subnet): go straight to SYSTEM_DEFAULT
        assertEquals(
            listOf(LanRouteChoice.SYSTEM_DEFAULT, LanRouteChoice.LAN_DIRECT),
            LanNetworkHelper.computeRouteOrder("192.168.50.10", isVpnActive = true, hasLanNetwork = true, cachedChoice = LanRouteChoice.SYSTEM_DEFAULT)
        )

        // With VPN + cached LAN_DIRECT (home Wi-Fi with proxy bypass): stay on fast LAN_DIRECT
        assertEquals(
            listOf(LanRouteChoice.LAN_DIRECT, LanRouteChoice.SYSTEM_DEFAULT),
            LanNetworkHelper.computeRouteOrder("192.168.1.10", isVpnActive = true, hasLanNetwork = true, cachedChoice = LanRouteChoice.LAN_DIRECT)
        )

        // Route cache stores only direct LAN candidates
        LanNetworkHelper.recordRouteSuccess("192.168.50.10", 445, LanRouteChoice.SYSTEM_DEFAULT)
        assertEquals(LanRouteChoice.SYSTEM_DEFAULT, LanNetworkHelper.getCachedRoute("192.168.50.10", 445))

        LanNetworkHelper.recordRouteSuccess("100.64.0.1", 445, LanRouteChoice.LAN_DIRECT)
        assertNull(LanNetworkHelper.getCachedRoute("100.64.0.1", 445))
    }

    @Test
    fun `ip literal detection avoids unnecessary DNS lookups`() {
        assertTrue(LanNetworkHelper.isIpLiteral("192.168.1.10"))
        assertTrue(LanNetworkHelper.isIpLiteral("100.64.0.1"))
        assertTrue(LanNetworkHelper.isIpLiteral("[fe80::1]"))
        assertFalse(LanNetworkHelper.isIpLiteral("nas.local"))
        assertFalse(LanNetworkHelper.isIpLiteral("synology"))
        assertFalse(LanNetworkHelper.isIpLiteral("192.168.1.999"))
    }
}
