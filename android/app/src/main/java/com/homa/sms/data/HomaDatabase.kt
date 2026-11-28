package com.homa.sms.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MessageEntity::class, ThreadEntity::class, ScheduledMessageEntity::class],
    version = 6,
    exportSchema = false,
)
abstract class HomaDatabase : RoomDatabase() {

    abstract fun messageDao(): MessageDao

    abstract fun threadDao(): ThreadDao

    abstract fun scheduledMessageDao(): ScheduledMessageDao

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

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS scheduled_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        address TEXT NOT NULL,
                        body TEXT NOT NULL,
                        scheduledAt INTEGER NOT NULL,
                        subscriptionId INTEGER,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_scheduled_messages_address " +
                        "ON scheduled_messages(address)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_scheduled_messages_scheduledAt " +
                        "ON scheduled_messages(scheduledAt)"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE threads ADD COLUMN notificationSound INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE threads ADD COLUMN notificationVibration INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE threads ADD COLUMN notificationDndOverride INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        /**
         * Composite indices for the two hot list queries: thread paging
         * (threadId + timestamp) and the grouped conversation list
         * (isSpam + address + timestamp).
         */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_messages_threadId_timestamp " +
                        "ON messages (threadId, timestamp)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_messages_isSpam_address_timestamp " +
                        "ON messages (isSpam, address, timestamp)"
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
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                    )
                    .build()
                    .also { instance = it }
            }
    }
}
