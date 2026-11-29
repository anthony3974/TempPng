package com.tony3974.temppng

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PhotoStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val day = PhotoStore.LIFETIME_MS
    private val now = 1_800_000_000_000L

    private fun store() = PhotoStore(File(folder.root, "photos"))

    private fun PhotoStore.take(takenAt: Long): File {
        val part = newPartFile(takenAt)
        part.writeText("jpeg")
        assertTrue(keep(part))
        return File(part.parentFile, "$takenAt.jpg")
    }

    @Test
    fun lifetimeIs24Hours() {
        assertEquals(24L * 60 * 60 * 1000, day)
    }

    @Test
    fun listsNewestFirstAndSkipsHalfWrittenFiles() {
        val store = store()
        store.take(now - 2000)
        store.take(now - 1000)
        store.newPartFile(now).writeText("half")

        assertEquals(listOf(now - 1000, now - 2000), store.list().map { it.takenAt })
    }

    @Test
    fun deletesAPhotoOnceItIs24HoursOld() {
        val store = store()
        val expired = store.take(now - day)
        val almost = store.take(now - day + 1)

        store.deleteExpired(now)

        assertFalse(expired.exists())
        assertTrue(almost.exists())
    }

    @Test
    fun ageComesFromTheNameNotTheFileDate() {
        val store = store()
        val old = store.take(now - 2 * day)
        old.setLastModified(now)

        store.deleteExpired(now)

        assertFalse(old.exists())
    }

    @Test
    fun clearsOldHalfWrittenFilesButNotFreshOnes() {
        val store = store()
        val stale = store.newPartFile(now - 60 * 60 * 1000).apply { writeText("half") }
        val fresh = store.newPartFile(now - 1000).apply { writeText("half") }

        store.deleteExpired(now)

        assertFalse(stale.exists())
        assertTrue(fresh.exists())
    }

    @Test
    fun emptyBeforeTheFirstPhoto() {
        val store = store()
        store.deleteExpired(now)
        assertTrue(store.list().isEmpty())
    }

    @Test
    fun labelsTheTimeLeft() {
        assertEquals("24h 0m left", timeLeftLabel(day - 1))
        assertEquals("1h 0m left", timeLeftLabel(60 * 60 * 1000))
        assertEquals("59m left", timeLeftLabel(59 * 60 * 1000))
        assertEquals("1m left", timeLeftLabel(1))
        assertEquals("0m left", timeLeftLabel(-5))
    }
}
