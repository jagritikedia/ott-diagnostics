package com.ott.diagnostics.api

import com.ott.diagnostics.api.model.PlaybackEventType
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackEventTypeTest {

    @Test
    fun `given enum when counted then ten mandatory events exist`() {
        assertEquals(10, PlaybackEventType.entries.size)
    }
}