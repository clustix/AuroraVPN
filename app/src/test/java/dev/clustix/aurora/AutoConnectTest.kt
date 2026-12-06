package dev.clustix.aurora

import dev.clustix.aurora.data.Preferences
import dev.clustix.aurora.data.TunnelStatus
import dev.clustix.aurora.vpn.shouldAutoConnect
import dev.clustix.aurora.vpn.AutoConnectionAction
import dev.clustix.aurora.vpn.AutoConnectionPolicy
import org.junit.Assert.*
import org.junit.Test

class AutoConnectTest {
    @Test fun selectedAppsOnly() {
        val p = Preferences(autoApps = setOf("example.video"))
        assertTrue(p.shouldAutoConnect("example.video"))
        assertFalse(p.shouldAutoConnect("example.other"))
        assertFalse(Preferences().shouldAutoConnect("example.video"))
    }
    @Test fun respectsSplitTunnel() {
        val p = Preferences(autoApps = setOf("example.video"))
        assertFalse(p.copy(splitMode = "only").shouldAutoConnect("example.video"))
        assertTrue(p.copy(splitMode = "only", splitApps = setOf("example.video")).shouldAutoConnect("example.video"))
        assertFalse(p.copy(splitMode = "except", splitApps = setOf("example.video")).shouldAutoConnect("example.video"))
    }
    @Test fun autoSessionStopsOnlyAfterGraceOutsideSelectedApps() {
        val p = AutoConnectionPolicy()
        assertEquals(AutoConnectionAction.Start, p.evaluate(0, true, true, TunnelStatus.Disconnected, false, true, true))
        assertEquals(AutoConnectionAction.None, p.evaluate(500, false, true, TunnelStatus.Connected, true, true, true))
        assertEquals(AutoConnectionAction.None, p.evaluate(2500, true, true, TunnelStatus.Connected, true, true, true))
        assertEquals(AutoConnectionAction.None, p.evaluate(3000, false, true, TunnelStatus.Connected, true, true, true))
        assertEquals(AutoConnectionAction.None, p.evaluate(5999, false, false, TunnelStatus.Connected, true, true, true))
        assertEquals(AutoConnectionAction.Stop, p.evaluate(6000, false, false, TunnelStatus.Connected, true, true, true))
    }
    @Test fun manualSessionAndDisabledExitOptionNeverStop() {
        val p = AutoConnectionPolicy()
        for (now in listOf(0L, 5000L, 20000L)) {
            assertEquals(AutoConnectionAction.None, p.evaluate(now, false, false, TunnelStatus.Connected, false, true, true))
            assertEquals(AutoConnectionAction.None, p.evaluate(now, false, false, TunnelStatus.Connected, true, false, true))
        }
    }
    @Test fun exitCanCancelConnectingAndReentryWaitsForDisconnect() {
        val p = AutoConnectionPolicy()
        assertEquals(AutoConnectionAction.Start, p.evaluate(0, true, true, TunnelStatus.Disconnected, false, true, true))
        assertEquals(AutoConnectionAction.None, p.evaluate(1000, false, true, TunnelStatus.Connecting, true, true, true))
        assertEquals(AutoConnectionAction.Stop, p.evaluate(4000, false, false, TunnelStatus.Connecting, true, true, true))
        assertEquals(AutoConnectionAction.None, p.evaluate(4100, true, true, TunnelStatus.Disconnecting, true, true, true))
        assertEquals(AutoConnectionAction.Start, p.evaluate(5000, true, false, TunnelStatus.Disconnected, false, true, true))
    }
    @Test fun manualStopWhileRemainingInSelectedAppDoesNotReconnect() {
        val p = AutoConnectionPolicy()
        assertEquals(AutoConnectionAction.Start, p.evaluate(0, true, true, TunnelStatus.Disconnected, false, true, true))
        assertEquals(AutoConnectionAction.None, p.evaluate(1000, true, false, TunnelStatus.Connected, true, true, true))
        assertEquals(AutoConnectionAction.None, p.evaluate(2000, true, false, TunnelStatus.Disconnecting, true, true, true))
        assertEquals(AutoConnectionAction.None, p.evaluate(3000, true, false, TunnelStatus.Disconnected, false, true, true))
    }
}
