package net.keltsch.keltkey.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Version 1 was redefined without a version bump, by maintainer decision, in goal 3a
 * (`credentials.attestation`), in favicon-display-name (`display_name`, `icon`) and in
 * passkey-trash (`deleted_at`). Builds before the latter must be uninstalled first.
 */
@Database(entities = [CredentialEntity::class], version = 1, exportSchema = true)
abstract class KeltKeyDatabase : RoomDatabase() {
    abstract fun credentialDao(): CredentialDao

    companion object {
        fun create(context: Context): KeltKeyDatabase =
            Room.databaseBuilder(context, KeltKeyDatabase::class.java, "keltkey.db").build()
    }
}
