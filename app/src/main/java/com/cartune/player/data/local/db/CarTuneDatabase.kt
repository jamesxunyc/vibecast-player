package com.cartune.player.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistSongCrossRef::class,
        CustomEqPresetEntity::class,
        ExcludedFolderEntity::class,
        FavoriteSongEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class CarTuneDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun eqPresetDao(): EqPresetDao
    abstract fun excludedFolderDao(): ExcludedFolderDao
    abstract fun favoriteDao(): FavoriteDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorite_songs` " +
                        "(`songId` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`))"
                )
            }
        }

        fun create(context: Context): CarTuneDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                CarTuneDatabase::class.java,
                "cartune.db"
            )
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}
