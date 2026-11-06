package net.keltsch.keltkey.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import net.keltsch.keltkey.authenticator.AuthenticatorException
import net.keltsch.keltkey.authenticator.AuthenticatorException.Reason
import net.keltsch.keltkey.keystore.HardwareKeyStore

/**
 * Credential metadata access. Owns the delete half of the invariant
 * "no usable credential without both a Keystore key and a row" (design §6, §12.2).
 */
class CredentialRepository(
    private val db: KeltKeyDatabase,
    private val keyStore: HardwareKeyStore,
) {
    private val dao = db.credentialDao()

    fun observeAll(): Flow<List<CredentialEntity>> = dao.observeAll()

    suspend fun findById(id: String): CredentialEntity? = dao.findById(id)

    suspend fun findByRpId(rpId: String): List<CredentialEntity> = dao.findByRpId(rpId)

    suspend fun touch(id: String, timestamp: Long) = dao.touch(id, timestamp)

    /** Whether any passkey row exists, trashed ones included, for the screen-lock gate's note (setup-settings-info-tabs M3, T10). */
    suspend fun hasAny(): Boolean = dao.any()

    /** Writes only `display_name`; returns the updated row count (0 = row gone). Does not validate. */
    suspend fun setDisplayName(id: String, name: String): Int = dao.updateDisplayName(id, name)

    /** Writes only `icon`; returns the updated row count (0 = row gone). */
    suspend fun setIcon(id: String, png: ByteArray): Int = dao.updateIcon(id, png)

    /** Increments and returns the new counter. At the uint32 cap the value stays at 4294967295. */
    suspend fun nextSignCount(id: String): Long = db.withTransaction {
        dao.incrementSignCount(id)
        dao.findById(id)?.signCount ?: throw AuthenticatorException(Reason.CredentialNotFound, "credential row missing")
    }

    /**
     * Inserts [entity] and removes any older credential for the same (rpId, userHandle)
     * — working, broken or in the trash (passkey-trash M12).
     * The old Keystore keys are deleted after the commit; a failed delete leaves a harmless orphan key.
     */
    suspend fun insertReplacing(entity: CredentialEntity) {
        val replaced = db.withTransaction {
            val old = dao.findByRpIdAndUserHandle(entity.rpId, entity.userHandle)
            dao.insert(entity)
            old.forEach { dao.deleteById(it.credentialId) }
            old
        }
        replaced.forEach { keyStore.delete(it.keystoreAlias) }
    }

    /**
     * Deletes the Keystore key, then the row (the row is deleted even if the key delete fails).
     * Used for every deletion for good: *Delete* or *Delete now*, a broken row's swipe, and the purge.
     * Returns the deleted row count (0 = row already gone).
     */
    suspend fun delete(entity: CredentialEntity): Int {
        keyStore.delete(entity.keystoreAlias)
        return dao.deleteById(entity.credentialId)
    }

    /** Marks the passkey as a ghost; 0 = gone or already a ghost (its clock is kept, T3). The key is untouched. */
    suspend fun moveToTrash(id: String, now: Long): Int = dao.moveToTrash(id, now)

    /** Clears deleted_at (M13); 0 = row gone. */
    suspend fun restore(id: String): Int = dao.restore(id)

    /**
     * Deletes every ghost that [isExpired] at [now], key first, then row (M10). Both steps are
     * idempotent, so a run interrupted between them is completed by the next. Returns the deleted ids.
     */
    suspend fun purgeExpired(now: Long): List<String> {
        val expired = dao.findInTrash().filter { row -> row.deletedAt?.let { isExpired(it, now) } == true }
        expired.forEach { delete(it) }
        return expired.map { it.credentialId }
    }
}
