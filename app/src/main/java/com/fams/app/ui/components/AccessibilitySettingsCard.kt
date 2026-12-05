package com.fams.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fams.app.ui.i18n.AppLanguage
import com.fams.app.ui.i18n.FontScaleOption
import com.fams.app.ui.i18n.LocalAppSettings
import com.fams.app.ui.i18n.LocalAppStrings

/**
 * Shared Accessibility & Localization settings card for switching
 * between English / Amharic and adjusting global font scaling.
 */
@Composable
fun AccessibilitySettingsCard(modifier: Modifier = Modifier) {
    val strings = LocalAppStrings.current
    val settings = LocalAppSettings.current

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(strings.accessibilityAndLanguage, style = MaterialTheme.typography.titleMedium)
            HorizontalDivider()

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Language, contentDescription = strings.language)
                Text(strings.language, style = MaterialTheme.typography.labelLarge)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.values().forEach { lang ->
                    FilterChip(
                        selected = settings.language == lang,
                        onClick = { settings.onLanguageChange(lang) },
                        label = { Text(lang.label) }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.FormatSize, contentDescription = strings.textSize)
                Text(strings.textSize, style = MaterialTheme.typography.labelLarge)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val options = listOf(
                    FontScaleOption.NORMAL to strings.sizeNormal,
                    FontScaleOption.LARGE to strings.sizeLarge,
                    FontScaleOption.EXTRA_LARGE to strings.sizeExtraLarge
                )
                options.forEach { (option, label) ->
                    FilterChip(
                        selected = settings.fontScale == option,
                        onClick = { settings.onFontScaleChange(option) },
                        label = { Text(label) }
                    )
                }
            }
        }
    }
}
