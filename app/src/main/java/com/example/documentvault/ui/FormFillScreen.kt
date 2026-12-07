package com.example.documentvault.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.example.documentvault.data.model.DocumentRecord
import com.example.documentvault.data.model.DocumentType
import com.example.documentvault.data.model.FormTemplate
import com.example.documentvault.data.model.ImportedFormField
import com.example.documentvault.ui.security.AuthManager
import com.example.documentvault.ui.viewmodel.AppViewModel
import com.example.documentvault.ui.viewmodel.FormImportViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

private enum class ImportedFormKind { IMAGE, PDF, DOCX }

private data class ImportedForm(
    val uri: android.net.Uri,
    val name: String,
    val mimeType: String,
    val kind: ImportedFormKind,
    val fields: List<ImportedFormField>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormFillScreen(nav: NavHostController, vm: AppViewModel) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val importer: FormImportViewModel = hiltViewModel()
    val forms by vm.forms.collectAsStateWithLifecycle(initialValue = emptyList())
    val profiles by vm.profiles.collectAsStateWithLifecycle(initialValue = emptyList())
    val documents by vm.documents.collectAsStateWithLifecycle(initialValue = emptyList())
    var selectedForm by remember { mutableStateOf<FormTemplate?>(null) }
    var selectedProfile by remember { mutableStateOf(vm.settingsState.selectedProfileId) }
    var selectedVehicleId by remember { mutableStateOf<String?>(null) }
    var selectedFields by remember { mutableStateOf<Set<String>>(emptySet()) }
    var values by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var mappingMessage by remember { mutableStateOf<String?>(null) }
    var showAadhaar by remember { mutableStateOf(false) }
    var importedForm by remember { mutableStateOf<ImportedForm?>(null) }
    var importedSelection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var importedValues by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var importStatus by remember { mutableStateOf<String?>(null) }
    var isImporting by remember { mutableStateOf(false) }
    var pendingOutput by remember { mutableStateOf<ByteArray?>(null) }
    var outputStatus by remember { mutableStateOf<String?>(null) }

    val profileIdList = profiles.map { it.id }
    LaunchedEffect(profiles, vm.settingsState.selectedProfileId) {
        val preferred = vm.settingsState.selectedProfileId
        val next = preferred?.takeIf(profileIdList::contains)
            ?: selectedProfile?.takeIf(profileIdList::contains)
            ?: profileIdList.firstOrNull()
        if (next != selectedProfile) {
            selectedProfile = next
            selectedVehicleId = null
            values = emptyMap()
            importedValues = emptyMap()
            importedSelection = emptySet()
            showAadhaar = false
        }
        if (next != null && preferred != next) vm.updateSettings(vm.settingsState.copy(selectedProfileId = next))
    }

    val profileDocs = documents.filter { it.verified && it.profileId == selectedProfile }
    val candidates = profileDocs.flatMap { it.fields }.distinctBy { it.key }
    val aadhaar = profileDocs.firstOrNull { it.type == DocumentType.AADHAAR }
    val vehicles = profileDocs.filter { it.type == DocumentType.RC }
    val vehicleIds = vehicles.map { it.id }
    LaunchedEffect(selectedProfile, vehicleIds) {
        if (selectedVehicleId !in vehicleIds) selectedVehicleId = vehicleIds.firstOrNull()
    }
    val rc = vehicles.firstOrNull { it.id == selectedVehicleId } ?: vehicles.firstOrNull()

    DisposableEffect(activity, vm.settingsState.preventScreenshots, profileDocs.isNotEmpty()) {
        if (profileDocs.isNotEmpty() && vm.settingsState.preventScreenshots) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    val outputLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val bytes = pendingOutput
        if (uri != null && bytes != null) {
            scope.launch(Dispatchers.IO) {
                val result = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("The selected destination could not be opened.")
                }
                bytes.fill(0)
                pendingOutput = null
                outputStatus = if (result.isSuccess) "Filled copy saved." else result.exceptionOrNull()?.message ?: "Could not save the filled copy."
            }
        } else {
            pendingOutput?.fill(0)
            pendingOutput = null
        }
    }

    val formPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importedForm = null
            importedValues = emptyMap()
            importedSelection = emptySet()
            importStatus = null
            outputStatus = null
            isImporting = true
            scope.launch {
                try {
                    val name = displayName(context, uri)
                    val mime = context.contentResolver.getType(uri).orEmpty().ifBlank { mimeFromName(name) }
                    val kind = when {
                        mime.equals("application/pdf", true) || name.endsWith(".pdf", true) -> ImportedFormKind.PDF
                        mime.equals(DOCX_MIME, true) || name.endsWith(".docx", true) -> ImportedFormKind.DOCX
                        mime.startsWith("image/", true) || name.substringAfterLast('.', "").lowercase() in setOf("png", "jpg", "jpeg", "webp", "bmp") -> ImportedFormKind.IMAGE
                        else -> error("Choose a PDF, PNG/JPEG image, or editable DOCX file.")
                    }
                    val fields = withContext(Dispatchers.IO) {
                        when (kind) {
                            ImportedFormKind.DOCX -> {
                                val bytes = FormFileFiller.readDocx(context, uri)
                                try { importer.inspectDocx(bytes, candidates) } finally { bytes.fill(0) }
                            }
                            ImportedFormKind.IMAGE -> {
                                val bitmap = FormFileFiller.decodeImage(context, uri)
                                try { importer.analyzePage(bitmap, candidates, 0) } finally { bitmap.recycle() }
                            }
                            ImportedFormKind.PDF -> {
                                val found = mutableListOf<ImportedFormField>()
                                FormFileFiller.renderPdfPages(context, uri) { page, bitmap ->
                                    found += importer.analyzePage(bitmap, candidates, page)
                                }
                                found
                            }
                        }
                    }
                    importedForm = ImportedForm(uri, name, mime, kind, fields)
                    importedSelection = fields.map { it.id }.toSet()
                    importedValues = fields.associate { it.id to it.suggestedValue }
                    importStatus = if (fields.isEmpty()) when (kind) {
                        ImportedFormKind.DOCX -> "No matching fields found. Add editable markers such as {{fullName}} or labeled blanks such as Name: ______ in the DOCX, then choose it again."
                        else -> "No matching labels found. Use a form with clear labels such as Name, Date of Birth, or Address."
                    } else "${fields.size} possible fields found. Review every value and leave checked only the entries you want filled."
                } catch (e: Exception) {
                    importStatus = e.message ?: "Could not read this form."
                    importedForm = null
                } finally {
                    isImporting = false
                }
            }
        }
    }

    fun beginExport() {
        val form = importedForm ?: return
        val activeFields = form.fields.filter { it.id in importedSelection }
        if (activeFields.isEmpty()) {
            outputStatus = "Select at least one field to fill."
            return
        }
        val valuesById = activeFields.associate { it.id to (importedValues[it.id] ?: it.suggestedValue) }
        val valuesByKey = activeFields.associate { it.sourceKey to (importedValues[it.id] ?: it.suggestedValue) }
        val aadhaarIncluded = activeFields.any { it.sourceKey == "aadhaarNumber" }
        fun makeCopy() {
            outputStatus = "Preparing filled copy…"
            scope.launch {
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        when (form.kind) {
                            ImportedFormKind.DOCX -> {
                                val source = FormFileFiller.readDocx(context, form.uri)
                                try { importer.fillDocx(source, valuesByKey) } finally { source.fill(0) }
                            }
                            ImportedFormKind.IMAGE -> FormFileFiller.fillImage(context, form.uri, form.mimeType, activeFields, valuesById)
                            ImportedFormKind.PDF -> FormFileFiller.fillPdf(context, form.uri, activeFields, valuesById)
                        }
                    }
                    val extension = when (form.kind) {
                        ImportedFormKind.DOCX -> "docx"
                        ImportedFormKind.PDF -> "pdf"
                        ImportedFormKind.IMAGE -> if (form.mimeType.equals("image/png", true)) "png" else "jpg"
                    }
                    pendingOutput?.fill(0)
                    pendingOutput = bytes
                    val fileName = "${form.name.substringBeforeLast('.', form.name)}-filled.$extension"
                    outputStatus = null
                    outputLauncher.launch(fileName)
                } catch (e: Exception) {
                    outputStatus = e.message ?: "Could not create the filled copy."
                }
            }
        }
        if (aadhaarIncluded && vm.settingsState.requireSensitiveFieldAuth) {
            AuthManager.authenticate(context, "Fill Aadhaar data") { allowed -> if (allowed) makeCopy() }
        } else makeCopy()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Fill a Form") },
                navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (profiles.isEmpty()) {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Create a profile first", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Scanned details are kept with the profile you selected.")
                    }
                }
            } else {
                ProfileDropdown(profiles.map { it.id to it.name }, selectedProfile) { id ->
                    selectedProfile = id
                    selectedVehicleId = null
                    showAadhaar = false
                    values = emptyMap()
                    importedForm = null
                    importedSelection = emptySet()
                    importedValues = emptyMap()
                    mappingMessage = null
                    vm.updateSettings(vm.settingsState.copy(selectedProfileId = id))
                }
                if (vehicles.size > 1) VehicleDropdown(vehicles, selectedVehicleId) { selectedVehicleId = it; values = emptyMap() }

                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Use a form from your device", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Choose a PDF, image, or editable Word document. Review the suggested values, then save a filled copy.", style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = { formPicker.launch(arrayOf("application/pdf", "image/*", DOCX_MIME, "*/*")) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isImporting
                        ) { Text(if (isImporting) "Reading form…" else importedForm?.let { "Choose another form" } ?: "Choose form from device") }
                    }
                }

                if (isImporting) LinearProgressIndicator(Modifier.fillMaxWidth())
                importedForm?.let { form ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(form.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("${form.kind.name.lowercase().replaceFirstChar(Char::uppercase)} • ${form.fields.size} matches", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = {
                            importedForm = null
                            importedValues = emptyMap()
                            importedSelection = emptySet()
                            importStatus = null
                        }) { Text("Remove") }
                    }
                }
                importStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (importedForm?.fields?.isNotEmpty() == true) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error) }

                if (importedForm != null) {
                    val form = importedForm!!
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(form.fields, key = { "import-${it.id}" }) { field ->
                            ImportedFieldCard(
                                field = field,
                                value = importedValues[field.id] ?: field.suggestedValue,
                                checked = field.id in importedSelection,
                                protected = field.sourceKey == "aadhaarNumber" && !showAadhaar,
                                onChecked = { checked -> importedSelection = if (checked) importedSelection + field.id else importedSelection - field.id },
                                onValue = { edited -> importedValues = importedValues + (field.id to edited) },
                                onReveal = {
                                    if (vm.settingsState.requireSensitiveFieldAuth) AuthManager.authenticate(context, "Reveal Aadhaar number") { showAadhaar = it }
                                    else showAadhaar = true
                                }
                            )
                        }
                        item { Spacer(Modifier.height(4.dp)) }
                    }
                    Button(onClick = ::beginExport, modifier = Modifier.fillMaxWidth(), enabled = importedSelection.isNotEmpty()) {
                        Text("Save filled copy")
                    }
                    outputStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (form.kind == ImportedFormKind.PDF) Text("Filled PDF copies are flattened pages; the original file stays unchanged.", style = MaterialTheme.typography.bodySmall)
                } else if (!isImporting) {
                    FormDropdown(forms, selectedForm) { form ->
                        selectedForm = form
                        selectedFields = form.fields.map { it.id }.toSet()
                        values = emptyMap()
                        mappingMessage = null
                    }
                    if (selectedForm == null) {
                        OutlinedButton(onClick = { nav.navigate("form_builder") }, modifier = Modifier.fillMaxWidth()) { Text("Or create an in-app template") }
                    } else {
                        val form = selectedForm!!
                        if (profileDocs.isEmpty()) Text("No verified document is available for this profile. Scan and verify one before filling fields.")
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(form.fields, key = { it.id }) { field ->
                                val initial = values[field.id] ?: resolve(field.mappedSourceKey, aadhaar, rc)
                                var current by remember(field.id, selectedProfile, selectedVehicleId, initial) { mutableStateOf(initial) }
                                val isAadhaar = field.mappedSourceKey == "aadhaarNumber"
                                ElevatedCard(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(field.label, style = MaterialTheme.typography.titleMedium)
                                            Checkbox(checked = field.id in selectedFields, onCheckedChange = { checked ->
                                                selectedFields = if (checked) selectedFields + field.id else selectedFields - field.id
                                            })
                                        }
                                        OutlinedTextField(
                                            value = if (isAadhaar && !showAadhaar && current.isNotBlank()) maskAadhaar(current) else current,
                                            onValueChange = { edited -> current = edited; values = values + (field.id to edited) },
                                            modifier = Modifier.fillMaxWidth(),
                                            label = { Text(field.label) },
                                            supportingText = { Text(if (field.mappedSourceKey != null) "From ${field.mappedSourceKey}" else "Enter this value") },
                                            readOnly = isAadhaar && !showAadhaar
                                        )
                                        if (isAadhaar && !showAadhaar && current.isNotBlank()) {
                                            TextButton(onClick = {
                                                if (vm.settingsState.requireSensitiveFieldAuth) AuthManager.authenticate(context, "Reveal Aadhaar number") { showAadhaar = it }
                                                else showAadhaar = true
                                            }) { Text("Reveal Aadhaar number") }
                                        }
                                    }
                                }
                            }
                        }
                        Button(onClick = {
                            values = values + form.fields.filter { it.id in selectedFields }.associate { field ->
                                field.id to (values[field.id] ?: resolve(field.mappedSourceKey, aadhaar, rc))
                            }
                            mappingMessage = "${selectedFields.size} selected fields are ready. Review the values before using the destination form."
                        }, modifier = Modifier.fillMaxWidth(), enabled = selectedFields.isNotEmpty()) { Text("Review selected fields") }
                        mappingMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        Text("The app does not submit forms. Review values and use the destination form’s own Submit action.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportedFieldCard(
    field: ImportedFormField,
    value: String,
    checked: Boolean,
    protected: Boolean,
    onChecked: (Boolean) -> Unit,
    onValue: (String) -> Unit,
    onReveal: () -> Unit
) {
    ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked, onCheckedChange = onChecked)
                Column(Modifier.weight(1f)) {
                    Text(field.formLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                    Text("From ${field.sourceLabel} • ${"%.0f".format(field.confidence * 100)}% match", style = MaterialTheme.typography.bodySmall)
                }
            }
            OutlinedTextField(
                value = if (protected && value.isNotBlank()) maskAadhaar(value) else value,
                onValueChange = onValue,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(field.sourceLabel) },
                readOnly = protected,
                singleLine = true
            )
            if (protected && value.isNotBlank()) TextButton(onClick = onReveal) { Text("Authenticate to reveal Aadhaar number") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileDropdown(options: List<Pair<String, String>>, selected: String?, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = options.firstOrNull { it.first == selected }?.second ?: "Select profile"
    ExposedDropdownMenuBox(expanded, { expanded = !expanded }) {
        OutlinedTextField(label, {}, readOnly = true, label = { Text("Save and fill for profile") }, modifier = Modifier.menuAnchor().fillMaxWidth())
        ExposedDropdownMenu(expanded, { expanded = false }) {
            options.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { onSelected(id); expanded = false }) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VehicleDropdown(vehicles: List<DocumentRecord>, selected: String?, onSelected: (String) -> Unit) {
    fun label(document: DocumentRecord?): String {
        val index = vehicles.indexOfFirst { it.id == document?.id } + 1
        val make = document?.fields?.firstOrNull { it.key == "manufacturer" }?.value
        return "Vehicle $index${make?.takeIf(String::isNotBlank)?.let { " • $it" } ?: ""}"
    }
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded, { expanded = !expanded }) {
        OutlinedTextField(label(vehicles.firstOrNull { it.id == selected }), {}, readOnly = true, label = { Text("Vehicle") }, modifier = Modifier.menuAnchor().fillMaxWidth())
        ExposedDropdownMenu(expanded, { expanded = false }) {
            vehicles.forEach { vehicle -> DropdownMenuItem(text = { Text(label(vehicle)) }, onClick = { onSelected(vehicle.id); expanded = false }) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormDropdown(forms: List<FormTemplate>, selected: FormTemplate?, onSelected: (FormTemplate) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded, { expanded = !expanded }) {
        OutlinedTextField(selected?.name ?: "Select saved template", {}, readOnly = true, label = { Text("In-app templates") }, modifier = Modifier.menuAnchor().fillMaxWidth())
        ExposedDropdownMenu(expanded, { expanded = false }) {
            forms.forEach { form -> DropdownMenuItem(text = { Text(form.name) }, onClick = { onSelected(form); expanded = false }) }
        }
    }
}

private fun displayName(context: android.content.Context, uri: android.net.Uri): String {
    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) return cursor.getString(0) ?: "Selected form"
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "Selected form"
}

private fun mimeFromName(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "pdf" -> "application/pdf"
    "docx" -> DOCX_MIME
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    else -> "application/octet-stream"
}

private fun resolve(source: String?, aadhaar: DocumentRecord?, rc: DocumentRecord?): String {
    if (source == null) return ""
    val document = when {
        aadhaar?.fields?.any { it.key.equals(source, true) } == true -> aadhaar
        rc?.fields?.any { it.key.equals(source, true) } == true -> rc
        else -> null
    }
    return document?.fields?.firstOrNull { it.key.equals(source, true) }?.value ?: ""
}

private fun maskAadhaar(value: String): String = value.filter(Char::isDigit).let {
    if (it.length == 12) "XXXX XXXX ${it.takeLast(4)}" else "XXXX"
}
