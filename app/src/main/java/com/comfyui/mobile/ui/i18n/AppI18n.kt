package com.comfyui.mobile.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppLanguage(val code: String, val displayName: String) {
    ZH("zh", "简体中文"),
    EN("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ZH
    }
}

object AppI18n {
    private val _language = MutableStateFlow(AppLanguage.ZH)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    val current: AppLanguage
        get() = _language.value

    val isEnglish: Boolean
        get() = _language.value == AppLanguage.EN

    fun setLanguage(lang: AppLanguage) {
        _language.value = lang
    }

    fun tr(zh: String, en: String): String =
        if (_language.value == AppLanguage.EN) en else zh
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ZH }

@Composable
@ReadOnlyComposable
fun tr(zh: String, en: String): String =
    if (LocalAppLanguage.current == AppLanguage.EN) en else zh
