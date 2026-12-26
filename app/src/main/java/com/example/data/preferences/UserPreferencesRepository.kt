package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.EqualizerPreset
import com.example.data.model.RepeatModeOption
import com.example.data.model.SortOption
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ondaDataStore: DataStore<Preferences> by preferencesDataStore(name = "onda_prefs")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val skipShortClips: Boolean = true,
    val sortOption: SortOption = SortOption.TITLE,
    val sortAscending: Boolean = true,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val playbackSpeed: Float = 1.0f,
    val lastTrackUri: String? = null,
    val eqEnabled: Boolean = false,
    val eqPresetName: String = EqualizerPreset.FLAT.name,
    val eqBassBoost: Float = 0f,
    val eqBandLevelsCsv: String = ""
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val SKIP_SHORT_CLIPS = booleanPreferencesKey("skip_short_clips")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val SORT_ASCENDING = booleanPreferencesKey("sort_ascending")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val LAST_TRACK_URI = stringPreferencesKey("last_track_uri")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET_NAME = stringPreferencesKey("eq_preset_name")
        val EQ_BASS_BOOST = floatPreferencesKey("eq_bass_boost")
        val EQ_BAND_LEVELS_CSV = stringPreferencesKey("eq_band_levels_csv")
    }

    val preferences: Flow<UserPreferences> = context.ondaDataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.DARK,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            skipShortClips = prefs[Keys.SKIP_SHORT_CLIPS] ?: true,
            sortOption = prefs[Keys.SORT_OPTION]?.let {
                runCatching { SortOption.valueOf(it) }.getOrNull()
            } ?: SortOption.TITLE,
            sortAscending = prefs[Keys.SORT_ASCENDING] ?: true,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            repeatMode = prefs[Keys.REPEAT_MODE]?.let {
                runCatching { RepeatModeOption.valueOf(it) }.getOrNull()
            } ?: RepeatModeOption.OFF,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            lastTrackUri = prefs[Keys.LAST_TRACK_URI],
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            eqPresetName = prefs[Keys.EQ_PRESET_NAME] ?: EqualizerPreset.FLAT.name,
            eqBassBoost = prefs[Keys.EQ_BASS_BOOST] ?: 0f,
            eqBandLevelsCsv = prefs[Keys.EQ_BAND_LEVELS_CSV] ?: ""
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.ondaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.ondaDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setSkipShortClips(enabled: Boolean) {
        context.ondaDataStore.edit { it[Keys.SKIP_SHORT_CLIPS] = enabled }
    }

    suspend fun setSort(option: SortOption, ascending: Boolean) {
        context.ondaDataStore.edit {
            it[Keys.SORT_OPTION] = option.name
            it[Keys.SORT_ASCENDING] = ascending
        }
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        context.ondaDataStore.edit { it[Keys.SHUFFLE_ENABLED] = enabled }
    }

    suspend fun setRepeatMode(mode: RepeatModeOption) {
        context.ondaDataStore.edit { it[Keys.REPEAT_MODE] = mode.name }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.ondaDataStore.edit { it[Keys.PLAYBACK_SPEED] = speed }
    }

    suspend fun setLastTrackUri(uri: String?) {
        context.ondaDataStore.edit {
            if (uri == null) it.remove(Keys.LAST_TRACK_URI) else it[Keys.LAST_TRACK_URI] = uri
        }
    }

    suspend fun setEqState(
        enabled: Boolean,
        presetName: String?,
        bassBoost: Float,
        bandLevels: List<Float>
    ) {
        context.ondaDataStore.edit {
            it[Keys.EQ_ENABLED] = enabled
            it[Keys.EQ_PRESET_NAME] = presetName ?: "CUSTOM"
            it[Keys.EQ_BASS_BOOST] = bassBoost
            it[Keys.EQ_BAND_LEVELS_CSV] = bandLevels.joinToString(",")
        }
    }
}
