package app.keltkey.verification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app-check permissions' keying and storage (network-on-request M4, M5, T5, §5.1). */
class AppCheckPermissionsTest {

    private class MemoryStorage(var entries: Set<String>? = emptySet(), var writable: Boolean = true) : AppCheckStorage {
        override fun read(): Set<String>? = entries
        override fun write(entries: Set<String>): Boolean {
            if (!writable) return false
            this.entries = entries.toSet()
            return true
        }
    }

    private val cert = ByteArray(32) { it.toByte() }
    private val otherCert = ByteArray(32) { (it + 1).toByte() }
    private val key = AppCheckKey("example.com", "com.example.app", cert)

    @Test
    fun encodeUsesSeparatorsAndLowercaseHex() {
        val hex = (0 until 32).joinToString("") { "%02x".format(it) }
        assertEquals("example.com|com.example.app|$hex", key.encode())
        assertEquals("ff".repeat(32), AppCheckKey("a.b", "p", ByteArray(32) { -1 }).encode()?.substringAfterLast('|'))
    }

    @Test
    fun allowedOnlyForTheSameSiteAppAndCertificate() {
        val permissions = AppCheckPermissions(MemoryStorage())
        assertFalse(permissions.isAllowed(key))
        assertTrue(permissions.allow(key))
        assertTrue(permissions.isAllowed(AppCheckKey("example.com", "com.example.app", cert.copyOf())))
        assertFalse(permissions.isAllowed(AppCheckKey("example.com", "com.example.app", otherCert)))
        assertFalse(permissions.isAllowed(AppCheckKey("example.com", "com.example.other", cert)))
        assertFalse(permissions.isAllowed(AppCheckKey("example.org", "com.example.app", cert)))
    }

    @Test
    fun countAndReset() {
        val permissions = AppCheckPermissions(MemoryStorage())
        permissions.allow(key)
        permissions.allow(key)
        permissions.allow(AppCheckKey("example.org", "com.example.app", cert))
        assertEquals(2, permissions.count())
        assertTrue(permissions.reset())
        assertEquals(0, permissions.count())
        assertFalse(permissions.isAllowed(key))
    }

    @Test
    fun unusableKeyIsNeverStored() {
        val storage = MemoryStorage()
        val permissions = AppCheckPermissions(storage)
        val pipe = AppCheckKey("example.com", "com.example|app", cert)
        val short = AppCheckKey("example.com", "com.example.app", ByteArray(31))
        assertNull(pipe.encode())
        assertNull(short.encode())
        assertFalse(permissions.allow(pipe))
        assertFalse(permissions.allow(short))
        assertFalse(permissions.isAllowed(pipe))
        assertTrue(storage.entries!!.isEmpty())
    }

    @Test
    fun unreadableStorageCountsAsEmpty() {
        val permissions = AppCheckPermissions(MemoryStorage(entries = null))
        assertFalse(permissions.isAllowed(key))
        assertEquals(0, permissions.count())
    }

    @Test
    fun failingWriteMakesAllowReturnFalse() {
        val permissions = AppCheckPermissions(MemoryStorage(writable = false))
        assertFalse(permissions.allow(key))
        assertFalse(permissions.isAllowed(key))
    }
}
