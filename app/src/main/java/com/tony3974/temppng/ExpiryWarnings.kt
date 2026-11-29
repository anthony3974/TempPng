package com.tony3974.temppng

import java.util.concurrent.TimeUnit

/** Photos due this soon are warned about together, in one notification. */
private val BATCH_MS = TimeUnit.MINUTES.toMillis(5)

/** How long before a photo expires to warn about it: a day, an hour or less, by lifetime. */
fun warningLead(lifetime: Long): Long =
    if (lifetime >= TimeUnit.DAYS.toMillis(7)) {
        TimeUnit.DAYS.toMillis(1)
    } else {
        minOf(TimeUnit.HOURS.toMillis(1), lifetime / 4)
    }

/**
 * The photos (by the time they were taken) to warn about now. Those taken at or before
 * [warnedUpTo] have been warned about already, and expired ones are too late.
 */
fun dueForWarning(takenAt: List<Long>, lifetime: Long, warnedUpTo: Long, now: Long): List<Long> =
    takenAt.filter {
        it > warnedUpTo && it + lifetime > now &&
            it + lifetime - warningLead(lifetime) <= now + BATCH_MS
    }

/** When the next warning should go out, or null if there's nothing left to warn about. */
fun nextWarning(takenAt: List<Long>, lifetime: Long, warnedUpTo: Long, now: Long): Long? =
    takenAt
        .filter { it > warnedUpTo && it + lifetime > now }
        .minOfOrNull { maxOf(now, it + lifetime - warningLead(lifetime)) }
