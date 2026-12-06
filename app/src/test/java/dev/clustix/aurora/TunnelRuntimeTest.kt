package dev.clustix.aurora

import dev.clustix.aurora.data.TunnelStatus
import dev.clustix.aurora.vpn.TunnelRuntime
import org.junit.Assert.*
import org.junit.Test

class TunnelRuntimeTest {
    @Test fun lateConnectedStateCannotOverwriteStopping() {
        try {
            TunnelRuntime.status(TunnelStatus.Connecting)
            assertTrue(TunnelRuntime.transition(TunnelStatus.Connecting, TunnelStatus.Disconnecting))
            assertFalse(TunnelRuntime.transition(TunnelStatus.Connecting, TunnelStatus.Connected))
            assertEquals(TunnelStatus.Disconnecting, TunnelRuntime.status.value)
        } finally { TunnelRuntime.status(TunnelStatus.Disconnected) }
    }
}
