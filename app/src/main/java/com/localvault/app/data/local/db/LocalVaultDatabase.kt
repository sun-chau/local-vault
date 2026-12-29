package com.localvault.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CommunityEntity::class,
        FlairEntity::class,
        PostEntity::class,
        PostMediaEntity::class,
        PostLinkEntity::class,
        PostNoteEntity::class,
        SavedCollectionEntity::class,
        CollectionPostCrossRef::class,
    ],
    version = 11,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class LocalVaultDatabase : RoomDatabase() {
    abstract fun communityDao(): CommunityDao
    abstract fun flairDao(): FlairDao
    abstract fun postDao(): PostDao
    abstract fun postMediaDao(): PostMediaDao
    abstract fun postLinkDao(): PostLinkDao
    abstract fun postNoteDao(): PostNoteDao
    abstract fun savedCollectionDao(): SavedCollectionDao

    companion object {
        const val DATABASE_NAME = "local_vault.db"
        const val DEFAULT_COMMUNITY_NAME = "General"
        const val DEFAULT_COMMUNITY_COLOR = "#5E9EFF"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE posts ADD COLUMN localImagePath TEXT")
                db.execSQL("ALTER TABLE posts ADD COLUMN mimeType TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `post_media` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `postId` INTEGER NOT NULL,
                        `relativePath` TEXT NOT NULL,
                        `mimeType` TEXT,
                        `sortOrder` INTEGER NOT NULL,
                        FOREIGN KEY(`postId`) REFERENCES `posts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_post_media_postId` ON `post_media` (`postId`)")
                db.execSQL(
                    """
                    INSERT INTO `post_media` (`postId`, `relativePath`, `mimeType`, `sortOrder`)
                    SELECT `id`, `localImagePath`, `mimeType`, 0
                    FROM `posts`
                    WHERE `postType` = 'IMAGE' AND `localImagePath` IS NOT NULL AND `localImagePath` != ''
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `posts` ADD COLUMN `videoWidth` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `posts` ADD COLUMN `videoHeight` INTEGER NOT NULL DEFAULT 0")

                // Safe table rebuild for self-referencing FK on post_notes.parentNoteId (compatible with API 26+)
                db.execSQL("ALTER TABLE `post_notes` RENAME TO `post_notes_old`")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `post_notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `postId` INTEGER NOT NULL,
                        `parentNoteId` INTEGER,
                        `content` TEXT NOT NULL,
                        `videoTimestampMs` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`postId`) REFERENCES `posts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`parentNoteId`) REFERENCES `post_notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `post_notes` (`id`, `postId`, `parentNoteId`, `content`, `videoTimestampMs`, `createdAt`)
                    SELECT `id`, `postId`, NULL, `content`, `videoTimestampMs`, `createdAt`
                    FROM `post_notes_old`
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE `post_notes_old`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_post_notes_postId` ON `post_notes` (`postId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_post_notes_parentNoteId` ON `post_notes` (`parentNoteId`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `communities` ADD COLUMN `isDecoyVisible` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `posts` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `posts` ADD COLUMN `contentHash` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_posts_contentHash` ON `posts` (`contentHash`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `communities` ADD COLUMN `avatarPath` TEXT")
                db.execSQL("ALTER TABLE `posts` ADD COLUMN `isDraft` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_posts_isDraft` ON `posts` (`isDraft`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `posts` ADD COLUMN `lastPlaybackPositionMs` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `communities` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `posts` ADD COLUMN `deletedAt` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_posts_deletedAt` ON `posts` (`deletedAt`)")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `post_links` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `postId` INTEGER NOT NULL,
                        `url` TEXT NOT NULL,
                        `domainBadge` TEXT,
                        `caption` TEXT,
                        `sortOrder` INTEGER NOT NULL,
                        FOREIGN KEY(`postId`) REFERENCES `posts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_post_links_postId` ON `post_links` (`postId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_post_links_url` ON `post_links` (`url`)")
                db.execSQL(
                    """
                    INSERT INTO `post_links` (`postId`, `url`, `domainBadge`, `caption`, `sortOrder`)
                    SELECT `id`, `url`, `domainBadge`, NULL, 0
                    FROM `posts`
                    WHERE `postType` = 'LINK' AND `url` IS NOT NULL AND `url` != ''
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `communities` ADD COLUMN `bannerPath` TEXT")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_collections` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_saved_collections_name` ON `saved_collections` (`name`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `collection_post_cross_ref` (
                        `collectionId` INTEGER NOT NULL,
                        `postId` INTEGER NOT NULL,
                        PRIMARY KEY(`collectionId`, `postId`),
                        FOREIGN KEY(`collectionId`) REFERENCES `saved_collections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`postId`) REFERENCES `posts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_collection_post_cross_ref_collectionId` ON `collection_post_cross_ref` (`collectionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_collection_post_cross_ref_postId` ON `collection_post_cross_ref` (`postId`)")
            }
        }

        fun build(context: Context): LocalVaultDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LocalVaultDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                )
                .addCallback(
                    object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            seedDefaultCommunity(db)
                        }
                    },
                )
                .build()
        }

        private fun seedDefaultCommunity(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            db.execSQL(
                """
                INSERT OR IGNORE INTO communities (name, description, accentColorHex, createdAt)
                VALUES (?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any>(
                    DEFAULT_COMMUNITY_NAME,
                    "Default vault for videos, images, links, and personal notes.",
                    DEFAULT_COMMUNITY_COLOR,
                    now,
                ),
            )
        }
    }
}
