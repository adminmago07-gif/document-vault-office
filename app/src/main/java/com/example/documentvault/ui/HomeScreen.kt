package com.example.documentvault.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.example.documentvault.data.model.DocumentType
import com.example.documentvault.ui.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: NavHostController, vm: AppViewModel) {
    val docs by vm.documents.collectAsState(initial = emptyList())
    val profiles by vm.profiles.collectAsState(initial = emptyList())
    val activeProfile = profiles.firstOrNull { it.id == vm.settingsState.selectedProfileId }
    val activity = LocalActivity.current

    DisposableEffect(activity, vm.settingsState.preventScreenshots, docs.isNotEmpty()) {
        if (docs.isNotEmpty() && vm.settingsState.preventScreenshots) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Document Vault") },
                actions = { IconButton({ nav.navigate("settings") }) { Icon(Icons.Default.Settings, "Settings") } }
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Your documents, ready when you need them", style = MaterialTheme.typography.titleLarge)
                        Text("Scans are grouped under the selected profile and stored securely on this device.", style = MaterialTheme.typography.bodyMedium)
                        Text("Active profile: ${activeProfile?.name ?: "Setting up"}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallAction("Scan Aadhaar", Icons.Default.CreditCard) { nav.navigate("scan") }
                    SmallAction("Scan RC", Icons.Default.DirectionsCar) { nav.navigate("scan") }
                    SmallAction("Scan PAN", Icons.Default.CreditCard) { nav.navigate("scan") }
                }
            }
            item {
                val session = vm.sheetSession
                PrimaryButton(if (session == null) "Google Sheet se judein" else "Google Sheet • ${session.userName} ✓") { nav.navigate("sheet") }
            }
            item { PrimaryButton("Fill a Form") { nav.navigate("forms") } }
            item { PrimaryButton("Create Form Template") { nav.navigate("form_builder") } }
            item { Text("Saved Documents", style = MaterialTheme.typography.titleLarge) }
            if (docs.isEmpty()) {
                item { Card(Modifier.fillMaxWidth()) { Text("No documents saved yet.", Modifier.padding(16.dp)) } }
            } else {
                items(docs, key = { it.id }) { document ->
                    Card(
                        onClick = { nav.navigate("verify/${document.id}") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (document.type == DocumentType.RC) Icons.Default.DirectionsCar else Icons.Default.CreditCard, null)
                            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                                Text(
                                    if (document.verified) document.title else "${document.type.name} • Review required",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                val identifier = document.fields.firstOrNull {
                                    it.key == "aadhaarNumber" || it.key == "registrationNumber" || it.key == "panNumber"
                                }
                                if (document.verified && identifier != null) Text(maskIdentifier(identifier.key, identifier.value))
                                Text(
                                    profiles.firstOrNull { it.id == document.profileId }?.name ?: "Profile",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (document.verified) Icon(Icons.Default.Lock, "Encrypted")
                            else Text("Review", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            item {
                Text(
                    "Forms are never submitted automatically. Review values and use the destination form's own Submit button.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun RowScope.SmallAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.weight(1f)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null)
            Text(label, Modifier.padding(top = 8.dp))
        }
    }
}

private fun maskIdentifier(key: String, value: String): String = when (key) {
    "aadhaarNumber" -> value.filter(Char::isDigit).let { if (it.length == 12) "XXXX XXXX ${it.takeLast(4)}" else "XXXX" }
    else -> "••••${value.takeLast(4)}"
}
