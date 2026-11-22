package app.keltkey.verification

import java.util.Locale

/**
 * One app-check permission: the site, the calling app's package and its signing certificate's SHA-256
 * (network-on-request M4, T5). The certificate keeps a different app that reuses a package name from
 * inheriting the permission.
 */
class AppCheckKey(val rpId: String, val packageName: String, val certSha256: ByteArray) {
    /** "<rpId>|<packageName>|<64 lowercase hex>", or null if a part is unusable (asked every time). */
    fun encode(): String? {
        if (!RP_ID.matches(rpId) || !PACKAGE.matches(packageName) || certSha256.size != 32) return null
        val hex = certSha256.joinToString("") { String.format(Locale.ROOT, "%02x", it.toInt() and 0xFF) }
        return "$rpId|$packageName|$hex"
    }

    private companion object {
        val RP_ID = Regex("[a-z0-9.-]{1,253}")
        val PACKAGE = Regex("[A-Za-z0-9_.]{1,255}")
    }
}

/** Where the permissions are kept (T5). */
interface AppCheckStorage {
    /** The stored entries; null if unreadable. */
    fun read(): Set<String>?

    /** Replaces the stored entries; false if the write failed. */
    fun write(entries: Set<String>): Boolean
}

/**
 * The app-check permissions the user granted (network-on-request M4, M5, T5). An unreadable store counts
 * as empty, so the user is asked (fail closed).
 */
class AppCheckPermissions(private val storage: AppCheckStorage) {
    private val lock = Any()

    fun isAllowed(key: AppCheckKey): Boolean {
        val entry = key.encode() ?: return false
        return synchronized(lock) { storage.read().orEmpty().contains(entry) }
    }

    /** Returns false if not stored (unusable key or failed write). */
    fun allow(key: AppCheckKey): Boolean {
        val entry = key.encode() ?: return false
        return synchronized(lock) {
            val entries = HashSet(storage.read().orEmpty())
            entries.add(entry)
            storage.write(entries)
        }
    }

    fun count(): Int = synchronized(lock) { storage.read().orEmpty().size }

    fun reset(): Boolean = synchronized(lock) { storage.write(emptySet()) }
}
