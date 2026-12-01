package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ExamEntity::class,
        LearnerEntity::class,
        AnswerSheetEntity::class,
        AnswerKeyEntity::class,
        AnswerKeyVersionEntity::class,
        ScanResultEntity::class,
        AuditLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class BagacayDatabase : RoomDatabase() {
    abstract fun examDao(): ExamDao
    abstract fun learnerDao(): LearnerDao
    abstract fun answerSheetDao(): AnswerSheetDao
    abstract fun answerKeyDao(): AnswerKeyDao
    abstract fun scanResultDao(): ScanResultDao
    abstract fun auditLogDao(): AuditLogDao

    companion object {
        @Volatile
        private var INSTANCE: BagacayDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exams ADD COLUMN teacherName TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): BagacayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BagacayDatabase::class.java,
                    "bagacay_exam_db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
