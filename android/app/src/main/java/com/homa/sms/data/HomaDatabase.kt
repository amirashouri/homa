package com.homa.sms.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MessageEntity::class, ThreadEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class HomaDatabase : RoomDatabase() {

    abstract fun messageDao(): MessageDao

    abstract fun threadDao(): ThreadDao

    companion object {
        @Volatile
        private var instance: HomaDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN providerId INTEGER")
                db.execSQL("ALTER TABLE messages ADD COLUMN status TEXT NOT NULL DEFAULT 'RECEIVED'")
                db.execSQL("ALTER TABLE messages ADD COLUMN subscriptionId INTEGER")
                db.execSQL("ALTER TABLE messages ADD COLUMN errorCode INTEGER")
                db.execSQL("ALTER TABLE messages ADD COLUMN fingerprint TEXT")

                // Backfill fingerprints so provider sync can match rows stored before v2.
                db.execSQL(
                    """
                    UPDATE messages SET fingerprint =
                        (CASE WHEN incoming = 1 THEN 'in' ELSE 'out' END) || '|' ||
                        address || '|' || timestamp || '|' || body
                    WHERE fingerprint IS NULL
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM messages
                    WHERE fingerprint IS NOT NULL
                      AND id NOT IN (
                          SELECT MIN(id) FROM messages
                          WHERE fingerprint IS NOT NULL
                          GROUP BY fingerprint
                      )
                    """.trimIndent()
                )

                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_messages_providerId " +
                        "ON messages(providerId)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_messages_fingerprint " +
                        "ON messages(fingerprint)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_messages_threadId ON messages(threadId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_messages_address ON messages(address)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_messages_timestamp ON messages(timestamp)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS threads (
                        threadId INTEGER NOT NULL,
                        address TEXT NOT NULL,
                        archived INTEGER NOT NULL DEFAULT 0,
                        pinned INTEGER NOT NULL DEFAULT 0,
                        muted INTEGER NOT NULL DEFAULT 0,
                        blocked INTEGER NOT NULL DEFAULT 0,
                        unreadOverride INTEGER,
                        PRIMARY KEY(threadId)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_threads_address ON threads(address)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE messages ADD COLUMN starred INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        fun get(context: Context): HomaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    HomaDatabase::class.java,
                    "homa_messages.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
    }
}
