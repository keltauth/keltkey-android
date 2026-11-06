package net.keltsch.keltkey.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** The `totp_entries` table (totp-codes §4.2). Never shared with passkeys (T3). */
@Dao
interface TotpDao {
    @Query("SELECT * FROM totp_entries WHERE id = :id")
    suspend fun findById(id: String): TotpEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: TotpEntity)

    @Query("DELETE FROM totp_entries WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("UPDATE totp_entries SET last_used_at = :at WHERE id = :id")
    suspend fun touch(id: String, at: Long)

    @Query("UPDATE totp_entries SET display_name = :name WHERE id = :id")
    suspend fun updateDisplayName(id: String, name: String): Int

    @Query("UPDATE totp_entries SET icon = :png WHERE id = :id")
    suspend fun updateIcon(id: String, png: ByteArray): Int

    /** Writes the domain and clears the icon in one statement (T20); refuses a ghost. */
    @Query("UPDATE totp_entries SET domain = :domain, icon = NULL WHERE id = :id AND deleted_at IS NULL")
    suspend fun updateDomain(id: String, domain: String?): Int

    @Query("UPDATE totp_entries SET deleted_at = :now WHERE id = :id AND deleted_at IS NULL")
    suspend fun moveToTrash(id: String, now: Long): Int

    @Query("UPDATE totp_entries SET deleted_at = NULL WHERE id = :id")
    suspend fun restore(id: String): Int

    @Query("SELECT * FROM totp_entries WHERE deleted_at IS NOT NULL")
    suspend fun findInTrash(): List<TotpEntity>

    @Query("SELECT keystore_alias FROM totp_entries")
    suspend fun allAliases(): List<String>

    /** Whether any row exists, trashed rows included (setup-settings-info-tabs T10). */
    @Query("SELECT EXISTS(SELECT 1 FROM totp_entries)")
    suspend fun any(): Boolean

    @Query("SELECT * FROM totp_entries ORDER BY created_at")
    fun observeAll(): Flow<List<TotpEntity>>
}
