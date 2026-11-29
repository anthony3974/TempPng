package com.tony3974.temppng

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PhotoStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val day = Lifetime.Day1.millis
    private val now = 1_800_000_000_000L

    private fun directory() = File(folder.root, "photos")

    private fun store() = PhotoStore(directory())

    private fun PhotoStore.take(takenAt: Long): File {
        val part = newPartFile(takenAt)
        part.writeText("jpeg")
        assertTrue(keep(part))
        return File(part.parentFile, "$takenAt.jpg")
    }

    @Test
    fun aNewInstallKeepsPhotosFor24Hours() {
        assertEquals(24L * 60 * 60 * 1000, AppSettings().lifetime.millis)
    }

    @Test
    fun lifetimesGoUpToThirtyDays() {
        val times = Lifetime.entries.map { it.millis }
        assertEquals(times.sorted(), times)
        assertEquals(30L * 24 * 60 * 60 * 1000, times.last())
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
    fun aPhotoExpiresOnceItReachesItsLifetime() {
        val store = store()
        store.take(now - day)
        store.take(now - day + 1)

        assertEquals(listOf(now - day), store.expired(now, day).map { it.takenAt })
        assertTrue(store.expired(now, Lifetime.Days2.millis).isEmpty())
        assertEquals(2, store.expired(now, Lifetime.Hour1.millis).size)
    }

    @Test
    fun ageComesFromTheNameNotTheFileDate() {
        val store = store()
        store.take(now - 2 * day).setLastModified(now)

        assertEquals(1, store.expired(now, day).size)
    }

    @Test
    fun remembersTheGalleryCopyAndSharpness() {
        val store = store()
        store.take(now)
        assertNull(store.list().single().savedUri)

        store.setSavedUri(now, "content://media/external/images/media/7")
        store.setSharpness(now, 123.5)

        val photo = store().list().single()
        assertEquals("content://media/external/images/media/7", photo.savedUri)
        assertEquals(123.5, photo.sharpness!!, 0.0)
    }

    @Test
    fun deletingRemovesThePhotoAndWhatWasKnownAboutIt() {
        val store = store()
        store.take(now)
        store.setSharpness(now, 1.0)

        store.delete(store.list().single())

        assertTrue(directory().list()!!.isEmpty())
    }

    @Test
    fun clearsLeftoversButNotAPhotoBeingSaved() {
        val store = store()
        val hourAgo = now - 60 * 60 * 1000
        fun halfWritten(file: File, written: Long) = file.apply {
            writeText("half")
            setLastModified(written)
        }
        val stale = halfWritten(store.newPartFile(hourAgo), hourAgo)
        val staleEdit = halfWritten(File(directory(), "$hourAgo.part.edit"), hourAgo)
        val fresh = halfWritten(store.newPartFile(now - 1000), now - 1000)
        // Details being added to an old photo right now.
        val inUse = halfWritten(File(directory(), "${hourAgo - 1}.info.tmp"), now)
        store.setSharpness(now - 5000, 1.0)
        val photo = store.take(now - 3 * day)

        store.deleteLeftovers(now)

        assertFalse(stale.exists())
        assertFalse(staleEdit.exists())
        assertTrue(fresh.exists())
        assertTrue(inUse.exists())
        assertFalse(File(directory(), "${now - 5000}.info").exists())
        // Expired photos are for cleanup to delete, which may be switched off.
        assertTrue(photo.exists())
    }

    @Test
    fun emptyBeforeTheFirstPhoto() {
        val store = store()
        store.deleteLeftovers(now)
        assertTrue(store.list().isEmpty())
    }

    @Test
    fun labelsTheTimeLeft() {
        val hour = 60L * 60 * 1000
        assertEquals("30d 0h left", timeLeftLabel(30 * day))
        assertEquals("2d 0h left", timeLeftLabel(2 * day))
        assertEquals("47h 59m left", timeLeftLabel(2 * day - 60_000))
        assertEquals("24h 0m left", timeLeftLabel(day - 1))
        assertEquals("1h 0m left", timeLeftLabel(hour))
        assertEquals("59m left", timeLeftLabel(59 * 60 * 1000))
        assertEquals("1m left", timeLeftLabel(1))
        assertEquals("Expired", timeLeftLabel(0))
    }

    @Test
    fun labelsSizes() {
        assertEquals("0 B", sizeLabel(0))
        assertEquals("412 KB", sizeLabel(412_900))
        assertEquals("563.7 MB", sizeLabel(563_740_000))
        assertEquals("1.50 GB", sizeLabel(1_500_000_000))
    }
}
