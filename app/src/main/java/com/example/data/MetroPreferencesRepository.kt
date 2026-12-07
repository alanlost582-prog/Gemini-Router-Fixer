package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PrivilegeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.metroDataStore: DataStore<Preferences> by preferencesDataStore(name = "metro_prefs")

enum class MetroAccent(val label: String, val hex: Long) {
  COBALT("Azul Cobalto", 0xFF0078D7),
  CYAN("Cian Terminal", 0xFF00B7C3),
  EMERALD("Esmeralda", 0xFF107C10),
  AMBER("Ámbar Alto Contraste", 0xFFFFB900),
}

data class MetroUserPrefs(
  val darkHighContrast: Boolean = true,
  val preferredPrivilege: PrivilegeSource = PrivilegeSource.AUTO,
  val accent: MetroAccent = MetroAccent.COBALT,
)

class MetroPreferencesRepository(private val context: Context) {

  private val darkKey = booleanPreferencesKey("dark_high_contrast")
  private val privilegeKey = stringPreferencesKey("preferred_privilege")
  private val accentKey = stringPreferencesKey("metro_accent")

  val preferences: Flow<MetroUserPrefs> =
    context.metroDataStore.data.map { prefs ->
      val priv =
        prefs[privilegeKey]?.let { name ->
          runCatching { PrivilegeSource.valueOf(name) }.getOrNull()
        } ?: PrivilegeSource.AUTO
      val accent =
        prefs[accentKey]?.let { name ->
          runCatching { MetroAccent.valueOf(name) }.getOrNull()
        } ?: MetroAccent.COBALT
      MetroUserPrefs(
        darkHighContrast = prefs[darkKey] ?: true,
        preferredPrivilege = priv,
        accent = accent,
      )
    }

  suspend fun setDarkHighContrast(enabled: Boolean) {
    context.metroDataStore.edit { it[darkKey] = enabled }
  }

  suspend fun setPreferredPrivilege(source: PrivilegeSource) {
    context.metroDataStore.edit { it[privilegeKey] = source.name }
  }

  suspend fun setAccent(accent: MetroAccent) {
    context.metroDataStore.edit { it[accentKey] = accent.name }
  }
}
