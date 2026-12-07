package com.example.documentvault.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.example.documentvault.data.model.FormField
import com.example.documentvault.data.model.FormTemplate
import com.example.documentvault.ui.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormBuilderScreen(nav: NavHostController, vm: AppViewModel) {
    var name by remember { mutableStateOf("") }
    val allSourceKeys = listOf(
        "fullName", "dob", "yearOfBirth", "gender", "aadhaarNumber", "address", "mobileNumber",
        "registrationNumber", "ownerName", "fatherName", "vehicleClass", "manufacturer",
        "model", "fuelType", "color", "chassisNumber", "engineNumber", "registrationDate",
        "manufactureDate", "validity", "insuranceValidity", "pucValidity", "hypothecation"
    )
    var fields by remember {
        mutableStateOf(
            listOf(
                FormField(label = "Applicant Name", key = "applicantName", order = 0, mappedSourceKey = "fullName"),
                FormField(label = "Date of Birth", key = "dob", order = 1, mappedSourceKey = "dob")
            )
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Form Builder") },
                navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Form name") },
                singleLine = true
            )
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(fields, key = { _, f -> f.id }) { index, field ->
                    ElevatedCard {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Field ${index + 1}", style = MaterialTheme.typography.titleMedium)
                                IconButton(onClick = { fields = fields.filterNot { it.id == field.id } }) {
                                    Icon(Icons.Default.Delete, "Delete field")
                                }
                            }
                            OutlinedTextField(field.label, { v -> fields = fields.map { if (it.id == field.id) it.copy(label = v) else it } }, modifier = Modifier.fillMaxWidth(), label = { Text("Label shown on form") })
                            OutlinedTextField(field.key, { v -> fields = fields.map { if (it.id == field.id) it.copy(key = v) else it } }, modifier = Modifier.fillMaxWidth(), label = { Text("Field key") })
                            var expanded by remember(field.id) { mutableStateOf(false) }
                            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                                OutlinedTextField(
                                    value = field.mappedSourceKey ?: "None (manual entry)",
                                    onValueChange = {},
                                    readOnly = true,
                                    modifier = Modifier.menuAnchor().fillMaxWidth(),
                                    label = { Text("Mapped document field") }
                                )
                                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    DropdownMenuItem(text = { Text("None (manual entry)") }, onClick = {
                                        fields = fields.map { if (it.id == field.id) it.copy(mappedSourceKey = null) else it }
                                        expanded = false
                                    })
                                    allSourceKeys.forEach { key ->
                                        DropdownMenuItem(text = { Text(key) }, onClick = {
                                            fields = fields.map { if (it.id == field.id) it.copy(mappedSourceKey = key) else it }
                                            expanded = false
                                        })
                                    }
                                }
                            }
                            Text(
                                "Smart match suggestion: ${vm.smartMap(field.label, allSourceKeys) ?: "No confident match"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    fields = fields + FormField(label = "New Field", key = "newField", order = fields.size)
                }, modifier = Modifier.weight(1f)) { Text("Add Field") }
                Button(onClick = {
                    if (name.isNotBlank() && fields.isNotEmpty()) {
                        vm.saveForm(FormTemplate(name = name.trim(), fields = fields))
                        nav.popBackStack()
                    }
                }, modifier = Modifier.weight(1f), enabled = name.isNotBlank()) { Text("Save Template") }
            }
        }
    }
}
