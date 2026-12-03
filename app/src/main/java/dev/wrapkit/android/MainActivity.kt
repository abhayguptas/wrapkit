package dev.wrapkit.android

import android.app.LocaleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import dagger.hilt.android.AndroidEntryPoint
import dev.wrapkit.core.i18n.LanguageCatalog
import java.util.Locale

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    private val viewModel: WrapKitViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { viewModel.loadedPreferences.value == null }
        enableEdgeToEdge()

        syncSystemAppLocaleIfChangedOnResume()

        if (savedInstanceState == null) {
            viewModel.handleIncomingIntent(intent)
        }

        setContent {
            WrapKitAppRoot(
                viewModel = viewModel,
                activity = this,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        syncSystemAppLocaleIfChangedOnResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleIncomingIntent(intent)
    }

    private fun syncSystemAppLocaleIfChangedOnResume() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = getSystemService(LocaleManager::class.java) ?: return
            val sysLocales = lm.applicationLocales
            val loaded = viewModel.loadedPreferences.value ?: return
            if (!sysLocales.isEmpty) {
                val tag = LanguageCatalog.normalizeTag(sysLocales[0].toLanguageTag())
                if (tag in setOf("en", "hi") && loaded.appLanguageTag != tag) {
                    viewModel.setAppLanguageTag(tag)
                }
            }
        }
    }

    internal fun applyPlatformAppLocale(preferredTag: String) {
        val effective = LanguageCatalog.resolveEffectiveTag(preferredTag)
        Locale.setDefault(Locale.forLanguageTag(if (effective == "hi") "hi-IN" else effective))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = getSystemService(LocaleManager::class.java) ?: return
            val targetList = if (preferredTag == "system") {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(effective)
            }
            if (lm.applicationLocales != targetList) {
                lm.applicationLocales = targetList
            }
        }
    }
}
