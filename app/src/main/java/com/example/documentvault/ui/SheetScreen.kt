package com.example.documentvault.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.example.documentvault.ui.viewmodel.AppViewModel

/** Office Google Sheet: office PIN se connect, aur Sheet ka data search. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetScreen(nav: NavHostController, vm: AppViewModel) {
    var pin by remember { mutableStateOf("") }
    var server by remember { mutableStateOf(vm.sheet.serverUrl) }
    var showServer by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Map<String, String>>?>(null) }
    var searchMessage by remember { mutableStateOf<String?>(null) }
    val session = vm.sheetSession

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Google Sheet") },
                navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (session == null) {
                            Text("Office Sheet se judein", style = MaterialTheme.typography.titleMedium)
                            Text("Wahi PIN daalein jo Admin ne DocScan Users mein diya hai.", style = MaterialTheme.typography.bodySmall)
                            OutlinedTextField(
                                value = pin,
                                onValueChange = { pin = it.filter(Char::isDigit).take(6); message = null },
                                label = { Text("Office PIN") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    if (pin.length < 4) {
                                        message = "PIN kam se kam 4 digit"
                                    } else {
                                        busy = true
                                        message = "Connect ho raha hai…"
                                        vm.sheetLogin(pin) { error -> busy = false; pin = ""; message = error }
                                    }
                                },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Connect") }
                        } else {
                            Text("Connected ✓", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Text("${session.userName} (${if (session.role == "admin") "Admin" else "User"})")
                            Text("Document verify karte waqt \"Save + Google Sheet mein bhejo\" dabayein. Employee ka naam = profile ka naam.", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { vm.sheetDisconnect(); results = null }, modifier = Modifier.fillMaxWidth()) { Text("Disconnect") }
                        }
                        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        TextButton(onClick = { showServer = !showServer }) { Text(if (showServer) "Server setting chhupao" else "Server setting (sirf zaroorat par)") }
                        if (showServer) {
                            OutlinedTextField(server, { server = it }, label = { Text("Apps Script URL (/exec)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedButton(onClick = { vm.updateSheetServer(server); message = "Server URL save ho gaya" }, modifier = Modifier.fillMaxWidth()) { Text("Server URL save karo") }
                        }
                    }
                }
            }

            if (session != null) {
                item {
                    Text("Sheet mein search", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Naam, PAN, gaadi no., last 4 Aadhaar, date…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("" to "Sab", "aadhaar" to "Aadhaar", "pan" to "PAN", "rc" to "RC").forEach { (k, label) ->
                            FilterChip(selected = type == k, onClick = { type = k }, label = { Text(label) })
                        }
                    }
                    Button(
                        onClick = {
                            searchMessage = "Dhoondh rahe hain…"
                            vm.searchSheet(query.trim(), type) { rows, error ->
                                results = rows
                                searchMessage = error ?: if (rows.isNullOrEmpty()) "Kuch nahi mila" else "${rows.size} record mile"
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    ) { Text("Search") }
                    searchMessage?.let { Text(it, Modifier.padding(top = 6.dp)) }
                }
                items(results.orEmpty()) { row -> SheetRowCard(row) }
            }
        }
    }
}

private val sheetLabels = linkedMapOf(
    "employee" to "Employee", "name" to "Naam", "pan" to "PAN", "father" to "Pita", "aadhaar" to "Aadhaar",
    "dob" to "DOB", "gender" to "Gender", "address" to "Address", "pincode" to "Pincode",
    "reg_no" to "Vehicle No", "owner" to "Owner", "relation" to "S/W/D of", "reg_date" to "Reg Date",
    "valid_upto" to "Valid Upto", "chassis" to "Chassis", "engine" to "Engine", "fuel" to "Fuel",
    "maker_model" to "Maker/Model", "created_by" to "Entry by", "created_at" to "Entry time"
)

@Composable
private fun SheetRowCard(row: Map<String, String>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val type = row["type"].orEmpty().uppercase()
            val title = row["name"]?.takeIf(String::isNotBlank) ?: row["owner"]?.takeIf(String::isNotBlank) ?: row["reg_no"].orEmpty()
            Text("$type • $title", style = MaterialTheme.typography.titleMedium)
            sheetLabels.forEach { (k, label) ->
                val value = row[k].orEmpty()
                if (value.isNotBlank() && value != "false" && value != "true") {
                    Text("$label: $value", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
