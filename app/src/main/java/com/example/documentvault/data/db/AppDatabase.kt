package com.example.documentvault.data.db
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
@Database(entities=[UserProfileEntity::class,DocumentEntity::class,FormTemplateEntity::class,FormFieldEntity::class,FieldMappingEntity::class,AppSettingsEntity::class],version=2,exportSchema=true)
abstract class AppDatabase:RoomDatabase(){abstract fun profiles():ProfileDao;abstract fun documents():DocumentDao;abstract fun forms():FormTemplateDao;abstract fun formFields():FormFieldDao;abstract fun mappings():FieldMappingDao;abstract fun settings():SettingsDao
 companion object { val MIGRATION_1_2 = object : Migration(1, 2) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("UPDATE user_profiles SET displayName='Profile'"); db.execSQL("UPDATE documents SET title=CASE WHEN type='AADHAAR' THEN 'Aadhaar' ELSE 'Vehicle' END") } } }
}
