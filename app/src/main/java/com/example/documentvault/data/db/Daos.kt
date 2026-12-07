package com.example.documentvault.data.db
import androidx.room.*
import kotlinx.coroutines.flow.Flow
@Dao interface ProfileDao {
 @Query("SELECT * FROM user_profiles ORDER BY displayName") fun observeAll():Flow<List<UserProfileEntity>>
 @Query("SELECT * FROM user_profiles ORDER BY createdAt LIMIT 1") suspend fun first():UserProfileEntity?
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun upsert(entity:UserProfileEntity)
 @Query("DELETE FROM user_profiles WHERE id=:id") suspend fun delete(id:String)
 @Query("DELETE FROM user_profiles") suspend fun deleteAll()
}
@Dao interface DocumentDao {
 @Query("SELECT * FROM documents ORDER BY updatedAt DESC") fun observeAll():Flow<List<DocumentEntity>>
 @Query("SELECT * FROM documents WHERE id=:id LIMIT 1") suspend fun get(id:String):DocumentEntity?
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun upsert(entity:DocumentEntity)
 @Query("DELETE FROM documents WHERE id=:id") suspend fun delete(id:String)
 @Query("DELETE FROM documents") suspend fun deleteAll()
}
@Dao interface FormTemplateDao {
 @Query("SELECT * FROM form_templates ORDER BY name") fun observeAll():Flow<List<FormTemplateEntity>>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun upsert(entity:FormTemplateEntity)
 @Query("DELETE FROM form_templates") suspend fun deleteAll()
}
@Dao interface FormFieldDao {
 @Query("SELECT * FROM form_fields WHERE templateId=:templateId ORDER BY orderIndex") suspend fun getForTemplate(templateId:String):List<FormFieldEntity>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun upsertAll(entities:List<FormFieldEntity>)
 @Query("DELETE FROM form_fields WHERE templateId=:templateId") suspend fun deleteForTemplate(templateId:String)
 @Query("DELETE FROM form_fields") suspend fun deleteAll()
}
@Dao interface FieldMappingDao {
 @Query("SELECT * FROM field_mappings WHERE formFieldId IN (:ids)") suspend fun getForFields(ids:List<String>):List<FieldMappingEntity>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun upsertAll(entities:List<FieldMappingEntity>)
 @Query("DELETE FROM field_mappings WHERE formFieldId IN (:ids)") suspend fun deleteForFields(ids:List<String>)
 @Query("DELETE FROM field_mappings WHERE formFieldId IN (SELECT id FROM form_fields WHERE templateId=:templateId)") suspend fun deleteForTemplate(templateId:String)
 @Query("DELETE FROM field_mappings") suspend fun deleteAll()
}
@Dao interface SettingsDao {
 @Query("SELECT * FROM app_settings WHERE id=1 LIMIT 1") suspend fun get():AppSettingsEntity?
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun upsert(entity:AppSettingsEntity)
 @Query("DELETE FROM app_settings") suspend fun deleteAll()
}
