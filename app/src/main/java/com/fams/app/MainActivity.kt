package com.fams.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.rememberNavController
import com.fams.app.ui.components.OfflineStatusBanner
import com.fams.app.ui.i18n.AppPreferencesManager
import com.fams.app.ui.i18n.AppSettingsController
import com.fams.app.ui.i18n.LocalAppSettings
import com.fams.app.ui.i18n.LocalAppStrings
import com.fams.app.ui.i18n.stringsFor
import com.fams.app.ui.navigation.FAMSNavGraph
import com.fams.app.ui.navigation.NavRoutes
import com.fams.app.ui.session.SessionViewModel
import com.fams.app.ui.theme.FAMSTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val systemDark = isSystemInDarkTheme()
            var isDarkTheme by remember { mutableStateOf(systemDark) }
            var language by remember { mutableStateOf(AppPreferencesManager.loadLanguage(this)) }
            var fontScaleOption by remember { mutableStateOf(AppPreferencesManager.loadFontScale(this)) }
            val currentDensity = LocalDensity.current

            val controller = remember(language, fontScaleOption) {
                AppSettingsController(
                    language = language,
                    fontScale = fontScaleOption,
                    onLanguageChange = { newLang ->
                        language = newLang
                        AppPreferencesManager.saveLanguage(this, newLang)
                    },
                    onFontScaleChange = { newScale ->
                        fontScaleOption = newScale
                        AppPreferencesManager.saveFontScale(this, newScale)
                    }
                )
            }

            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = currentDensity.fontScale * fontScaleOption.factor
                ),
                LocalAppStrings provides stringsFor(language),
                LocalAppSettings provides controller
            ) {
                FAMSTheme(darkTheme = isDarkTheme) {
                    val navController = rememberNavController()
                    val sessionViewModel: SessionViewModel = viewModel(factory = SessionViewModel.Factory)

                    Column(modifier = Modifier.fillMaxSize()) {
                        OfflineStatusBanner()
                        FAMSNavGraph(
                            navController = navController,
                            startDestination = NavRoutes.LOGIN,
                            isDarkTheme = isDarkTheme,
                            onThemeToggle = { isDarkTheme = !isDarkTheme },
                            sessionViewModel = sessionViewModel
                        )
                    }
                }
            }
        }
    }
}
