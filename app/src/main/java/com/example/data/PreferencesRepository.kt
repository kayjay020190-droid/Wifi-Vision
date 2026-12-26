package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.waveSightDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wavesight_preferences"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val IS_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        val SENSITIVITY_PRESET = stringPreferencesKey("sensitivity_preset")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val ROOM_VIEW_MODE = stringPreferencesKey("room_view_mode")
        val ROOM_SIZE = stringPreferencesKey("room_size")
        val SHOW_SKELETON = booleanPreferencesKey("show_skeleton")
        val ROOM_LANDMARKS = stringPreferencesKey("room_landmarks")
    }

    val preferences: Flow<AppPreferences> = context.waveSightDataStore.data.map { prefs ->
        val presetName = prefs[Keys.SENSITIVITY_PRESET]
        val preset = SensitivityPreset.entries.firstOrNull { it.name == presetName }
            ?: SensitivityPreset.MEDIUM
        val viewMode = RoomViewMode.entries.firstOrNull { it.name == prefs[Keys.ROOM_VIEW_MODE] }
            ?: RoomViewMode.ROOM_3D
        val roomSize = RoomSize.entries.firstOrNull { it.name == prefs[Keys.ROOM_SIZE] }
            ?: RoomSize.MEDIUM
        val landmarks = prefs[Keys.ROOM_LANDMARKS]?.let { RoomMath.deserializeLandmarks(it) }
            ?: emptyList()

        AppPreferences(
            isDarkTheme = prefs[Keys.IS_DARK_THEME] ?: true,
            sensitivityPreset = preset,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            roomViewMode = viewMode,
            roomSize = roomSize,
            showSkeleton = prefs[Keys.SHOW_SKELETON] ?: true,
            roomLandmarks = landmarks
        )
    }

    suspend fun setDarkTheme(isDark: Boolean) {
        context.waveSightDataStore.edit { prefs ->
            prefs[Keys.IS_DARK_THEME] = isDark
        }
    }

    suspend fun setSensitivityPreset(preset: SensitivityPreset) {
        context.waveSightDataStore.edit { prefs ->
            prefs[Keys.SENSITIVITY_PRESET] = preset.name
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.waveSightDataStore.edit { prefs ->
            prefs[Keys.HAPTICS_ENABLED] = enabled
        }
    }

    suspend fun setRoomViewMode(mode: RoomViewMode) {
        context.waveSightDataStore.edit { prefs ->
            prefs[Keys.ROOM_VIEW_MODE] = mode.name
        }
    }

    suspend fun setRoomSize(size: RoomSize) {
        context.waveSightDataStore.edit { prefs ->
            prefs[Keys.ROOM_SIZE] = size.name
        }
    }

    suspend fun setShowSkeleton(show: Boolean) {
        context.waveSightDataStore.edit { prefs ->
            prefs[Keys.SHOW_SKELETON] = show
        }
    }

    suspend fun setRoomLandmarks(landmarks: List<RoomLandmark>) {
        context.waveSightDataStore.edit { prefs ->
            prefs[Keys.ROOM_LANDMARKS] = RoomMath.serializeLandmarks(landmarks)
        }
    }
}
