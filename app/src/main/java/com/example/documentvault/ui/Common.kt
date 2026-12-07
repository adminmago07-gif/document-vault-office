package com.example.documentvault.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.documentvault.data.model.ExtractedField

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit) =
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(text) }

@Composable
fun FieldCard(
    field: ExtractedField,
    displayValue: String = field.value,
    highConfidenceThreshold: Double = .90,
    reviewConfidenceThreshold: Double = .70,
    onEdit: () -> Unit,
    onCopy: () -> Unit
) {
    val borderColor = when {
        field.confidence < reviewConfidenceThreshold -> MaterialTheme.colorScheme.error
        field.confidence < highConfidenceThreshold -> MaterialTheme.colorScheme.tertiary
        else -> null
    }
    OutlinedCard(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        border = BorderStroke(1.dp, borderColor ?: MaterialTheme.colorScheme.outline)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(field.label, style = MaterialTheme.typography.labelLarge)
                Text("${(field.confidence * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            }
            Text(displayValue, style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    field.confidence >= highConfidenceThreshold -> "High confidence — review recommended"
                    field.confidence >= reviewConfidenceThreshold -> "Verify this field before saving"
                    else -> "Low confidence — manual confirmation required"
                },
                style = MaterialTheme.typography.labelSmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onEdit) { Text("Edit") }
                OutlinedButton(onClick = onCopy) { Text("Copy") }
            }
        }
    }
}
