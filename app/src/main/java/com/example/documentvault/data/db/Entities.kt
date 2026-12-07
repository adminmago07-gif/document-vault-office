package com.example.documentvault.data.db
import androidx.room.Entity
import androidx.room.PrimaryKey
@Entity(tableName="user_profiles") data class UserProfileEntity(@PrimaryKey val id:String,val displayName:String,val encryptedPayload:String,val createdAt:Long,val updatedAt:Long)
@Entity(tableName="documents") data class DocumentEntity(@PrimaryKey val id:String,val profileId:String,val type:String,val title:String,val encryptedPayload:String,val encryptedImagePath:String?,val createdAt:Long,val updatedAt:Long)
@Entity(tableName="form_templates") data class FormTemplateEntity(@PrimaryKey val id:String,val name:String)
@Entity(tableName="form_fields") data class FormFieldEntity(@PrimaryKey val id:String,val templateId:String,val label:String,val key:String,val orderIndex:Int)
@Entity(tableName="field_mappings") data class FieldMappingEntity(@PrimaryKey val id:String,val formFieldId:String,val sourceKey:String,val sourceType:String)
@Entity(tableName="app_settings") data class AppSettingsEntity(@PrimaryKey val id:Int=1,val encryptedPayload:String)
