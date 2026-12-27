package com.cartune.player.data.model

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

enum class AppLanguage(val languageTag: String, val nativeLabel: String) {
    SYSTEM("", ""),
    ENGLISH("en", "English"),
    CHINESE_SIMPLIFIED("zh-CN", "简体中文"),
    CHINESE_TRADITIONAL("zh-TW", "繁體中文"),
    JAPANESE("ja", "日本語"),
    KOREAN("ko", "한국어"),
    FRENCH("fr", "Français"),
    SPANISH("es", "Español");

    companion object {
        fun fromLanguageTag(tag: String?): AppLanguage {
            if (tag.isNullOrBlank()) return SYSTEM
            val normalized = tag.trim().replace('_', '-').lowercase()
            return when {
                normalized.startsWith("zh-hant") ||
                    normalized == "zh-tw" ||
                    normalized == "zh-hk" ||
                    normalized == "zh-mo" -> CHINESE_TRADITIONAL
                normalized.startsWith("zh") -> CHINESE_SIMPLIFIED
                normalized.startsWith("ja") -> JAPANESE
                normalized.startsWith("ko") -> KOREAN
                normalized.startsWith("fr") -> FRENCH
                normalized.startsWith("es") -> SPANISH
                normalized.startsWith("en") -> ENGLISH
                else -> SYSTEM
            }
        }

        fun current(): AppLanguage {
            val locales = AppCompatDelegate.getApplicationLocales()
            if (locales.isEmpty) return SYSTEM
            return fromLanguageTag(locales.toLanguageTags().substringBefore(','))
        }

        fun apply(language: AppLanguage) {
            val list = if (language == SYSTEM) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(language.languageTag)
            }
            AppCompatDelegate.setApplicationLocales(list)
        }
    }
}

/**
 * Wraps a Service/CarContext with the active AppCompat per-app locale so background
 * surfaces (Android Auto browse tree, notifications, CarAppService) update reliably.
 */
fun Context.localizedContext(): Context {
    val appLocales = AppCompatDelegate.getApplicationLocales()
    if (appLocales.isEmpty) return this
    val config = Configuration(resources.configuration)
    config.setLocales(LocaleList.forLanguageTags(appLocales.toLanguageTags()))
    return createConfigurationContext(config)
}
