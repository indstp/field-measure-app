package com.fieldmate.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [FolderEntity::class, ShapeEntity::class, PlacemarkEntity::class, PhotoEntity::class, LandValueEntity::class, GeoPhotoEntity::class], version = 6, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): FieldDao

    companion object {
        /** 0.3.0: adds placemarks. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `placemarks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`shapeId` INTEGER NOT NULL, `name` TEXT NOT NULL, `lat` REAL NOT NULL, `lng` REAL NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, `cornerIndex` INTEGER, `notes` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_placemarks_shapeId` ON `placemarks` (`shapeId`)")
            }
        }

        /** 0.5.0: adds field photos. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `photos` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`shapeId` INTEGER NOT NULL, `fileName` TEXT NOT NULL, `caption` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photos_shapeId` ON `photos` (`shapeId`)")
            }
        }

        /** 0.5.0: adds land value history. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `land_values` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`shapeId` INTEGER NOT NULL, `date` INTEGER NOT NULL, `rate` REAL NOT NULL, `rateUnit` TEXT NOT NULL, " +
                        "`currency` TEXT NOT NULL, `kind` TEXT NOT NULL, `note` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_land_values_shapeId` ON `land_values` (`shapeId`)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `shapes` ADD COLUMN `owner` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `shapes` ADD COLUMN `crop` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `shapes` ADD COLUMN `surveyNo` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** 0.6.0: adds GPS camera photos. */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `gps_photos` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`fileName` TEXT NOT NULL, `lat` REAL NOT NULL, `lng` REAL NOT NULL, `accuracyM` REAL, `altitudeM` REAL, " +
                        "`place` TEXT NOT NULL, `address` TEXT NOT NULL, `note` TEXT NOT NULL, `takenAt` INTEGER NOT NULL)"
                )
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "fieldmate.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()
    }
}
