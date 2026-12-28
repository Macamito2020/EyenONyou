package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.dao.*
import com.example.data.model.*

@Database(
    entities = [
        Store::class,
        Camera::class,
        Person::class,
        Zone::class,
        Event::class,
        AlertSettings::class,
        Resident::class,
        ResidentFace::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun storeDao(): StoreDao
    abstract fun cameraDao(): CameraDao
    abstract fun personDao(): PersonDao
    abstract fun zoneDao(): ZoneDao
    abstract fun eventDao(): EventDao
    abstract fun alertSettingsDao(): AlertSettingsDao
    abstract fun residentDao(): ResidentDao
    abstract fun residentFaceDao(): ResidentFaceDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cameras ADD COLUMN siteName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cameras ADD COLUMN isPhoneCamera INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE cameras ADD COLUMN onvifXAddr TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cameras ADD COLUMN requiresAuth INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE cameras ADD COLUMN isAutoReconnect INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS persons (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        role TEXT NOT NULL,
                        faceImagePath TEXT NOT NULL,
                        faceDescriptor TEXT NOT NULL,
                        forbiddenSites TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS residents (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        storeId INTEGER NOT NULL,
                        name TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS resident_faces (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        storeId INTEGER NOT NULL,
                        residentId INTEGER NOT NULL,
                        imagePath TEXT NOT NULL,
                        embeddingCsv TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "eyeonyou_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(false)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
