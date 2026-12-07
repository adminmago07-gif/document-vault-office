package com.example.documentvault.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.example.documentvault.data.model.DocumentRecord
import com.example.documentvault.data.model.ExtractedField
import com.example.documentvault.ui.security.AuthManager
import com.example.documentvault.ui.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerifyScreen(nav: NavHostController, vm: AppViewModel, id: String) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var doc by remember(id) { mutableStateOf<DocumentRecord?>(null) }
    var editingKey by remember { mutableStateOf<String?>(null) }
    var showFull by remember { mutableStateOf(false) }
    var confirmDeleteImage by remember { mutableStateOf(false) }
    var copyField by remember { mutableStateOf<ExtractedField?>(null) }
    var sheetBusy by remember { mutableStateOf(false) }
    var sheetMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(vm.settingsState.preventScreenshots) {
        if (vm.settingsState.preventScreenshots) activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    LaunchedEffect(id) { doc = vm.repository.getDocument(id) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Verify Information") },
                navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        val current = doc
        if (current == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Text("Loading…") }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    Text("${current.type.name} • Review every field", style = MaterialTheme.typography.titleLarge)
                    Text("OCR extraction is not a document authenticity check.", style = MaterialTheme.typography.bodySmall)
                }
                items(current.fields, key = { it.key }) { field ->
                    val display = if (field.key == "aadhaarNumber" && !showFull) maskAadhaar(field.value) else field.value
                    FieldCard(
                        field = field,
                        displayValue = display,
                        highConfidenceThreshold = vm.settingsState.highConfidenceThreshold,
                        reviewConfidenceThreshold = vm.settingsState.reviewConfidenceThreshold,
                        onEdit = { editingKey = field.key },
                        onCopy = {
                            if (field.key in setOf("aadhaarNumber", "address", "chassisNumber", "engineNumber")) copyField = field
                            else vm.copySensitive(field.label, field.value)
                        }
                    )
                }
                item {
                    Text(
                        if (current.verified) "Verified information" else "Not yet saved as verified information",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (current.fields.any { it.key == "aadhaarNumber" }) {
                        TextButton(onClick = {
                            if (vm.settingsState.requireSensitiveFieldAuth) {
                                AuthManager.authenticate(context, "Reveal Aadhaar number") { ok -> showFull = ok }
                            } else showFull = true
                        }) { Text(if (showFull) "Hide full Aadhaar number" else "Show full Aadhaar number") }
                    }
                    if (current.originalImagePath != null) {
                        TextButton(onClick = { confirmDeleteImage = true }) { Text("Delete Original Scan Image") }
                    }
                    val titleKey = if (current.type.name == "RC") "registrationNumber" else "fullName"
                    val verifiedCopy = current.copy(
                        title = current.fields.firstOrNull { it.key == titleKey }?.value?.takeIf(String::isNotBlank)
                            ?: when (current.type.name) { "AADHAAR" -> "Aadhaar"; "PAN" -> "PAN"; else -> "Vehicle" },
                        verified = true,
                        updatedAt = System.currentTimeMillis()
                    )
                    PrimaryButton("Save Verified Information") {
                        vm.updateDocument(verifiedCopy) { nav.popBackStack() }
                    }
                    if (vm.sheetSession != null) {
                        val alreadySent = vm.sheet.isSent(current.id)
                        OutlinedButton(
                            onClick = {
                                if (!sheetBusy) {
                                    sheetBusy = true
                                    sheetMessage = "Google Sheet mein bhej rahe hain…"
                                    vm.updateDocument(verifiedCopy) {
                                        vm.sendToSheet(verifiedCopy) { error ->
                                            sheetBusy = false
                                            if (error == null) {
                                                sheetMessage = null
                                                nav.popBackStack()
                                            } else sheetMessage = error
                                        }
                                    }
                                }
                            },
                            enabled = !sheetBusy,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                        ) { Text(if (alreadySent) "Save + Sheet mein dobara bhejo" else "Save + Google Sheet mein bhejo") }
                        if (alreadySent) Text("Ye document pehle Sheet mein bheja ja chuka hai.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Google Sheet mein bhejne ke liye Home > Google Sheet mein office PIN se connect karein.", style = MaterialTheme.typography.bodySmall)
                    }
                    sheetMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { vm.deleteDocument(current.id); nav.popBackStack() }) { Text("Delete document") }
                }
            }

            val editing = current.fields.firstOrNull { it.key == editingKey }
            if (editing != null) {
                var value by remember(editing.key, editing.value) { mutableStateOf(editing.value) }
                AlertDialog(
                    onDismissRequest = { editingKey = null },
                    title = { Text("Edit ${editing.label}") },
                    text = { OutlinedTextField(value, { value = it }, label = { Text(editing.label) }, modifier = Modifier.fillMaxWidth()) },
                    confirmButton = {
                        TextButton(onClick = {
                            val updated = current.copy(
                                fields = current.fields.map { f -> if (f.key == editing.key) f.copy(value = value, confidence = 1.0) else f },
                                updatedAt = System.currentTimeMillis()
                            )
                            vm.updateDocument(updated)
                            doc = updated
                            editingKey = null
                        }) { Text("Save") }
                    },
                    dismissButton = { TextButton({ editingKey = null }) { Text("Cancel") } }
                )
            }

            if (confirmDeleteImage) {
                AlertDialog(
                    onDismissRequest = { confirmDeleteImage = false },
                    title = { Text("Delete original scan image?") },
                    text = { Text("The verified text stays saved. The encrypted photo will be deleted from this device.") },
                    confirmButton = {
                        TextButton(onClick = {
                            vm.deleteOriginalImage(current.id) {
                                doc = current.copy(originalImagePath = null)
                                confirmDeleteImage = false
                            }
                        }) { Text("Delete image") }
                    },
                    dismissButton = { TextButton({ confirmDeleteImage = false }) { Text("Cancel") } }
                )
            }

            copyField?.let { field ->
                AlertDialog(
                    onDismissRequest = { copyField = null },
                    title = { Text("Copy sensitive information?") },
                    text = { Text("${field.label} will be copied to the device clipboard. Other apps may be able to read clipboard contents; automatic clearing is best-effort.") },
                    confirmButton = {
                        TextButton(onClick = {
                            copyField = null
                            if (field.key == "aadhaarNumber") {
                                if (vm.settingsState.requireSensitiveFieldAuth) {
                                    AuthManager.authenticate(context, "Authenticate to copy Aadhaar number") { ok ->
                                        if (ok) vm.copySensitive(field.label, field.value)
                                    }
                                } else vm.copySensitive(field.label, field.value)
                            } else vm.copySensitive(field.label, field.value)
                        }) { Text("Copy") }
                    },
                    dismissButton = { TextButton({ copyField = null }) { Text("Cancel") } }
                )
            }
        }
    }
}

private fun maskAadhaar(value: String): String = value.filter(Char::isDigit).let {
    if (it.length == 12) "XXXX XXXX ${it.takeLast(4)}" else "XXXX"
}
