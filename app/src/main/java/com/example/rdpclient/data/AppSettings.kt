package com.example.rdpclient.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("Système"),
    LIGHT("Clair"),
    DARK("Sombre"),
}

/** Réglages de l'application (valables pour tous les ordinateurs, rien n'est changé sur le PC). */
data class AppSettings(
    /** Sensibilité du pavé tactile, en % (20 à 200). */
    val pointerSensitivity: Int = 100,
    /** Le pointeur va plus loin quand le doigt bouge vite. */
    val pointerAcceleration: Boolean = true,
    /** Inverse le sens du défilement à deux doigts. */
    val invertScroll: Boolean = false,
    /** Petite vibration lors d'un appui long (glisser-déposer). */
    val haptics: Boolean = true,
    /** Orientation utilisée par les ordinateurs réglés sur « Par défaut ». */
    val defaultOrientation: OrientationMode = OrientationMode.LANDSCAPE,
    val keepScreenOn: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val autoReconnect: Boolean = true,
    /** Nom de ce téléphone vu par Windows ; vide = nom du modèle. */
    val clientName: String = "",
)

class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) {
        val new = transform(_settings.value)
        _settings.value = new
        prefs.edit()
            .putInt("pointerSensitivity", new.pointerSensitivity)
            .putBoolean("pointerAcceleration", new.pointerAcceleration)
            .putBoolean("invertScroll", new.invertScroll)
            .putBoolean("haptics", new.haptics)
            .putString("defaultOrientation", new.defaultOrientation.name)
            .putBoolean("keepScreenOn", new.keepScreenOn)
            .putString("theme", new.theme.name)
            .putBoolean("autoReconnect", new.autoReconnect)
            .putString("clientName", new.clientName)
            .apply()
    }

    private fun load(): AppSettings {
        // Ancienne valeur par défaut (60 %) : on passe à la nouvelle valeur par défaut (100 %).
        if (!prefs.getBoolean("sensitivity_v2", false)) {
            if (prefs.getInt("pointerSensitivity", 100) == 60) prefs.edit().remove("pointerSensitivity").apply()
            prefs.edit().putBoolean("sensitivity_v2", true).apply()
        }
        val d = AppSettings()
        return AppSettings(
            pointerSensitivity = prefs.getInt("pointerSensitivity", d.pointerSensitivity),
            pointerAcceleration = prefs.getBoolean("pointerAcceleration", d.pointerAcceleration),
            invertScroll = prefs.getBoolean("invertScroll", d.invertScroll),
            haptics = prefs.getBoolean("haptics", d.haptics),
            defaultOrientation = OrientationMode.entries
                .firstOrNull { it.name == prefs.getString("defaultOrientation", null) && it != OrientationMode.DEFAULT }
                ?: d.defaultOrientation,
            keepScreenOn = prefs.getBoolean("keepScreenOn", d.keepScreenOn),
            theme = ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: d.theme,
            autoReconnect = prefs.getBoolean("autoReconnect", d.autoReconnect),
            clientName = prefs.getString("clientName", d.clientName).orEmpty(),
        )
    }
}
