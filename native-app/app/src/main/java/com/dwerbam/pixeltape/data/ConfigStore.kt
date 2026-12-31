package com.dwerbam.pixeltape.data

import android.content.Context
import androidx.room.Room
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/** Room para fuentes/cola; contraseñas en Keystore (EncryptedSharedPreferences). */
class ConfigStore private constructor(context: Context) {
    private val appCtx = context.applicationContext
    val db: PixelDatabase = Room.databaseBuilder(appCtx, PixelDatabase::class.java, "pixel-tape.db")
        .addMigrations(PixelDatabase.MIGRATION_1_2)
        .fallbackToDestructiveMigration()
        .build()
    val dao = db.dao()

    private val prefs = runCatching {
        val masterKey = MasterKey.Builder(appCtx)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            appCtx, "pixeltape_secrets", masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse { appCtx.getSharedPreferences("pixeltape_secrets_plain", Context.MODE_PRIVATE) }

    private val _sources = MutableStateFlow<List<Source>>(emptyList())
    val sources: StateFlow<List<Source>> = _sources.asStateFlow()

    private val _activeSourceId = MutableStateFlow<String?>(null)
    val activeSourceId: StateFlow<String?> = _activeSourceId.asStateFlow()

    private val _currentPath = MutableStateFlow("/")
    val currentPath: StateFlow<String> = _currentPath.asStateFlow()

    private val _language = MutableStateFlow("en")
    val language: StateFlow<String> = _language.asStateFlow()
    var languageCode: String
        get() = _language.value
        set(v) {
            _language.value = v.lowercase().ifBlank { "en" }
            folderPrefs.edit().putString("language", _language.value).apply()
        }

    // SAF destino (prefs normales, sin secretos).
    private val folderPrefs = appCtx.getSharedPreferences("pixeltape", Context.MODE_PRIVATE)

    // Orden/filtro de listados por pestaña (sin secretos): "NAME|0|ALL" etc.
    fun listPrefs(key: String): String = folderPrefs.getString(key, "") ?: ""
    fun setListPrefs(key: String, v: String) { folderPrefs.edit().putString(key, v).apply() }
    var folderTreeUri: String
        get() = folderPrefs.getString("folderTreeUri", "") ?: ""
        set(v) { folderPrefs.edit().putString("folderTreeUri", v).apply() }

    // Sesión de reproducción/UI (cola, posición, pestaña, scroll). Sin secretos.
    var sessionJson: String
        get() = folderPrefs.getString("sessionJson", "") ?: ""
        set(v) { folderPrefs.edit().putString("sessionJson", v).apply() }
    var folderName: String
        get() = folderPrefs.getString("folderName", "") ?: ""
        set(v) { folderPrefs.edit().putString("folderName", v).apply() }

    // Pines host -> sha256 hex.
    var certPins: Map<String, String>
        get() {
            val raw = prefs.getString("certPins", "") ?: ""
            if (raw.isBlank()) return emptyMap()
            return raw.split("\n").mapNotNull {
                val p = it.split("=", limit = 2)
                if (p.size == 2) p[0].lowercase() to p[1].lowercase() else null
            }.toMap()
        }
        set(v) {
            prefs.edit().putString("certPins", v.entries.joinToString("\n") { "${it.key.lowercase()}=${it.value.lowercase()}" }).apply()
        }

    fun secret(key: String): String = prefs.getString(key, "") ?: ""
    fun putSecret(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    fun removeSecret(key: String) { prefs.edit().remove(key).apply() }

    fun newSourceId(): String = "src" + UUID.randomUUID().toString().take(8)

    suspend fun load() {
        val entities = dao.getSourcesOnce()
        val list = entities.map { e ->
            e.toSource().copy(
                pass = secret("src.pass.${e.id}"),
                sftpPassword = secret("src.sftpPass.${e.id}")
            )
        }
        _sources.value = list
        _activeSourceId.value = folderPrefs.getString("activeSourceId", null) ?: list.firstOrNull()?.id
        _currentPath.value = folderPrefs.getString("currentPath", "/") ?: "/"
        _language.value = folderPrefs.getString("language", "en") ?: "en"
    }

    suspend fun saveSource(s: Source) {
        val order = _sources.value.indexOfFirst { it.id == s.id }.let { if (it < 0) _sources.value.size else it }
        dao.upsertSource(SourceEntity.from(s, order))
        putSecret("src.pass.${s.id}", s.pass)
        putSecret("src.sftpPass.${s.id}", s.sftpPassword)
        val list = _sources.value.toMutableList()
        val idx = list.indexOfFirst { it.id == s.id }
        if (idx >= 0) list[idx] = s else list.add(s)
        _sources.value = list
        if (_activeSourceId.value == null) setActive(s.id)
    }

    suspend fun deleteSource(id: String) {
        dao.deleteSource(id)
        removeSecret("src.pass.$id"); removeSecret("src.sftpPass.$id")
        _sources.value = _sources.value.filter { it.id != id }
        if (_activeSourceId.value == id) _activeSourceId.value = _sources.value.firstOrNull()?.id
        folderPrefs.edit().putString("activeSourceId", _activeSourceId.value).apply()
    }

    suspend fun clearAllSources() {
        for (s in _sources.value) { removeSecret("src.pass.${s.id}"); removeSecret("src.sftpPass.${s.id}") }
        dao.clearSources()
        _sources.value = emptyList()
        _activeSourceId.value = null
        folderPrefs.edit().remove("activeSourceId").apply()
    }

    fun setActive(id: String?) {
        _activeSourceId.value = id
        folderPrefs.edit().putString("activeSourceId", id).apply()
    }
    fun setCurrentPath(p: String) {
        _currentPath.value = p
        folderPrefs.edit().putString("currentPath", p).apply()
    }

    fun configuredSources(): List<Source> = _sources.value.filter { it.isConfigured() }
    fun sourceById(id: String?): Source? = _sources.value.firstOrNull { it.id == id }
    fun activeSource(): Source? = sourceById(_activeSourceId.value) ?: _sources.value.firstOrNull()

    companion object {
        @Volatile private var INSTANCE: ConfigStore? = null
        fun get(context: Context): ConfigStore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ConfigStore(context).also { INSTANCE = it }
            }
        }
    }
}
