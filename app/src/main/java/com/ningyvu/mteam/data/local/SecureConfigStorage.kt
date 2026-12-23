package com.ningyvu.mteam.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.ningyvu.mteam.data.model.AppConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface ConfigStore {
    val configFlow: StateFlow<AppConfig>
    fun currentConfig(): AppConfig
    fun saveConfig(config: AppConfig)
    fun updateShowAdult(showAdult: Boolean)
    fun updateIncludePrerelease(includePrerelease: Boolean)
    fun clearApiKey()
}

class SecureConfigStorage(context: Context) : ConfigStore {
    private val prefs: SharedPreferences = createPreferences(context.applicationContext)
    private val _configFlow = MutableStateFlow(readConfig())

    override val configFlow: StateFlow<AppConfig> = _configFlow.asStateFlow()

    override fun currentConfig(): AppConfig = _configFlow.value

    override fun saveConfig(config: AppConfig) {
        val sanitized = config.copy(
            apiKey = config.apiKey.trim(),
            baseUrl = normalizeBaseUrl(config.baseUrl),
            userAgent = config.userAgent.trim().ifBlank { AppConfig.DEFAULT_USER_AGENT },
        )
        prefs.edit()
            .putString(KEY_API_KEY, sanitized.apiKey)
            .putString(KEY_BASE_URL, sanitized.baseUrl)
            .putString(KEY_USER_AGENT, sanitized.userAgent)
            .putBoolean(KEY_SHOW_ADULT, sanitized.showAdult)
            .putBoolean(KEY_INCLUDE_PRERELEASE, sanitized.includePrerelease)
            .apply()
        _configFlow.value = sanitized
    }

    override fun updateShowAdult(showAdult: Boolean) {
        val updated = _configFlow.value.copy(showAdult = showAdult)
        prefs.edit().putBoolean(KEY_SHOW_ADULT, showAdult).apply()
        _configFlow.value = updated
    }

    override fun updateIncludePrerelease(includePrerelease: Boolean) {
        val updated = _configFlow.value.copy(includePrerelease = includePrerelease)
        prefs.edit().putBoolean(KEY_INCLUDE_PRERELEASE, includePrerelease).apply()
        _configFlow.value = updated
    }

    override fun clearApiKey() {
        val updated = _configFlow.value.copy(apiKey = "")
        prefs.edit().remove(KEY_API_KEY).apply()
        _configFlow.value = updated
    }

    private fun readConfig(): AppConfig {
        return AppConfig(
            apiKey = prefs.getString(KEY_API_KEY, "").orEmpty(),
            baseUrl = normalizeBaseUrl(prefs.getString(KEY_BASE_URL, AppConfig.DEFAULT_BASE_URL)),
            userAgent = prefs.getString(KEY_USER_AGENT, AppConfig.DEFAULT_USER_AGENT)
                ?.takeIf { it.isNotBlank() } ?: AppConfig.DEFAULT_USER_AGENT,
            showAdult = prefs.getBoolean(KEY_SHOW_ADULT, false),
            includePrerelease = prefs.getBoolean(
                KEY_INCLUDE_PRERELEASE,
                com.ningyvu.mteam.BuildConfig.VERSION_NAME.contains("-"),
            ),
        )
    }

    companion object {
        private const val TAG = "SecureConfigStorage"
        private const val PREF_FILE_NAME = "mteam_secure_config"
        private const val FALLBACK_PREF_NAME = "mteam_config_fallback"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_USER_AGENT = "user_agent"
        private const val KEY_SHOW_ADULT = "show_adult"
        private const val KEY_INCLUDE_PRERELEASE = "include_prerelease"

        fun normalizeBaseUrl(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return AppConfig.DEFAULT_BASE_URL
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            return withScheme.trimEnd('/')
        }

        private fun createPreferences(context: Context): SharedPreferences {
            return try {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    PREF_FILE_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
            } catch (e: Exception) {
                Log.w(TAG, "EncryptedSharedPreferences unavailable, falling back to private prefs", e)
                context.getSharedPreferences(FALLBACK_PREF_NAME, Context.MODE_PRIVATE)
            }
        }
    }
}
