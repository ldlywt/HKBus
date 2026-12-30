package com.ldlywt.hkbuseta

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ldlywt.hkbuseta.data.AppLanguage
import com.ldlywt.hkbuseta.data.Prefs
import com.ldlywt.hkbuseta.ui.HkBusEtaApp
import java.util.Locale

class MainActivity : ComponentActivity() {

    companion object {
        /**
         * Real system locale, captured when the class is first loaded
         * (before attachBaseContext applies any in-app override). Without
         * this, switching back to "follow system" after picking a language
         * would keep the override until the process restarts, because
         * Locale.setDefault() below is process-wide.
         */
        val systemLocale: Locale = Locale.getDefault()
    }

    /**
     * In-app language switch: wrap the base context with the chosen locale
     * so string resources resolve from values / values-zh-rCN / values-zh-rHK.
     * "Follow system" leaves the context untouched.
     */
    override fun attachBaseContext(newBase: Context) {
        val language = Prefs.peekLanguage(newBase)
        val locale: Locale? = when (language) {
            AppLanguage.SIMPLIFIED -> Locale("zh", "CN")
            AppLanguage.TRADITIONAL -> Locale("zh", "HK")
            AppLanguage.ENGLISH -> Locale.ENGLISH
            AppLanguage.SYSTEM -> null
        }
        if (locale == null) {
            Locale.setDefault(systemLocale)
            super.attachBaseContext(newBase)
            return
        }
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    HkBusEtaApp(
                        vm = vm,
                        onLanguageChanged = { recreate() },
                    )
                }
            }
        }
    }
}
