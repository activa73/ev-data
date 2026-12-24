package com.activa73.evdata.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.activa73.evdata.domain.model.InterfaceColor

@Composable
fun EvDataTheme(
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
