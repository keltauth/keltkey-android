package net.keltsch.keltkey.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [CredentialEntity::class], version = 1, exportSchema = true)
abstract class KeltKeyDatabase : RoomDatabase() {
    abstract fun credentialDao(): CredentialDao

    companion object {
        fun create(context: Context): KeltKeyDatabase =
            Room.databaseBuilder(context, KeltKeyDatabase::class.java, "keltkey.db").build()
    }
}
