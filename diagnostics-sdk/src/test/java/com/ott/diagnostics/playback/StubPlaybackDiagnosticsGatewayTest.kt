package com.ott.diagnostics.playback

import com.ott.diagnostics.api.PlaybackEventListener
import com.ott.diagnostics.api.PlayerDiagnosticsAdapter
import com.ott.diagnostics.api.model.EventFilter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StubPlaybackDiagnosticsGatewayTest {

    @Test
    fun `given stub when queries then empty results`() = runTest {
        val gateway = StubPlaybackDiagnosticsGateway()

        assertTrue(gateway.getPlaybackEvents(EventFilter()).isEmpty())
        assertTrue(gateway.getPlaybackSessions(null).isEmpty())
        assertTrue(gateway.getPlaybackErrors(null).isEmpty())
    }

    @Test
    fun `given two adapters when attach second then first unbound`() {
        val gateway = StubPlaybackDiagnosticsGateway()
        val first = RecordingAdapter()
        val second = RecordingAdapter()

        gateway.attachPlayer(first)
        gateway.attachPlayer(second)

        assertEquals(1, first.unbindCount)
        assertEquals(0, second.unbindCount)
    }

    private class RecordingAdapter : PlayerDiagnosticsAdapter {
        var unbindCount = 0

        override fun bind(listener: PlaybackEventListener) = Unit

        override fun unbind() {
            unbindCount++
        }

        override fun getCurrentPositionMs(): Long = 0L

        override fun getBufferedPositionMs(): Long = 0L
    }
}