package net.keltsch.keltkey.data

import kotlinx.coroutines.flow.Flow
import net.keltsch.keltkey.totp.TotpKeyStore

/**
 * TOTP entry access (totp-codes §4.2). Owns the delete half of the invariant "no usable entry
 * without both a key and a row": every deletion for good deletes the key first, then the row.
 */
class TotpRepository(
    db: KeltKeyDatabase,
    private val keyStore: TotpKeyStore,
) {
    private val dao = db.totpDao()

    fun observeAll(): Flow<List<TotpEntity>> = dao.observeAll()

    suspend fun findById(id: String): TotpEntity? = dao.findById(id)

    /** Stores [at] as the last use (R7.6). */
    suspend fun touch(id: String, at: Long) = dao.touch(id, at)

    /** Writes only `display_name`; returns the updated row count (0 = row gone). Does not validate. */
    suspend fun setDisplayName(id: String, name: String): Int = dao.updateDisplayName(id, name)

    /** Writes only `icon`; returns the updated row count (0 = row gone). */
    suspend fun setIcon(id: String, png: ByteArray): Int = dao.updateIcon(id, png)

    /** Writes the domain (null removes it) and clears the icon; 0 = gone or a ghost. Does not validate. */
    suspend fun setDomain(id: String, domain: String?): Int = dao.updateDomain(id, domain)

    /** Marks the entry as a ghost; 0 = gone or already a ghost (its clock is kept). The key is untouched. */
    suspend fun moveToTrash(id: String, now: Long): Int = dao.moveToTrash(id, now)

    /** Clears deleted_at; 0 = row gone. */
    suspend fun restore(id: String): Int = dao.restore(id)

    /** The aliases every row names, for the startup cleanup (M11). */
    suspend fun allAliases(): List<String> = dao.allAliases()

    /** Whether any code row exists, trashed ones included, for the screen-lock gate's note (setup-settings-info-tabs M3, T10). */
    suspend fun hasAny(): Boolean = dao.any()

    /** An imported entry (M6): its alias is the only one, nothing to discard. */
    suspend fun insertImported(entity: TotpEntity) = dao.insert(entity)

    /**
     * A checked entry (M8): inserts the row, then deletes [discardAlias], the temporary alias that is
     * not kept (if any). A failed delete leaves an alias that the next start removes (M11).
     */
    suspend fun insertChecked(entity: TotpEntity, discardAlias: String?) {
        dao.insert(entity)
        discardAlias?.let { keyStore.delete(it) }
    }

    /**
     * Deletes the Keystore key, then the row (the row is deleted even if the key delete fails).
     * Used for every deletion for good. Returns the deleted row count (0 = row already gone).
     */
    suspend fun delete(entity: TotpEntity): Int {
        keyStore.delete(entity.keystoreAlias)
        return dao.deleteById(entity.id)
    }

    /**
     * Deletes every ghost that [isExpired] at [now], key first, then row. Both steps are idempotent,
     * so a run interrupted between them is completed by the next. Returns the deleted ids.
     */
    suspend fun purgeExpired(now: Long): List<String> {
        val expired = dao.findInTrash().filter { row -> row.deletedAt?.let { isExpired(it, now) } == true }
        expired.forEach { delete(it) }
        return expired.map { it.id }
    }
}
