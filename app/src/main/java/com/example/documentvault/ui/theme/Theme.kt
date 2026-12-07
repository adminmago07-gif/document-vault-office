package com.example.documentvault.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val VaultLightColors = lightColorScheme(
    primary = Color(0xFF5146B8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9E6FF),
    onPrimaryContainer = Color(0xFF21195E),
    secondary = Color(0xFF137C78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFB9F1EA),
    background = Color(0xFFF7F6FB),
    surface = Color(0xFFFFFBFF),
    surfaceVariant = Color(0xFFEAE7F1),
    outline = Color(0xFF797584)
)

private val VaultDarkColors = darkColorScheme(
    primary = Color(0xFFC8C1FF),
    onPrimary = Color(0xFF2B247A),
    primaryContainer = Color(0xFF3C348C),
    onPrimaryContainer = Color(0xFFE9E6FF),
    secondary = Color(0xFF80D7CE),
    onSecondary = Color(0xFF003733),
    secondaryContainer = Color(0xFF00504B),
    background = Color(0xFF111018),
    surface = Color(0xFF191720),
    surfaceVariant = Color(0xFF35323E),
    outline = Color(0xFF918D9B)
)

@Composable
fun DocumentVaultTheme(content: @Composable () -> Unit) {
    val colorScheme = if (isSystemInDarkTheme()) {
        VaultDarkColors
    } else {
        VaultLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
