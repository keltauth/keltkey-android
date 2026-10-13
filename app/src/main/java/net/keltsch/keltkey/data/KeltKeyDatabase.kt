package net.keltsch.keltkey.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Version 1 was redefined in goal 3a (`credentials.attestation`) without a version bump, by
 * maintainer decision; builds before 3a must be uninstalled first. Every later schema change needs
 * a version bump and a migration.
 */
@Database(entities = [CredentialEntity::class], version = 1, exportSchema = true)
abstract class KeltKeyDatabase : RoomDatabase() {
    abstract fun credentialDao(): CredentialDao

    companion object {
        fun create(context: Context): KeltKeyDatabase =
            Room.databaseBuilder(context, KeltKeyDatabase::class.java, "keltkey.db").build()
    }
}
