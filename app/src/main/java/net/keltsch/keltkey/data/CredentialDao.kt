package net.keltsch.keltkey.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CredentialDao {
    @Query("SELECT * FROM credentials WHERE credential_id = :id")
    suspend fun findById(id: String): CredentialEntity?

    @Query(
        "SELECT * FROM credentials WHERE rp_id = :rpId " +
            "ORDER BY last_used_at IS NULL, last_used_at DESC, created_at DESC",
    )
    suspend fun findByRpId(rpId: String): List<CredentialEntity>

    @Query("SELECT * FROM credentials WHERE rp_id = :rpId AND user_handle = :userHandle")
    suspend fun findByRpIdAndUserHandle(rpId: String, userHandle: ByteArray): List<CredentialEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: CredentialEntity)

    @Query("DELETE FROM credentials WHERE credential_id = :id")
    suspend fun deleteById(id: String): Int

    /** Atomic increment, capped at the uint32 maximum. */
    @Query(
        "UPDATE credentials SET sign_count = sign_count + 1 " +
            "WHERE credential_id = :id AND sign_count < 4294967295",
    )
    suspend fun incrementSignCount(id: String): Int

    @Query("UPDATE credentials SET last_used_at = :timestamp WHERE credential_id = :id")
    suspend fun touch(id: String, timestamp: Long)

    @Query("UPDATE credentials SET display_name = :name WHERE credential_id = :id")
    suspend fun updateDisplayName(id: String, name: String): Int

    @Query("UPDATE credentials SET icon = :png WHERE credential_id = :id")
    suspend fun updateIcon(id: String, png: ByteArray): Int

    @Query("UPDATE credentials SET deleted_at = :now WHERE credential_id = :id AND deleted_at IS NULL")
    suspend fun moveToTrash(id: String, now: Long): Int

    @Query("UPDATE credentials SET deleted_at = NULL WHERE credential_id = :id")
    suspend fun restore(id: String): Int

    @Query("SELECT * FROM credentials WHERE deleted_at IS NOT NULL")
    suspend fun findInTrash(): List<CredentialEntity>

    /** Whether any row exists, trashed rows included (setup-settings-info-tabs T10). */
    @Query("SELECT EXISTS(SELECT 1 FROM credentials)")
    suspend fun any(): Boolean

    @Query("SELECT * FROM credentials ORDER BY rp_id, created_at")
    fun observeAll(): Flow<List<CredentialEntity>>
}
