package com.example.documentvault.ui

import android.view.WindowManager
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.example.documentvault.data.model.DocumentType
import com.example.documentvault.ui.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    nav: NavHostController,
    vm: AppViewModel,
    enableAutofill: () -> Unit,
    lock: () -> Unit
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val profiles by vm.profiles.collectAsState(initial = emptyList())
    var pinDialog by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var profileDialog by remember { mutableStateOf(false) }
    var profileName by remember { mutableStateOf("") }
    var renameProfileDialog by remember { mutableStateOf(false) }
    var renamedProfileName by remember { mutableStateOf("") }
    var deleteDialog by remember { mutableStateOf(false) }
    var deleteType by remember { mutableStateOf<DocumentType?>(null) }
    var backupDialog by remember { mutableStateOf(false) }
    var backupMode by remember { mutableStateOf<BackupMode?>(null) }
    var backupPassword by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var highConfidence by remember { mutableFloatStateOf(vm.settingsState.highConfidenceThreshold.toFloat()) }
    var reviewConfidence by remember { mutableFloatStateOf(vm.settingsState.reviewConfidenceThreshold.toFloat()) }

    LaunchedEffect(vm.settingsState.highConfidenceThreshold, vm.settingsState.reviewConfidenceThreshold) {
        highConfidence = vm.settingsState.highConfidenceThreshold.toFloat()
        reviewConfidence = vm.settingsState.reviewConfidenceThreshold.toFloat()
    }
    val selectedProfileId = vm.settingsState.selectedProfileId ?: profiles.firstOrNull()?.id
    val selectedProfileName = profiles.firstOrNull { it.id == selectedProfileId }?.name ?: "Select profile"

    DisposableEffect(activity, vm.settingsState.preventScreenshots, pinDialog, backupDialog) {
        if (vm.settingsState.preventScreenshots && (pinDialog || backupDialog)) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val password = backupPassword
        if (uri != null && backupMode == BackupMode.EXPORT && password.length >= 12) {
            vm.exportBackup(context, uri, password.toCharArray()) { ok, error ->
                backupStatus = if (ok) "Encrypted backup exported." else error
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val password = backupPassword
        if (uri != null && backupMode == BackupMode.IMPORT && password.isNotEmpty()) {
            vm.importBackup(context, uri, password.toCharArray()) { ok, error ->
                backupStatus = if (ok) "Encrypted backup imported." else error
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Setting("Require authentication when opening app", vm.settingsState.appLockEnabled) {
                if (it && !vm.pinManager.hasPin()) pinDialog = true
                else vm.updateSettings(vm.settingsState.copy(appLockEnabled = it))
            }
            Setting("Use device authentication for app lock", vm.settingsState.biometricEnabled) {
                vm.updateSettings(vm.settingsState.copy(biometricEnabled = it))
            }
            Setting("Require authentication before revealing sensitive fields", vm.settingsState.requireSensitiveFieldAuth) {
                vm.updateSettings(vm.settingsState.copy(requireSensitiveFieldAuth = it))
            }
            Setting("Prevent screenshots on sensitive screens", vm.settingsState.preventScreenshots) {
                vm.updateSettings(vm.settingsState.copy(preventScreenshots = it))
            }
            OutlinedButton({ pinDialog = true }, Modifier.fillMaxWidth()) {
                Text(if (vm.pinManager.hasPin()) "Change App PIN" else "Set App PIN")
            }
            OutlinedButton({ profileDialog = true }, Modifier.fillMaxWidth()) { Text("Add Profile") }
            var profileMenu by remember { mutableStateOf(false) }
            OutlinedButton({
                renamedProfileName = selectedProfileName.takeUnless { it == "Select profile" }.orEmpty()
                renameProfileDialog = true
            }, Modifier.fillMaxWidth(), enabled = selectedProfileId != null) { Text("Rename selected profile") }
            ExposedDropdownMenuBox(expanded = profileMenu, onExpandedChange = { profileMenu = !profileMenu }) {
                OutlinedTextField(
                    value = selectedProfileName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Profile used for Autofill") },
                    modifier = Modifier.menuAnchor().fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = profileMenu, onDismissRequest = { profileMenu = false }) {
                    profiles.forEach { profile ->
                        DropdownMenuItem(text = { Text(profile.name) }, onClick = {
                            vm.updateSettings(vm.settingsState.copy(selectedProfileId = profile.id))
                            profileMenu = false
                        })
                    }
                }
            }
            OutlinedButton(enableAutofill, Modifier.fillMaxWidth()) { Text("Enable Autofill Service") }
            OutlinedButton({ nav.navigate("privacy") }, Modifier.fillMaxWidth()) { Text("Privacy & Security") }
            OutlinedButton(lock, Modifier.fillMaxWidth()) { Text("Lock App Now") }
            Text("Clipboard clear after: ${vm.settingsState.clipboardClearSeconds}s")
            OutlinedTextField(
                value = vm.settingsState.clipboardClearSeconds.toString(),
                onValueChange = { it.toIntOrNull()?.coerceIn(0, 300)?.let { seconds -> vm.updateSettings(vm.settingsState.copy(clipboardClearSeconds = seconds)) } },
                label = { Text("Sensitive clipboard timeout") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Text("OCR confidence thresholds", style = MaterialTheme.typography.titleMedium)
            Text("High confidence: ${(highConfidence * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = highConfidence,
                onValueChange = { value ->
                    highConfidence = value
                    if (reviewConfidence >= value) reviewConfidence = value - .05f
                },
                valueRange = .70f..1.0f,
                steps = 5,
                onValueChangeFinished = {
                    vm.updateSettings(vm.settingsState.copy(
                        highConfidenceThreshold = highConfidence.toDouble(),
                        reviewConfidenceThreshold = reviewConfidence.toDouble()
                    ))
                }
            )
            Text("Manual confirmation below: ${(reviewConfidence * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = reviewConfidence,
                onValueChange = { reviewConfidence = it.coerceAtMost(highConfidence - .05f) },
                valueRange = .40f..(highConfidence - .05f).coerceAtLeast(.45f),
                onValueChangeFinished = {
                    vm.updateSettings(vm.settingsState.copy(
                        highConfidenceThreshold = highConfidence.toDouble(),
                        reviewConfidenceThreshold = reviewConfidence.toDouble()
                    ))
                }
            )
            HorizontalDivider()
            Text("Encrypted Backup", style = MaterialTheme.typography.titleMedium)
            OutlinedButton({ backupMode = BackupMode.EXPORT; backupDialog = true }, Modifier.fillMaxWidth()) { Text("Export Encrypted Backup") }
            OutlinedButton({ backupMode = BackupMode.IMPORT; backupDialog = true }, Modifier.fillMaxWidth()) { Text("Import Encrypted Backup") }
            backupStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            OutlinedButton({ deleteType = DocumentType.AADHAAR }, Modifier.fillMaxWidth()) { Text("Delete Aadhaar Data") }
            OutlinedButton({ deleteType = DocumentType.RC }, Modifier.fillMaxWidth()) { Text("Delete RC Data") }
            OutlinedButton({ deleteType = DocumentType.PAN }, Modifier.fillMaxWidth()) { Text("Delete PAN Data") }
            OutlinedButton({ deleteDialog = true }, Modifier.fillMaxWidth()) { Text("Delete All Data") }
        }
    }

    if (pinDialog) {
        AlertDialog(
            onDismissRequest = { pinDialog = false },
            title = { Text("Set App PIN") },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it.filter(Char::isDigit).take(8) },
                    label = { Text("4–8 digit PIN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newPin.length >= 4) {
                        vm.pinManager.setPin(newPin.toCharArray())
                        vm.updateSettings(vm.settingsState.copy(appLockEnabled = true))
                        newPin = ""
                        pinDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton({ pinDialog = false }) { Text("Cancel") } }
        )
    }

    if (profileDialog) {
        AlertDialog(
            onDismissRequest = { profileDialog = false },
            title = { Text("New profile") },
            text = { OutlinedTextField(profileName, { profileName = it }, label = { Text("Profile name") }) },
            confirmButton = { TextButton({ if (profileName.isNotBlank()) { vm.createProfile(profileName.trim()); profileName = ""; profileDialog = false } }) { Text("Create") } },
            dismissButton = { TextButton({ profileDialog = false }) { Text("Cancel") } }
        )
    }

    if (renameProfileDialog) {
        AlertDialog(
            onDismissRequest = { renameProfileDialog = false },
            title = { Text("Rename profile") },
            text = { OutlinedTextField(renamedProfileName, { renamedProfileName = it }, label = { Text("Profile name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val id = selectedProfileId
                    if (id != null && renamedProfileName.isNotBlank()) {
                        vm.renameProfile(id, renamedProfileName)
                        renameProfileDialog = false
                    }
                }, enabled = renamedProfileName.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton({ renameProfileDialog = false }) { Text("Cancel") } }
        )
    }

    if (deleteDialog) {
        AlertDialog(
            onDismissRequest = { deleteDialog = false },
            title = { Text("Delete all local data?") },
            text = { Text("This deletes documents, encrypted scan images, profiles, form templates, settings, and the app PIN. A blank Personal profile is recreated so scanning can continue. This cannot be undone.") },
            confirmButton = { TextButton({ vm.deleteAllData(); deleteDialog = false }) { Text("Delete") } },
            dismissButton = { TextButton({ deleteDialog = false }) { Text("Cancel") } }
        )
    }

    deleteType?.let { type ->
        AlertDialog(
            onDismissRequest = { deleteType = null },
            title = { Text("Delete ${when (type) { DocumentType.AADHAAR -> "Aadhaar"; DocumentType.PAN -> "PAN"; else -> "RC" }} data?") },
            text = { Text("This removes the saved fields and encrypted scan images for these documents. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { vm.deleteDocuments(type); deleteType = null }) { Text("Delete") }
            },
            dismissButton = { TextButton({ deleteType = null }) { Text("Cancel") } }
        )
    }

    if (backupDialog) {
        AlertDialog(
            onDismissRequest = { backupDialog = false },
            title = { Text(if (backupMode == BackupMode.EXPORT) "Export encrypted backup" else "Import encrypted backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Use a strong backup password. The password is not stored by Document Vault.")
                    OutlinedTextField(
                        value = backupPassword,
                        onValueChange = { backupPassword = it },
                        label = { Text("Backup password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    if (backupMode == BackupMode.EXPORT) Text("Minimum length: 12 characters.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    backupDialog = false
                    if (backupMode == BackupMode.EXPORT) exportLauncher.launch("document-vault-backup.dvlt")
                    else importLauncher.launch(arrayOf("application/octet-stream", "text/plain", "*/*"))
                }, enabled = if (backupMode == BackupMode.EXPORT) backupPassword.length >= 12 else backupPassword.isNotEmpty()) { Text("Continue") }
            },
            dismissButton = { TextButton({ backupDialog = false }) { Text("Cancel") } }
        )
    }
}

private enum class BackupMode { EXPORT, IMPORT }

@Composable
private fun Setting(label: String, value: Boolean, on: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = value, onCheckedChange = on)
    }
}
