package com.example.documentvault.ui.viewmodel

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.documentvault.data.mapping.FieldMatcher
import com.example.documentvault.data.model.*
import com.example.documentvault.data.ocr.*
import com.example.documentvault.data.repository.DocumentRepository
import com.example.documentvault.data.security.ClipboardProtector
import com.example.documentvault.data.security.PinManager
import com.example.documentvault.data.sheet.SheetSync
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    val repository: DocumentRepository,
    private val scanner: DocumentScanner,
    private val classifier: DocumentClassifier,
    private val aadhaar: AadhaarParser,
    private val rc: RCParser,
    private val pan: PanParser,
    private val matcher: FieldMatcher,
    val pinManager: PinManager,
    private val clipboard: ClipboardProtector,
    val sheet: SheetSync
) : ViewModel() {
    val documents = repository.documents
    val profiles = repository.profiles
    val forms = repository.forms
    var settingsState by mutableStateOf(AppSettings())
        private set
    var isProcessing by mutableStateOf(false)
        private set
    var scanError by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            val profile = repository.ensureDefaultProfile()
            val settings = repository.settings()
            if (settings.selectedProfileId == null) {
                settingsState = settings.copy(selectedProfileId = profile.id)
                repository.saveSettings(settingsState)
            } else settingsState = settings
        }
    }

    fun processScan(bytes: ByteArray, profileId: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            isProcessing = true
            scanError = null
            try {
                val documentId = withContext(Dispatchers.IO) {
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: throw ScanRejected("The captured image could not be opened. Please retake it.")
                    val result = try { scanner.scan(bitmap) } finally { bitmap.recycle() }
                    val type = classifier.classify(result.rawText)
                    if (type == DocumentType.UNKNOWN) {
                        throw ScanRejected("Ye Aadhaar, PAN ya RC jaisa nahi lag raha. Card seedha rakh kar achhi roshni mein dobara photo lein.")
                    }
                    val fields = when (type) {
                        DocumentType.AADHAAR -> aadhaar.parse(result)
                        DocumentType.RC -> rc.parse(result)
                        DocumentType.PAN -> pan.parse(result)
                        DocumentType.UNKNOWN -> emptyList()
                    }
                    if (fields.isEmpty()) {
                        throw ScanRejected("Text was found, but no document fields could be confidently extracted. Please retake the scan.")
                    }
                    val title = when (type) {
                        DocumentType.AADHAAR -> fields.firstOrNull { it.key == "fullName" }?.value ?: "Aadhaar"
                        DocumentType.RC -> fields.firstOrNull { it.key == "registrationNumber" }?.value ?: "Vehicle RC"
                        DocumentType.PAN -> fields.firstOrNull { it.key == "fullName" }?.value ?: "PAN"
                        DocumentType.UNKNOWN -> "Document"
                    }
                    repository.saveDocument(
                        DocumentRecord(profileId = profileId, type = type, title = title, fields = fields),
                        bytes
                    ).id
                }
                onCreated(documentId)
            } catch (e: ScanRejected) {
                scanError = e.userMessage
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                scanError = "Scanning failed. Please capture the document again in better lighting."
            } finally {
                bytes.fill(0)
                isProcessing = false
            }
        }
    }

    fun updateDocument(document: DocumentRecord, onDone: () -> Unit = {}) = viewModelScope.launch {
        repository.updateDocument(document)
        onDone()
    }

    fun deleteDocument(id: String) = viewModelScope.launch { repository.deleteDocument(id) }
    fun deleteAllDocuments() = viewModelScope.launch { repository.deleteAllDocuments() }
    fun deleteDocuments(type: DocumentType) = viewModelScope.launch { repository.deleteDocuments(type) }
    fun deleteOriginalImage(id: String, onDone: () -> Unit = {}) = viewModelScope.launch {
        repository.deleteOriginalImage(id)
        onDone()
    }
    fun deleteAllData() = viewModelScope.launch {
        repository.deleteAllData()
        pinManager.clearPin()
        val profile = repository.ensureDefaultProfile()
        settingsState = AppSettings(selectedProfileId = profile.id)
        repository.saveSettings(settingsState)
    }

    fun updateSettings(settings: AppSettings) {
        settingsState = settings
        viewModelScope.launch { repository.saveSettings(settings) }
    }

    fun createProfile(name: String) = viewModelScope.launch { repository.saveProfile(UserProfile(name = name)) }
    fun renameProfile(profileId: String, name: String) = viewModelScope.launch {
        val profile = repository.profiles.first().firstOrNull { it.id == profileId } ?: return@launch
        repository.saveProfile(profile.copy(name = name.trim(), updatedAt = System.currentTimeMillis()))
    }
    fun saveForm(template: FormTemplate) = viewModelScope.launch { repository.saveForm(template) }
    fun smartMap(label: String, keys: Collection<String>) = matcher.match(label, keys)
    fun copySensitive(label: String, value: String) = clipboard.copy(label, value, settingsState.clipboardClearSeconds)

    /* ---------- Google Sheet ---------- */
    var sheetSession by mutableStateOf(sheet.session)
        private set

    fun sheetLogin(pin: String, onDone: (String?) -> Unit) = viewModelScope.launch {
        val error = try { sheetSession = sheet.login(pin); null } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "Connect nahi ho paya" }
        onDone(error)
    }

    fun sheetDisconnect() { sheet.disconnect(); sheetSession = null }

    fun updateSheetServer(url: String) { sheet.serverUrl = url }

    /** Verified document Sheet mein bhejo. employee = profile ka naam. onDone(null) = safal, warna error message. */
    fun sendToSheet(document: DocumentRecord, onDone: (String?) -> Unit) = viewModelScope.launch {
        val error = try {
            val employee = repository.profiles.first().firstOrNull { it.id == document.profileId }?.name ?: sheetSession?.userName.orEmpty()
            sheet.send(document, employee)
            null
        } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "Sheet mein nahi bhej paaye" }
        sheetSession = sheet.session
        onDone(error)
    }

    fun searchSheet(q: String, type: String, onDone: (List<Map<String, String>>?, String?) -> Unit) = viewModelScope.launch {
        try {
            val rows = sheet.search(q, type)
            onDone(rows, null)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            sheetSession = sheet.session
            onDone(null, e.message ?: "Search nahi ho payi")
        }
    }

    fun exportBackup(context: Context, uri: Uri, password: CharArray, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.exportEncrypted(password) }
                .onSuccess { encoded ->
                    context.contentResolver.openOutputStream(uri)?.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
                        ?: error("Could not open destination")
                    onDone(true, null)
                }
                .onFailure { onDone(false, it.message ?: "Export failed") }
        }
    }

    fun importBackup(context: Context, uri: Uri, password: CharArray, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val encoded = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read backup")
                repository.importEncrypted(encoded, password)
            }.onSuccess { onDone(true, null) }
                .onFailure { onDone(false, it.message ?: "Import failed") }
        }
    }
}

private class ScanRejected(val userMessage: String) : RuntimeException(userMessage)
