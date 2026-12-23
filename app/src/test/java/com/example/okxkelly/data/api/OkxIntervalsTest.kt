package com.example.okxkelly.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OkxIntervalsTest {
    @Test
    fun supportsCommonFixedOkxIntervals() {
        assertEquals(60_000L, OkxIntervals.intervalMillis("1m"))
        assertEquals(30L * 60_000L, OkxIntervals.intervalMillis("30m"))
        assertEquals(4L * 60L * 60_000L, OkxIntervals.intervalMillis("4H"))
        assertEquals(24L * 60L * 60_000L, OkxIntervals.intervalMillis("1D"))
        assertEquals(7L * 24L * 60L * 60_000L, OkxIntervals.intervalMillis("1W"))
        assertNull(OkxIntervals.intervalMillis("1M"))
        assertNull(OkxIntervals.intervalMillis("0m"))
    }
}
