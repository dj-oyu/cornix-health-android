package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettings
import com.example.model.CORNIX_BT_SLOTS
import com.example.model.CORNIX_LAYER_COUNT
import com.example.model.CornixKeymap
import com.example.protocol.CornixLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val Context.cornixDataStore by preferencesDataStore(name = "cornix_monitor_prefs")

class SettingsRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val keymapFile: File get() = File(context.filesDir, "cornix_saved_keymap.json")

    private object Keys {
        val NOTIFY_LOW_BAT = booleanPreferencesKey("notify_low_battery")
        val LOW_BAT_THRESHOLD = intPreferencesKey("low_battery_threshold")
        val CENTRAL_DELAY_MS = intPreferencesKey("central_delay_ms")
        val LED_BRIGHTNESS = intPreferencesKey("led_brightness")
        val LED_FLAGS = intPreferencesKey("led_flags")
        val CHARGE_BRIGHTNESS = intPreferencesKey("charge_brightness")
        fun btName(idx: Int) = stringPreferencesKey("bt_name_$idx")
        fun layerName(idx: Int) = stringPreferencesKey("layer_name_$idx")
        fun layerColor(idx: Int) = intPreferencesKey("layer_color_$idx")
    }

    val settingsFlow: Flow<AppSettings> = context.cornixDataStore.data.map { prefs ->
        val defaults = AppSettings()
        AppSettings(
            btNames = List(CORNIX_BT_SLOTS) { i -> prefs[Keys.btName(i)] ?: defaults.btNames[i] },
            layerNames = List(CORNIX_LAYER_COUNT) { i -> prefs[Keys.layerName(i)] ?: defaults.layerNames[i] },
            layerColors = List(CORNIX_LAYER_COUNT) { i -> prefs[Keys.layerColor(i)] ?: defaults.layerColors[i] },
            notifyLowBattery = prefs[Keys.NOTIFY_LOW_BAT] ?: defaults.notifyLowBattery,
            lowBatteryThreshold = prefs[Keys.LOW_BAT_THRESHOLD] ?: defaults.lowBatteryThreshold,
            centralDelayMs = prefs[Keys.CENTRAL_DELAY_MS] ?: defaults.centralDelayMs,
            ledBrightness = prefs[Keys.LED_BRIGHTNESS] ?: defaults.ledBrightness,
            ledFlags = prefs[Keys.LED_FLAGS] ?: defaults.ledFlags,
            chargeBrightness = prefs[Keys.CHARGE_BRIGHTNESS],
        )
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.cornixDataStore.edit { prefs ->
            settings.btNames.forEachIndexed { idx, value -> prefs[Keys.btName(idx)] = value }
            settings.layerNames.forEachIndexed { idx, value -> prefs[Keys.layerName(idx)] = value }
            settings.layerColors.forEachIndexed { idx, value -> prefs[Keys.layerColor(idx)] = value }
            prefs[Keys.NOTIFY_LOW_BAT] = settings.notifyLowBattery
            prefs[Keys.LOW_BAT_THRESHOLD] = settings.lowBatteryThreshold.coerceIn(5, 50)
            prefs[Keys.CENTRAL_DELAY_MS] = settings.centralDelayMs.coerceIn(0, 20)
            prefs[Keys.LED_BRIGHTNESS] = settings.ledBrightness.coerceIn(0, 100)
            prefs[Keys.LED_FLAGS] = settings.ledFlags and 0x07
            settings.chargeBrightness?.let { prefs[Keys.CHARGE_BRIGHTNESS] = it.coerceIn(0, 100) }
        }
    }

    suspend fun loadSavedKeymap(): CornixKeymap = withContext(Dispatchers.IO) {
        runCatching {
            if (keymapFile.exists()) {
                json.decodeFromString<CornixKeymap>(keymapFile.readText())
            } else {
                CornixLayout.defaultCornixKeymap()
            }
        }.getOrElse {
            CornixLayout.defaultCornixKeymap()
        }
    }

    suspend fun saveKeymap(keymap: CornixKeymap) = withContext(Dispatchers.IO) {
        runCatching {
            keymapFile.writeText(json.encodeToString(keymap))
        }
    }
}
