package com.hesam.megadownloader.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hesam.megadownloader.data.model.ContentType

class DownloadConverters {
    @TypeConverter
    fun fromContentType(value: ContentType): String = value.name

    @TypeConverter
    fun toContentType(value: String): ContentType =
        runCatching { ContentType.valueOf(value) }.getOrDefault(ContentType.FILE)
}

@Database(entities = [DownloadRecord::class], version = 2, exportSchema = false)
@TypeConverters(DownloadConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN operationId TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN engineVersion TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN verified INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE downloads ADD COLUMN durationSeconds INTEGER")
            }
        }
    }
}
