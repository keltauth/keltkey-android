package app.keltkey.verification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The per-site app-list cache (app-check-on-use T1, §3.1), over an in-memory storage. */
class AppListCacheTest {

    /** In memory; [unreadable] rpIds read as null, as an unreadable SharedPreferences value does. */
    class MemoryAppListStorage(val unreadable: Set<String> = emptySet()) : AppListStorage {
        val lists = mutableMapOf<String, Set<String>>()
        override fun read(rpId: String): Set<String>? = if (rpId in unreadable) null else lists[rpId]
        override fun write(rpId: String, entries: Set<String>): Boolean {
            lists[rpId] = entries.toSet()
            return true
        }
    }

    private val certA = ByteArray(32) { it.toByte() }
    private val certB = ByteArray(32) { (it + 1).toByte() }

    private fun entry(pkg: String, cert: ByteArray) = AppListCache.entry(pkg, cert)!!

    @Test
    fun aStoredListNamesExactlyItsPairs() {
        val cache = AppListCache(MemoryAppListStorage())
        assertTrue(cache.put("example.com", setOf(entry("com.example.app", certA))))
        assertTrue(cache.contains("example.com", "com.example.app", certA))
        assertFalse(cache.contains("example.com", "com.example.other", certA))
        assertFalse(cache.contains("example.com", "com.example.app", certB))
        assertFalse(cache.contains("example.org", "com.example.app", certA))
    }

    @Test
    fun putReplacesTheWholeList() {
        val cache = AppListCache(MemoryAppListStorage())
        cache.put("example.com", setOf(entry("com.example.app", certA)))
        cache.put("example.com", setOf(entry("com.example.second", certB)))
        assertFalse(cache.contains("example.com", "com.example.app", certA))
        assertTrue(cache.contains("example.com", "com.example.second", certB))
    }

    @Test
    fun aSecondAppOfTheStoredListMatches() {
        val cache = AppListCache(MemoryAppListStorage())
        cache.put("example.com", setOf(entry("com.example.app", certA), entry("com.example.second", certB)))
        assertTrue(cache.contains("example.com", "com.example.second", certB))
    }

    @Test
    fun noListAndAnUnreadableListAreFalse() {
        val storage = MemoryAppListStorage(unreadable = setOf("broken.example"))
        storage.lists["broken.example"] = setOf(entry("com.example.app", certA))
        val cache = AppListCache(storage)
        assertFalse(cache.contains("example.com", "com.example.app", certA))
        assertFalse(cache.contains("broken.example", "com.example.app", certA))
    }

    @Test
    fun entryIsPackageAndLowercaseHex() {
        val hex = (0 until 32).joinToString("") { "%02x".format(it) }
        assertEquals("com.example.app|$hex", AppListCache.entry("com.example.app", certA))
        assertEquals("ff".repeat(32), AppListCache.entry("a", ByteArray(32) { -1 })!!.substringAfter('|'))
    }

    @Test
    fun entryRejectsAnInvalidPackageNameAndAHashThatIsNot32Bytes() {
        assertNull(AppListCache.entry("com.example|app", certA))
        assertNull(AppListCache.entry("", certA))
        assertNull(AppListCache.entry("a".repeat(256), certA))
        assertNull(AppListCache.entry("com.example.app", ByteArray(31)))
        assertNull(AppListCache.entry("com.example.app", ByteArray(33)))
        val cache = AppListCache(MemoryAppListStorage())
        cache.put("example.com", setOf("com.example|app|" + "00".repeat(32)))
        assertFalse(cache.contains("example.com", "com.example|app", ByteArray(32)))
    }
}
