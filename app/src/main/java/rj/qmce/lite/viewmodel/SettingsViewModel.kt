package rj.qmce.lite.viewmodel

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rj.qmce.lite.BuildConfig
import rj.qmce.lite.Flag
import rj.qmce.lite.util.QmceLog

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    data class UiSettings(
        val showTimeText: Boolean = true,
        val showPageIndicator: Boolean = true,
        val showOnlineStatus: Boolean = true,
        val fullscreenDialogs: Boolean = true,
        val autoScale: Boolean = false,
        val manualScale: Float = DEFAULT_MANUAL_SCALE,
        val fontScale: Float = DEFAULT_FONT_SCALE,
        val darkTheme: Boolean = true,
        val appLanguage: String = LANGUAGE_SYSTEM,
        val edgeSafeAreaEnabled: Boolean = true,
        val edgeSafeAreaScale: Float = DEFAULT_EDGE_SAFE_SCALE,
        val contactsSortMode: String = DEFAULT_CONTACTS_SORT_MODE,
        val notifyEnabled: Boolean = true,
        val notifyC2c: Boolean = true,
        val notifyGroup: Boolean = true,
        val notifyContact: Boolean = true,
        val keepAlive: Boolean = false,
        val messageRefreshMode: String = REFRESH_PUSH_ONLY,
        val liveUpdates: Boolean = false,
        val voiceBackground: Boolean = true,
        val voiceOngoingSurface: Boolean = true,
        val videoStrictForeground: Boolean = true,
        val qmceVerboseLog: Boolean = BuildConfig.DEBUG,
        val qlogLocalWriteEnabled: Boolean = false,
    )

    private val preferences =
        application.getSharedPreferences(PREFERENCES_NAME, Application.MODE_PRIVATE)
    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<UiSettings> = _settings.asStateFlow()

    private fun loadSettings(): UiSettings {
        var autoScale = preferences.getBoolean(KEY_AUTO_SCALE, false)
        var manualScale = preferences.getFloat(KEY_MANUAL_SCALE, DEFAULT_MANUAL_SCALE)
        var fontScale = preferences.getFloat(KEY_FONT_SCALE, DEFAULT_FONT_SCALE)

        if (!preferences.getBoolean(KEY_SCALE_MIGRATED_021, false)) {
            if (autoScale || manualScale == 1.0f) {
                autoScale = false
                manualScale = DEFAULT_MANUAL_SCALE
            }
            if (fontScale == 1.0f) {
                fontScale = DEFAULT_FONT_SCALE
            }
            preferences.edit {
                putBoolean(KEY_SCALE_MIGRATED_021, true)
                putBoolean(KEY_AUTO_SCALE, autoScale)
                putFloat(KEY_MANUAL_SCALE, manualScale)
                putFloat(KEY_FONT_SCALE, fontScale)
            }
        }

        return UiSettings(
            showTimeText = preferences.getBoolean(KEY_SHOW_TIME_TEXT, true),
            showPageIndicator = preferences.getBoolean(KEY_SHOW_PAGE_INDICATOR, true),
            showOnlineStatus = preferences.getBoolean(KEY_SHOW_ONLINE_STATUS, true),
            fullscreenDialogs = preferences.getBoolean(KEY_FULLSCREEN_DIALOGS, true),
            autoScale = autoScale,
            manualScale = manualScale.coerceIn(MIN_MANUAL_SCALE, MAX_MANUAL_SCALE),
            fontScale = fontScale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE),
            darkTheme = preferences.getBoolean(KEY_DARK_THEME, true),
            appLanguage = preferences.getString(KEY_APP_LANGUAGE, LANGUAGE_SYSTEM) ?: LANGUAGE_SYSTEM,
            edgeSafeAreaEnabled = preferences.getBoolean(KEY_EDGE_SAFE_AREA_ENABLED, true),
            edgeSafeAreaScale = preferences.getFloat(KEY_EDGE_SAFE_AREA_SCALE, DEFAULT_EDGE_SAFE_SCALE)
                .coerceIn(MIN_EDGE_SAFE_SCALE, MAX_EDGE_SAFE_SCALE),
            contactsSortMode = preferences.getString(KEY_CONTACTS_SORT_MODE, DEFAULT_CONTACTS_SORT_MODE)
                .orEmpty()
                .ifBlank { DEFAULT_CONTACTS_SORT_MODE },
            notifyEnabled = preferences.getBoolean(KEY_NOTIFY_ENABLED, true),
            notifyC2c = preferences.getBoolean(KEY_NOTIFY_C2C, true),
            notifyGroup = preferences.getBoolean(KEY_NOTIFY_GROUP, true),
            notifyContact = preferences.getBoolean(KEY_NOTIFY_CONTACT, true),
            keepAlive = preferences.getBoolean(KEY_KEEP_ALIVE, false),
            messageRefreshMode = preferences.getString(KEY_MESSAGE_REFRESH_MODE, REFRESH_PUSH_ONLY)
                .orEmpty()
                .ifBlank { REFRESH_PUSH_ONLY },
            liveUpdates = preferences.getBoolean(KEY_LIVE_UPDATES, false),
            voiceBackground = preferences.getBoolean(KEY_VOICE_BACKGROUND, true),
            voiceOngoingSurface = preferences.getBoolean(KEY_VOICE_ONGOING_SURFACE, true),
            videoStrictForeground = preferences.getBoolean(KEY_VIDEO_STRICT_FOREGROUND, true),
            qmceVerboseLog = preferences.getBoolean(KEY_QMCE_VERBOSE_LOG, BuildConfig.DEBUG),
            qlogLocalWriteEnabled = preferences.getBoolean(KEY_QLOG_LOCAL_WRITE, false),
        )
    }

    fun setShowTimeText(show: Boolean) = update { it.copy(showTimeText = show) }
    fun setShowPageIndicator(show: Boolean) = update { it.copy(showPageIndicator = show) }
    fun setShowOnlineStatus(show: Boolean) = update { it.copy(showOnlineStatus = show) }
    fun setFullscreenDialogs(fullscreen: Boolean) = update { it.copy(fullscreenDialogs = fullscreen) }
    fun setAutoScale(enabled: Boolean) = update { it.copy(autoScale = enabled) }
    fun setManualScale(scale: Float) =
        update { it.copy(manualScale = scale.coerceIn(MIN_MANUAL_SCALE, MAX_MANUAL_SCALE)) }
    fun setFontScale(scale: Float) =
        update { it.copy(fontScale = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)) }
    fun setDarkTheme(enabled: Boolean) = update { it.copy(darkTheme = enabled) }
    fun setAppLanguage(language: String) {
        val selected = language.takeIf { it in SUPPORTED_LANGUAGES } ?: LANGUAGE_SYSTEM
        preferences.edit { putString(KEY_APP_LANGUAGE, selected) }
        androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
            androidx.core.os.LocaleListCompat.forLanguageTags(
                if (selected == LANGUAGE_SYSTEM) "" else selected,
            ),
        )
        _settings.value = _settings.value.copy(appLanguage = selected)
    }
    fun setEdgeSafeAreaEnabled(enabled: Boolean) = update { it.copy(edgeSafeAreaEnabled = enabled) }
    fun setEdgeSafeAreaScale(scale: Float) =
        update { it.copy(edgeSafeAreaScale = scale.coerceIn(MIN_EDGE_SAFE_SCALE, MAX_EDGE_SAFE_SCALE)) }
    fun setContactsSortMode(mode: String) =
        update { it.copy(contactsSortMode = mode.ifBlank { DEFAULT_CONTACTS_SORT_MODE }) }

    fun setNotifyEnabled(enabled: Boolean) = update { it.copy(notifyEnabled = enabled) }
    fun setNotifyC2c(enabled: Boolean) = update { it.copy(notifyC2c = enabled) }
    fun setNotifyGroup(enabled: Boolean) = update { it.copy(notifyGroup = enabled) }
    fun setNotifyContact(enabled: Boolean) = update { it.copy(notifyContact = enabled) }
    fun setKeepAlive(enabled: Boolean) = update { it.copy(keepAlive = enabled) }
    fun setMessageRefreshMode(mode: String) =
        update { it.copy(messageRefreshMode = mode.ifBlank { REFRESH_PUSH_ONLY }) }
    fun setLiveUpdates(enabled: Boolean) = update { it.copy(liveUpdates = enabled) }
    fun setVoiceBackground(enabled: Boolean) = update { it.copy(voiceBackground = enabled) }
    fun setVoiceOngoingSurface(enabled: Boolean) = update { it.copy(voiceOngoingSurface = enabled) }
    fun setVideoStrictForeground(enabled: Boolean) =
        update { it.copy(videoStrictForeground = enabled) }

    fun setQmceVerboseLog(enabled: Boolean) {
        update { it.copy(qmceVerboseLog = enabled) }
        QmceLog.setVerboseEnabled(enabled)
    }

    fun setQlogLocalWriteEnabled(enabled: Boolean) {
        update { it.copy(qlogLocalWriteEnabled = enabled) }
        applyQlogLocalWriteEnabled(enabled)
    }

    private fun update(transform: (UiSettings) -> UiSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        preferences.edit {
            putBoolean(KEY_SHOW_TIME_TEXT, updated.showTimeText)
                .putBoolean(KEY_SHOW_PAGE_INDICATOR, updated.showPageIndicator)
                .putBoolean(KEY_SHOW_ONLINE_STATUS, updated.showOnlineStatus)
                .putBoolean(KEY_FULLSCREEN_DIALOGS, updated.fullscreenDialogs)
                .putBoolean(KEY_AUTO_SCALE, updated.autoScale)
                .putFloat(KEY_MANUAL_SCALE, updated.manualScale)
                .putFloat(KEY_FONT_SCALE, updated.fontScale)
                .putBoolean(KEY_DARK_THEME, updated.darkTheme)
                .putBoolean(KEY_EDGE_SAFE_AREA_ENABLED, updated.edgeSafeAreaEnabled)
                .putFloat(KEY_EDGE_SAFE_AREA_SCALE, updated.edgeSafeAreaScale)
                .putString(KEY_CONTACTS_SORT_MODE, updated.contactsSortMode)
                .putBoolean(KEY_NOTIFY_ENABLED, updated.notifyEnabled)
                .putBoolean(KEY_NOTIFY_C2C, updated.notifyC2c)
                .putBoolean(KEY_NOTIFY_GROUP, updated.notifyGroup)
                .putBoolean(KEY_NOTIFY_CONTACT, updated.notifyContact)
                .putBoolean(KEY_KEEP_ALIVE, updated.keepAlive)
                .putString(KEY_MESSAGE_REFRESH_MODE, updated.messageRefreshMode)
                .putBoolean(KEY_LIVE_UPDATES, updated.liveUpdates)
                .putBoolean(KEY_VOICE_BACKGROUND, updated.voiceBackground)
                .putBoolean(KEY_VOICE_ONGOING_SURFACE, updated.voiceOngoingSurface)
                .putBoolean(KEY_VIDEO_STRICT_FOREGROUND, updated.videoStrictForeground)
                .putBoolean(KEY_QMCE_VERBOSE_LOG, updated.qmceVerboseLog)
                .putBoolean(KEY_QLOG_LOCAL_WRITE, updated.qlogLocalWriteEnabled)
        }
    }

    companion object {
        const val PREFERENCES_NAME = "qmce_settings"
        private const val KEY_SHOW_TIME_TEXT = "show_time_text"
        private const val KEY_SHOW_PAGE_INDICATOR = "show_page_indicator"
        private const val KEY_SHOW_ONLINE_STATUS = "show_online_status"
        private const val KEY_FULLSCREEN_DIALOGS = "fullscreen_dialogs"
        private const val KEY_SCALE_MIGRATED_021 = "scale_migrated_v021"
        private const val KEY_AUTO_SCALE = "auto_scale"
        private const val KEY_MANUAL_SCALE = "manual_scale"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_APP_LANGUAGE = "app_language"
        const val LANGUAGE_SYSTEM = "system"
        val SUPPORTED_LANGUAGES = setOf(LANGUAGE_SYSTEM, "zh-CN", "en", "ja")
        const val KEY_EDGE_SAFE_AREA_ENABLED = "edge_safe_area_enabled"
        const val KEY_EDGE_SAFE_AREA_SCALE = "edge_safe_area_scale"
        const val KEY_CONTACTS_SORT_MODE = "contacts_sort_mode"
        const val SORT_MODE_GROUP = "group"
        const val SORT_MODE_NAME = "name"
        const val SORT_MODE_ONLINE = "online"
        const val DEFAULT_CONTACTS_SORT_MODE = "group"
        private const val DEFAULT_MANUAL_SCALE = 1.33f
        private const val MIN_MANUAL_SCALE = 0.75f
        private const val MAX_MANUAL_SCALE = 2.20f
        private const val DEFAULT_FONT_SCALE = 1.05f
        private const val MIN_FONT_SCALE = 0.85f
        private const val MAX_FONT_SCALE = 1.40f
        private const val DEFAULT_EDGE_SAFE_SCALE = 1.0f
        private const val MIN_EDGE_SAFE_SCALE = 0.25f
        private const val MAX_EDGE_SAFE_SCALE = 1.5f

        const val KEY_NOTIFY_ENABLED = "notify_enabled"
        const val KEY_NOTIFY_C2C = "notify_c2c"
        const val KEY_NOTIFY_GROUP = "notify_group"
        const val KEY_NOTIFY_CONTACT = "notify_contact"
        const val KEY_KEEP_ALIVE = "keep_alive"
        const val KEY_MESSAGE_REFRESH_MODE = "message_refresh_mode"
        const val KEY_LIVE_UPDATES = "live_updates"
        const val KEY_VOICE_BACKGROUND = "voice_background"
        const val KEY_VOICE_ONGOING_SURFACE = "voice_ongoing_surface"
        const val KEY_VIDEO_STRICT_FOREGROUND = "video_strict_foreground"
        const val KEY_QMCE_VERBOSE_LOG = "qmce_verbose_log"
        const val KEY_QLOG_LOCAL_WRITE = "qlog_local_write_enabled"

        const val REFRESH_PUSH_ONLY = "push_only"
        const val REFRESH_15S = "15s"
        const val REFRESH_30S = "30s"
        const val REFRESH_1M = "1m"
        const val REFRESH_5M = "5m"

        fun applyQlogLocalWriteEnabled(enabled: Boolean) {
            Flag.DISABLE_QLOG_LOCAL_WRITE = !enabled
        }

        /** Apply QmceLog verbose + QQ QLog local-write flags from prefs at process start. */
        fun applyDiagnosticFlags(context: Context) {
            val prefs = context.applicationContext
                .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            val verbose = prefs.getBoolean(KEY_QMCE_VERBOSE_LOG, BuildConfig.DEBUG)
            val qlogWrite = prefs.getBoolean(KEY_QLOG_LOCAL_WRITE, false)
            QmceLog.setVerboseEnabled(verbose)
            applyQlogLocalWriteEnabled(qlogWrite)
        }
    }
}
