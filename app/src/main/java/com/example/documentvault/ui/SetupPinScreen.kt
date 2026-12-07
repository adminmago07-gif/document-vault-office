package com.example.documentvault.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** Pehli baar app kholne par PIN banwana. Iske baad app har baar kholne par PIN maangegi. */
@Composable
fun SetupPinScreen(onPinSet: (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("App ka PIN banayein", style = MaterialTheme.typography.headlineSmall)
        Text("Ye PIN har baar app kholne par maanga jayega (4 se 8 digit).", Modifier.padding(vertical = 12.dp))
        OutlinedTextField(
            value = first,
            onValueChange = { first = it.filter(Char::isDigit).take(8); error = null },
            label = { Text("Naya PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = second,
            onValueChange = { second = it.filter(Char::isDigit).take(8); error = null },
            label = { Text("PIN dobara") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        Button(
            onClick = {
                error = when {
                    first.length < 4 -> "PIN kam se kam 4 digit ka hona chahiye"
                    first != second -> "Dono PIN alag hain, dobara daalein"
                    else -> null
                }
                if (error == null) onPinSet(first)
            },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        ) { Text("PIN save karo") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
    }
}
