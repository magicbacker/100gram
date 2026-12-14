package org.hundredgram

import org.hundredgram.features.applock.AppLock
import org.hundredgram.features.icebox.Icebox
import org.hundredgram.features.soberlock.SoberLock
import org.hundredgram.features.update.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {

    @Test
    fun versionComparison() {
        assertTrue(Updater.isNewer("1.1.2", "1.1.1"))
        assertTrue(Updater.isNewer("1.10.0", "1.9.3"))
        assertTrue(Updater.isNewer("2.0", "1.99.99"))
        assertFalse(Updater.isNewer("1.1.1", "1.1.1"))
        assertFalse(Updater.isNewer("1.1", "1.1.0"))
        assertFalse(Updater.isNewer("1.0.9", "1.1.0"))
    }

    @Test
    fun pinLockoutGrowsAndIsCapped() {
        for (failures in 0..4) assertEquals(0L, AppLock.lockoutFor(failures))
        assertEquals(30_000L, AppLock.lockoutFor(5))
        assertEquals(60_000L, AppLock.lockoutFor(6))
        assertEquals(120_000L, AppLock.lockoutFor(7))
        assertEquals(60 * 60_000L, AppLock.lockoutFor(12))
        assertEquals(60 * 60_000L, AppLock.lockoutFor(1000))
    }

    @Test
    fun soberWindowCrossingMidnight() {
        val start = 23 * 60
        val end = 7 * 60
        assertTrue(SoberLock.isWithin(23 * 60 + 30, start, end))
        assertTrue(SoberLock.isWithin(3 * 60, start, end))
        assertFalse(SoberLock.isWithin(7 * 60, start, end))
        assertFalse(SoberLock.isWithin(12 * 60, start, end))
        assertTrue(SoberLock.isWithin(10 * 60, 9 * 60, 18 * 60))
        assertFalse(SoberLock.isWithin(10 * 60, 10 * 60, 10 * 60))
    }

    @Test
    fun iceDurations() {
        assertEquals(45_000L, Icebox.parseDuration("45s"))
        assertEquals(30 * 60_000L, Icebox.parseDuration("30m"))
        assertEquals(2 * 3_600_000L, Icebox.parseDuration("2h"))
        assertEquals(86_400_000L, Icebox.parseDuration("1д"))
        assertEquals(3 * 3_600_000L, Icebox.parseDuration(" 3 Ч "))
        assertNull(Icebox.parseDuration("2w"))
        assertNull(Icebox.parseDuration("h"))
        assertNull(Icebox.parseDuration("12345h"))
    }
}
