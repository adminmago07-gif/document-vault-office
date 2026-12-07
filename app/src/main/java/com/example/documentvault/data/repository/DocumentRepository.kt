package com.example.documentvault.data.repository

import android.util.Base64
import com.example.documentvault.data.db.*
import com.example.documentvault.data.model.*
import com.example.documentvault.data.security.CryptoManager
import com.example.documentvault.data.security.PasswordCrypto
import com.example.documentvault.data.security.SecureFileStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DocumentRepository @Inject constructor(
    private val db: AppDatabase,
    private val crypto: CryptoManager,
    private val files: SecureFileStore
) {
    val documents: Flow<List<DocumentRecord>> = db.documents().observeAll().map { rows ->
        rows.mapNotNull { row -> runCatching {
            JsonCodec.doc(crypto.decrypt(row.encryptedPayload).toString(StandardCharsets.UTF_8))
                .copy(originalImagePath = row.encryptedImagePath)
        }.getOrNull() }
    }

    val profiles: Flow<List<UserProfile>> = db.profiles().observeAll().map { rows ->
        rows.mapNotNull { row -> runCatching {
            JsonCodec.profile(crypto.decrypt(row.encryptedPayload).toString(StandardCharsets.UTF_8))
        }.getOrNull() }
    }

    val forms: Flow<List<FormTemplate>> = db.forms().observeAll().map { templates ->
        templates.map { template ->
            val fields = db.formFields().getForTemplate(template.id)
            val ids = fields.map { it.id }
            val mappings = if (ids.isEmpty()) emptyList() else db.mappings().getForFields(ids)
            val mapByField = mappings.associateBy { it.formFieldId }
            FormTemplate(
                template.id,
                template.name,
                fields.map {
                    FormField(it.id, it.label, it.key, it.orderIndex, mapByField[it.id]?.sourceKey)
                }
            )
        }
    }

    suspend fun ensureDefaultProfile(): UserProfile = db.profiles().first()?.let {
        JsonCodec.profile(crypto.decrypt(it.encryptedPayload).toString(StandardCharsets.UTF_8))
    } ?: UserProfile(name = "Personal").also { saveProfile(it) }

    suspend fun saveProfile(profile: UserProfile) {
        db.profiles().upsert(
            UserProfileEntity(
                profile.id,
                "Profile",
                crypto.encrypt(JsonCodec.profile(profile).toByteArray(StandardCharsets.UTF_8)),
                profile.createdAt,
                profile.updatedAt
            )
        )
    }

    suspend fun saveDocument(document: DocumentRecord, image: ByteArray?): DocumentRecord {
        val path = image?.let { files.write(document.id, it) }
        val saved = document.copy(originalImagePath = path)
        db.documents().upsert(
            DocumentEntity(
                saved.id,
                saved.profileId,
                saved.type.name,
                when (saved.type) { DocumentType.AADHAAR -> "Aadhaar"; DocumentType.PAN -> "PAN"; else -> "Vehicle" },
                crypto.encrypt(JsonCodec.doc(saved).toByteArray(StandardCharsets.UTF_8)),
                path,
                saved.createdAt,
                saved.updatedAt
            )
        )
        return saved
    }

    suspend fun getDocument(id: String): DocumentRecord? = db.documents().get(id)?.let {
        runCatching {
            JsonCodec.doc(crypto.decrypt(it.encryptedPayload).toString(StandardCharsets.UTF_8))
                .copy(originalImagePath = it.encryptedImagePath)
        }.getOrNull()
    }

    suspend fun updateDocument(document: DocumentRecord) {
        db.documents().get(document.id)?.let {
            db.documents().upsert(
                it.copy(
                    title = when (document.type) { DocumentType.AADHAAR -> "Aadhaar"; DocumentType.PAN -> "PAN"; else -> "Vehicle" },
                    encryptedPayload = crypto.encrypt(JsonCodec.doc(document).toByteArray(StandardCharsets.UTF_8)),
                    updatedAt = document.updatedAt
                )
            )
        }
    }

    suspend fun deleteDocument(id: String) {
        val row = db.documents().get(id)
        db.documents().delete(id)
        files.delete(row?.encryptedImagePath)
    }

    suspend fun deleteDocuments(type: DocumentType) {
        db.documents().snapshot().filter { it.type == type.name }.forEach { row ->
            db.documents().delete(row.id)
            files.delete(row.encryptedImagePath)
        }
    }

    suspend fun deleteOriginalImage(id: String) {
        val row = db.documents().get(id) ?: return
        files.delete(row.encryptedImagePath)
        db.documents().upsert(row.copy(encryptedImagePath = null))
    }

    suspend fun deleteAllDocuments() {
        db.documents().deleteAll()
        files.deleteAll()
    }

    suspend fun deleteAllData() {
        db.withTransaction {
            db.documents().deleteAll()
            db.profiles().deleteAll()
            db.forms().deleteAll()
            db.formFields().deleteAll()
            db.mappings().deleteAll()
            db.settings().deleteAll()
        }
        files.deleteAll()
    }

    suspend fun saveForm(template: FormTemplate) {
        db.forms().upsert(FormTemplateEntity(template.id, template.name))
        db.mappings().deleteForTemplate(template.id)
        db.formFields().deleteForTemplate(template.id)
        db.formFields().upsertAll(template.fields.mapIndexed { index, field ->
            FormFieldEntity(field.id, template.id, field.label, field.key, index)
        })
        val fieldIds = template.fields.map { it.id }
        if (fieldIds.isNotEmpty()) db.mappings().deleteForFields(fieldIds)
        val mappings = template.fields.mapNotNull { field ->
            field.mappedSourceKey?.let { source ->
                FieldMappingEntity("${field.id}:map", field.id, source, "document")
            }
        }
        if (mappings.isNotEmpty()) db.mappings().upsertAll(mappings)
    }

    suspend fun settings(): AppSettings = db.settings().get()?.let(::decodeSettings) ?: AppSettings()

    suspend fun saveSettings(settings: AppSettings) {
        val json = JSONObject()
            .put("appLockEnabled", settings.appLockEnabled)
            .put("biometricEnabled", settings.biometricEnabled)
            .put("requireSensitiveFieldAuth", settings.requireSensitiveFieldAuth)
            .put("preventScreenshots", settings.preventScreenshots)
            .put("clipboardClearSeconds", settings.clipboardClearSeconds)
            .put("selectedProfileId", settings.selectedProfileId)
            .put("highConfidenceThreshold", settings.highConfidenceThreshold)
            .put("reviewConfidenceThreshold", settings.reviewConfidenceThreshold)
        db.settings().upsert(AppSettingsEntity(1, crypto.encrypt(json.toString().toByteArray(StandardCharsets.UTF_8))))
    }

    suspend fun exportEncrypted(password: CharArray): String {
        val root = JSONObject().put("format", "document-vault-backup-v2")
        val docs = JSONArray()
        db.documents().snapshot().forEach { row ->
            runCatching { JsonCodec.doc(crypto.decrypt(row.encryptedPayload).toString(StandardCharsets.UTF_8)) }
                .getOrNull()?.let { document ->
                    val image = files.readDecrypted(row.encryptedImagePath)
                    val imageBase64 = image?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
                    image?.fill(0)
                    docs.put(JSONObject().put("document", JsonCodec.doc(document)).put("imageBase64", imageBase64 ?: JSONObject.NULL))
                }
        }
        root.put("documents", docs)
        val profiles = JSONArray()
        db.profiles().snapshot().forEach { row ->
            runCatching { JsonCodec.profile(crypto.decrypt(row.encryptedPayload).toString(StandardCharsets.UTF_8)) }
                .getOrNull()?.let { profiles.put(JsonCodec.profile(it)) }
        }
        root.put("profiles", profiles)
        val forms = JSONArray()
        db.forms().snapshot().forEach { template ->
            val fields = db.formFields().getForTemplate(template.id)
            val mappings = if (fields.isEmpty()) emptyList() else db.mappings().getForFields(fields.map { it.id })
            forms.put(JsonCodec.form(
                FormTemplate(
                    template.id,
                    template.name,
                    fields.map { f -> FormField(f.id, f.label, f.key, f.orderIndex, mappings.firstOrNull { m -> m.formFieldId == f.id }?.sourceKey) }
                )
            ))
        }
        root.put("forms", forms)
        return PasswordCrypto.encrypt(root.toString().toByteArray(StandardCharsets.UTF_8), password)
    }

    suspend fun importEncrypted(encoded: String, password: CharArray) {
        val root = JSONObject(PasswordCrypto.decrypt(encoded, password).toString(StandardCharsets.UTF_8))
        val format = root.optString("format")
        require(format == "document-vault-backup-v1" || format == "document-vault-backup-v2") { "Unsupported backup format" }
        val docs = root.optJSONArray("documents") ?: JSONArray()
        for (i in 0 until docs.length()) {
            val item = docs.getJSONObject(i)
            val document = JsonCodec.doc(item.getString("document"))
            val imageBase64 = item.optString("imageBase64").takeIf { it.isNotBlank() && it != "null" }
            if (imageBase64 != null) {
                val image = Base64.decode(imageBase64, Base64.NO_WRAP)
                try { saveDocument(document, image) } finally { image.fill(0) }
            } else {
                val restored = saveDocument(document, null)
                // Legacy v1 backups restore encrypted images only on the device whose
                // Android Keystore still owns the corresponding key.
                item.optString("encryptedImage").takeIf { it.isNotBlank() && it != "null" }?.let { encoded ->
                    val path = files.writeEncoded(restored.id, encoded)
                    db.documents().get(restored.id)?.let { row -> db.documents().upsert(row.copy(encryptedImagePath = path)) }
                }
            }
        }
        val profiles = root.optJSONArray("profiles") ?: JSONArray()
        for (i in 0 until profiles.length()) saveProfile(JsonCodec.profile(profiles.getString(i)))
        val forms = root.optJSONArray("forms") ?: JSONArray()
        for (i in 0 until forms.length()) saveForm(JsonCodec.form(forms.getString(i)))
    }

    private fun decodeSettings(row: AppSettingsEntity): AppSettings {
        val json = JSONObject(crypto.decrypt(row.encryptedPayload).toString(StandardCharsets.UTF_8))
        return AppSettings(
            appLockEnabled = json.optBoolean("appLockEnabled"),
            biometricEnabled = json.optBoolean("biometricEnabled", true),
            requireSensitiveFieldAuth = json.optBoolean("requireSensitiveFieldAuth", true),
            preventScreenshots = json.optBoolean("preventScreenshots", true),
            clipboardClearSeconds = json.optInt("clipboardClearSeconds", 30),
            selectedProfileId = json.optString("selectedProfileId").takeIf { it.isNotBlank() && it != "null" },
            highConfidenceThreshold = json.optDouble("highConfidenceThreshold", 0.90).coerceIn(0.70, 1.0),
            reviewConfidenceThreshold = json.optDouble("reviewConfidenceThreshold", 0.70)
                .coerceIn(0.40, json.optDouble("highConfidenceThreshold", 0.90).coerceIn(0.70, 1.0) - 0.05)
        )
    }
}
