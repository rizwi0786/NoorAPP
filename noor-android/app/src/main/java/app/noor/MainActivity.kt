package app.noor

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.core.os.LocaleListCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.noor.data.prefs.AppSettings
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.AppLanguage
import app.noor.ui.navigation.DeepLinks
import app.noor.ui.navigation.NoorApp
import app.noor.ui.theme.NoorTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    val settings: StateFlow<AppSettings?> = settings.settings
        .map<AppSettings, AppSettings?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The screen a widget asked for, until the app has gone there. */
    val open = MutableStateFlow<String?>(null)
}

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // S01: hold the splash only until preferences load (no long blocking animation).
        splash.setKeepOnScreenCondition { vm.settings.value == null }
        enableEdgeToEdge()
        // A widget tap that started the app (not a rotation, which keeps what the view model holds).
        if (savedInstanceState == null) vm.open.value = DeepLinks.route(intent)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val open by vm.open.collectAsStateWithLifecycle()
            val s = settings ?: return@setContent
            androidx.compose.runtime.LaunchedEffect(s.quoteFonts) { app.noor.ui.theme.ScriptStyles.prefs = s.quoteFonts }
            NoorTheme(themeMode = s.themeMode) {
                NoorApp(settings = s, open = open, onOpened = { vm.open.value = null })
            }
        }
    }

    /** A widget tap while the app was already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        DeepLinks.route(intent)?.let { vm.open.value = it }
    }

    companion object {
        /** Applies the per-app language (Android 13+ system per-app language; AppCompat back-port below). */
        fun applyLanguage(language: AppLanguage) {
            val locales = language.tag?.let { LocaleListCompat.forLanguageTags(it) } ?: LocaleListCompat.getEmptyLocaleList()
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }
}
