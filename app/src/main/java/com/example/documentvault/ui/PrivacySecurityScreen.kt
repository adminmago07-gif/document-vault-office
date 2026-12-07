package com.example.documentvault.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySecurityScreen(nav: NavHostController) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Privacy & Security") },
                navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Data stays on this device", style = MaterialTheme.typography.headlineSmall)
            Text("The core workflow is offline-first. The manifest does not request INTERNET permission.")

            Text("Stored information", style = MaterialTheme.typography.titleMedium)
            Text("Verified and pending document fields, profile details and app settings are encrypted with AES-GCM before Room storage. Original scan photos are separately encrypted in app-private files.")

            Text("Processing", style = MaterialTheme.typography.titleMedium)
            Text("OCR and parsing run on-device. Smart Scan is an optional Google Play services scanner feature. The app includes no analytics or document upload code.")

            Text("Aadhaar", style = MaterialTheme.typography.titleMedium)
            Text("Aadhaar numbers are masked by default. Settings requires device authentication before revealing sensitive values by default; copying still requires an explicit action. OCR results are not an authenticity check.")

            Text("Autofill", style = MaterialTheme.typography.titleMedium)
            Text("Android Autofill is opt-in. It provides verified values from the profile selected in Settings only when Android requests them. The app does not submit forms.")

            Text("Permissions", style = MaterialTheme.typography.titleMedium)
            Text("The core scanner requests CAMERA. It does not request contacts, SMS, call logs, location, microphone or Accessibility permission.")

            Text("Deletion", style = MaterialTheme.typography.titleMedium)
            Text("Settings includes Delete Aadhaar Data, Delete RC Data and Delete All Data. The verification screen can delete an original scan image while retaining its extracted fields.")

            Text("Backup", style = MaterialTheme.typography.titleMedium)
            Text("Export Encrypted Backup creates a password-protected backup. Use a strong password and keep it safe; the app does not store it. Plaintext JSON or CSV export is not provided.")
        }
    }
}
