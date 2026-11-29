package com.tony3974.temppng

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExpiryWarningsTest {
    private val minute = 60_000L
    private val hour = 60 * minute
    private val day = 24 * hour
    private val now = 1_800_000_000_000L

    @Test
    fun theWarningComesSoonerForLongerLifetimes() {
        assertEquals(15 * minute, warningLead(hour))
        assertEquals(hour, warningLead(6 * hour))
        assertEquals(hour, warningLead(5 * day))
        assertEquals(day, warningLead(7 * day))
        assertEquals(day, warningLead(30 * day))
    }

    @Test
    fun schedulesForTheOldestPhotoNotYetWarnedAbout() {
        val taken = listOf(now - 2 * hour, now - hour)

        assertEquals(now + 21 * hour, nextWarning(taken, day, 0, now))
        assertEquals(now + 22 * hour, nextWarning(taken, day, now - 2 * hour, now))
        assertNull(nextWarning(taken, day, now - hour, now))
    }

    @Test
    fun anOverdueWarningGoesOutNow() {
        assertEquals(now, nextWarning(listOf(now - day + 5 * minute), day, 0, now))
    }

    @Test
    fun expiredPhotosAreTooLateToWarnAbout() {
        val taken = listOf(now - day)

        assertNull(nextWarning(taken, day, 0, now))
        assertEquals(emptyList<Long>(), dueForWarning(taken, day, 0, now))
    }

    @Test
    fun photosDueWithinAFewMinutesShareOneWarning() {
        val due = now - day + hour
        val soon = due + 4 * minute
        val later = due + 10 * minute

        assertEquals(listOf(due, soon), dueForWarning(listOf(due, soon, later), day, 0, now))
        assertEquals(listOf(soon), dueForWarning(listOf(due, soon), day, due, now))
    }
}
