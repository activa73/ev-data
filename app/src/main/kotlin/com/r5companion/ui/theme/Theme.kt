package com.r5companion.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.r5companion.domain.model.InterfaceColor

@Composable
fun R5CompanionTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    interfaceColor: InterfaceColor = InterfaceColor.DEFAULT,
    content: @Composable () -> Unit,
) {
    val colorScheme = colorSchemeFor(interfaceColor, darkTheme)

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
