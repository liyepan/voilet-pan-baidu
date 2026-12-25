package com.linuxacme.voiletpan.data.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.linuxacme.voiletpan.data.model.AppSettings
import com.linuxacme.voiletpan.data.model.BaiduAuthCredentials
import com.linuxacme.voiletpan.data.model.SortField
import com.linuxacme.voiletpan.data.model.HolidayThemeMode
import com.linuxacme.voiletpan.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "voilet_pan_settings")

class PreferencesRepository(private val context: Context) {

    private val encryptedPrefs: SharedPreferences by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "voilet_pan_secure_auth",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            context.getSharedPreferences("voilet_pan_auth_fallback", Context.MODE_PRIVATE)
        }
    }

    private val _credentials = MutableStateFlow(loadCredentials())
    val credentials: StateFlow<BaiduAuthCredentials> = _credentials.asStateFlow()

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: true,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[KEY_THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            downloadConcurrency = (prefs[KEY_CONCURRENCY] ?: 3).coerceIn(1, 6),
            customUserAgent = prefs[KEY_USER_AGENT]?.takeIf { it.isNotBlank() }
                ?: AppSettings.DEFAULT_MOBILE_UA,
            isGridView = prefs[KEY_GRID_VIEW] ?: false,
            sortField = runCatching {
                SortField.valueOf(prefs[KEY_SORT_FIELD] ?: SortField.NAME.name)
            }.getOrDefault(SortField.NAME),
            sortDesc = prefs[KEY_SORT_DESC] ?: false,
            clipboardAutoCapture = prefs[KEY_CLIPBOARD_AUTO_CAPTURE] ?: true,
            holidayThemeMode = runCatching {
                HolidayThemeMode.valueOf(prefs[KEY_HOLIDAY_THEME_MODE] ?: HolidayThemeMode.AUTO.name)
            }.getOrDefault(HolidayThemeMode.AUTO)
        )
    }

    private fun loadCredentials(): BaiduAuthCredentials = BaiduAuthCredentials(
        bduss = encryptedPrefs.getString(AUTH_BDUSS, "").orEmpty(),
        stoken = encryptedPrefs.getString(AUTH_STOKEN, "").orEmpty(),
        ptoken = encryptedPrefs.getString(AUTH_PTOKEN, "").orEmpty(),
        rawCookie = encryptedPrefs.getString(AUTH_RAW_COOKIE, "").orEmpty(),
        bdstoken = encryptedPrefs.getString(AUTH_BDSTOKEN, "").orEmpty(),
        uid = encryptedPrefs.getLong(AUTH_UID, 0L),
        username = encryptedPrefs.getString(AUTH_USERNAME, "").orEmpty(),
        avatarUrl = encryptedPrefs.getString(AUTH_AVATAR, "").orEmpty(),
        vipType = encryptedPrefs.getInt(AUTH_VIP_TYPE, 0)
    )

    fun saveCredentials(creds: BaiduAuthCredentials) {
        encryptedPrefs.edit()
            .putString(AUTH_BDUSS, creds.bduss)
            .putString(AUTH_STOKEN, creds.stoken)
            .putString(AUTH_PTOKEN, creds.ptoken)
            .putString(AUTH_RAW_COOKIE, creds.rawCookie)
            .putString(AUTH_BDSTOKEN, creds.bdstoken)
            .putLong(AUTH_UID, creds.uid)
            .putString(AUTH_USERNAME, creds.username)
            .putString(AUTH_AVATAR, creds.avatarUrl)
            .putInt(AUTH_VIP_TYPE, creds.vipType)
            .apply()
        _credentials.value = creds
    }

    fun clearCredentials() {
        encryptedPrefs.edit().clear().apply()
        _credentials.value = BaiduAuthCredentials()
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setDownloadConcurrency(concurrency: Int) {
        context.settingsDataStore.edit { it[KEY_CONCURRENCY] = concurrency.coerceIn(1, 6) }
    }

    suspend fun setCustomUserAgent(ua: String) {
        context.settingsDataStore.edit {
            it[KEY_USER_AGENT] = ua.trim().ifBlank { AppSettings.DEFAULT_MOBILE_UA }
        }
    }

    suspend fun setGridView(isGrid: Boolean) {
        context.settingsDataStore.edit { it[KEY_GRID_VIEW] = isGrid }
    }

    suspend fun setHolidayThemeMode(mode: HolidayThemeMode) {
        context.settingsDataStore.edit { it[KEY_HOLIDAY_THEME_MODE] = mode.name }
    }

    suspend fun setClipboardAutoCapture(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_CLIPBOARD_AUTO_CAPTURE] = enabled }
    }

    suspend fun setSort(field: SortField, desc: Boolean) {
        context.settingsDataStore.edit {
            it[KEY_SORT_FIELD] = field.name
            it[KEY_SORT_DESC] = desc
        }
    }

    companion object {
        private const val AUTH_BDUSS = "bduss"
        private const val AUTH_STOKEN = "stoken"
        private const val AUTH_PTOKEN = "ptoken"
        private const val AUTH_RAW_COOKIE = "raw_cookie"
        private const val AUTH_BDSTOKEN = "bdstoken"
        private const val AUTH_UID = "uid"
        private const val AUTH_USERNAME = "username"
        private const val AUTH_AVATAR = "avatar"
        private const val AUTH_VIP_TYPE = "vip_type"

        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_CONCURRENCY = intPreferencesKey("download_concurrency")
        private val KEY_USER_AGENT = stringPreferencesKey("custom_user_agent")
        private val KEY_GRID_VIEW = booleanPreferencesKey("is_grid_view")
        private val KEY_SORT_FIELD = stringPreferencesKey("sort_field")
        private val KEY_SORT_DESC = booleanPreferencesKey("sort_desc")
        private val KEY_CLIPBOARD_AUTO_CAPTURE = booleanPreferencesKey("clipboard_auto_capture")
        private val KEY_HOLIDAY_THEME_MODE = stringPreferencesKey("holiday_theme_mode")
    }
}
