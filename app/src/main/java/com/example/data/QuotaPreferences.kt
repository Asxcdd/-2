package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.quotaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "family_quota_prefs"
)

class QuotaPreferences(private val context: Context) {

    private object Keys {
        val IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
        val USERNAME = stringPreferencesKey("username")
        val QUOTA_LIMIT_MB = longPreferencesKey("quota_limit_mb")
        val USED_MB_LEGACY = longPreferencesKey("used_mb")
        val USED_MB = doublePreferencesKey("used_mb_double")
        val IS_ACTIVE = booleanPreferencesKey("is_active")
        val SESSION_START_TS = longPreferencesKey("session_start_timestamp")
        val LAST_SYNC_EPOCH_MS = longPreferencesKey("last_sync_epoch_ms")
        val ADMIN_PIN = stringPreferencesKey("admin_pin")
        val BLOCKED_PACKAGES = stringSetPreferencesKey("blocked_packages")
        val SPEED_LIMIT_KBPS = longPreferencesKey("speed_limit_kbps")
        val TOP_APPS_SERIALIZED = stringPreferencesKey("top_apps_serialized")
        val ALERTED_CYCLE_TS = longPreferencesKey("alerted_cycle_ts")
        val ALERTED_THRESHOLD_PCT = intPreferencesKey("alerted_threshold_pct")
        val APP_THEME_ID = stringPreferencesKey("app_theme_id")
        val QUOTA_STYLE_ID = stringPreferencesKey("quota_style_id")
        val NETWORK_MODE_ID = stringPreferencesKey("network_mode_id")
        val QUOTA_TRANSFERS_SERIALIZED = stringPreferencesKey("quota_transfers_serialized")
        val IS_SELF_PAUSED = booleanPreferencesKey("self_paused")
        val APP_QUOTAS_SERIALIZED = stringPreferencesKey("app_quotas_serialized")
        val USER_GIFTS_SERIALIZED = stringPreferencesKey("user_gifts_serialized")
    }

    val appearanceFlow: Flow<AppearancePreferences> = context.quotaDataStore.data.map { prefs ->
        AppearancePreferences(
            themePreset = AppThemePreset.fromId(prefs[Keys.APP_THEME_ID]),
            quotaGaugeStyle = QuotaGaugeStyle.fromId(prefs[Keys.QUOTA_STYLE_ID])
        )
    }

    val sessionFlow: Flow<PersistedSession> = context.quotaDataStore.data.map { prefs ->
        val usedDouble = prefs[Keys.USED_MB] ?: (prefs[Keys.USED_MB_LEGACY]?.toDouble() ?: 0.0)
        PersistedSession(
            isLoggedIn = prefs[Keys.IS_LOGGED_IN] ?: false,
            username = prefs[Keys.USERNAME] ?: "",
            quotaLimitMb = prefs[Keys.QUOTA_LIMIT_MB] ?: 0L,
            usedMb = roundMbTo2Decimals(usedDouble),
            isActive = prefs[Keys.IS_ACTIVE] ?: false,
            isSelfPaused = prefs[Keys.IS_SELF_PAUSED] ?: false,
            sessionStartTimestamp = prefs[Keys.SESSION_START_TS] ?: 0L,
            lastSyncEpochMs = prefs[Keys.LAST_SYNC_EPOCH_MS] ?: 0L,
            adminPin = prefs[Keys.ADMIN_PIN] ?: "",
            blockedPackages = prefs[Keys.BLOCKED_PACKAGES] ?: emptySet(),
            speedLimitKbps = (prefs[Keys.SPEED_LIMIT_KBPS] ?: 0L).coerceAtLeast(0L),
            topApps = TopAppsCodec.decode(prefs[Keys.TOP_APPS_SERIALIZED]),
            appQuotas = AppQuotasCodec.decode(prefs[Keys.APP_QUOTAS_SERIALIZED]),
            alertedCycleTs = prefs[Keys.ALERTED_CYCLE_TS] ?: 0L,
            alertedThresholdPct = prefs[Keys.ALERTED_THRESHOLD_PCT] ?: 0,
            networkMode = NetworkMode.fromId(prefs[Keys.NETWORK_MODE_ID]),
            quotaTransfers = QuotaTransfersCodec.decode(prefs[Keys.QUOTA_TRANSFERS_SERIALIZED]),
            userGifts = UserGiftsCodec.decode(prefs[Keys.USER_GIFTS_SERIALIZED])
        )
    }

    suspend fun getSessionSnapshot(): PersistedSession = sessionFlow.first()

    suspend fun saveLoginSession(record: UserQuotaRecord) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.IS_LOGGED_IN] = true
            prefs[Keys.USERNAME] = record.username
            prefs[Keys.QUOTA_LIMIT_MB] = record.quotaLimitMb
            prefs[Keys.USED_MB] = roundMbTo2Decimals(record.usedMb)
            prefs[Keys.IS_ACTIVE] = record.isActive
            prefs[Keys.IS_SELF_PAUSED] = record.isSelfPaused
            prefs[Keys.SESSION_START_TS] = record.sessionStartTimestamp
            prefs[Keys.LAST_SYNC_EPOCH_MS] = System.currentTimeMillis()
            prefs[Keys.ADMIN_PIN] = record.adminPin
            prefs[Keys.BLOCKED_PACKAGES] = record.blockedPackages.toSet()
            prefs[Keys.SPEED_LIMIT_KBPS] = record.speedLimitKbps.coerceAtLeast(0L)
            prefs[Keys.NETWORK_MODE_ID] = record.networkMode.id
            prefs[Keys.QUOTA_TRANSFERS_SERIALIZED] = QuotaTransfersCodec.encode(record.quotaTransfers)
            prefs[Keys.APP_QUOTAS_SERIALIZED] = AppQuotasCodec.encode(record.appQuotas)
            if (record.topApps.isNotEmpty()) {
                prefs[Keys.TOP_APPS_SERIALIZED] = TopAppsCodec.encode(record.topApps)
            }
        }
    }

    suspend fun updateRemoteQuota(
        quotaLimitMb: Long,
        usedMb: Double,
        isActive: Boolean,
        isSelfPaused: Boolean,
        sessionStartTimestamp: Long,
        adminPin: String,
        blockedPackages: Set<String>,
        speedLimitKbps: Long,
        appQuotas: List<AppQuotaRule>,
        networkMode: NetworkMode,
        quotaTransfers: List<QuotaTransferRecord>
    ) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.QUOTA_LIMIT_MB] = quotaLimitMb
            prefs[Keys.USED_MB] = roundMbTo2Decimals(usedMb)
            prefs[Keys.IS_ACTIVE] = isActive
            prefs[Keys.IS_SELF_PAUSED] = isSelfPaused
            if (sessionStartTimestamp > 0L) {
                prefs[Keys.SESSION_START_TS] = sessionStartTimestamp
            }
            prefs[Keys.ADMIN_PIN] = adminPin
            prefs[Keys.BLOCKED_PACKAGES] = blockedPackages
            prefs[Keys.SPEED_LIMIT_KBPS] = speedLimitKbps.coerceAtLeast(0L)
            prefs[Keys.APP_QUOTAS_SERIALIZED] = AppQuotasCodec.encode(appQuotas)
            prefs[Keys.NETWORK_MODE_ID] = networkMode.id
            prefs[Keys.QUOTA_TRANSFERS_SERIALIZED] = QuotaTransfersCodec.encode(quotaTransfers)
        }
    }

    suspend fun updateLocalUsage(
        usedMb: Double,
        syncEpochMs: Long,
        topApps: List<TopAppUsage>? = null
    ) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.USED_MB] = roundMbTo2Decimals(usedMb)
            prefs[Keys.LAST_SYNC_EPOCH_MS] = syncEpochMs
            if (topApps != null) {
                prefs[Keys.TOP_APPS_SERIALIZED] = TopAppsCodec.encode(topApps)
            }
        }
    }

    suspend fun updateTopApps(topApps: List<TopAppUsage>) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.TOP_APPS_SERIALIZED] = TopAppsCodec.encode(topApps)
        }
    }

    suspend fun updateNetworkMode(mode: NetworkMode) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.NETWORK_MODE_ID] = mode.id
        }
    }

    suspend fun updateSelfPaused(paused: Boolean) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.IS_SELF_PAUSED] = paused
        }
    }

    suspend fun updateAdminPin(adminPin: String) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.ADMIN_PIN] = adminPin.trim()
        }
    }

    suspend fun updateAppQuotas(appQuotas: List<AppQuotaRule>) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.APP_QUOTAS_SERIALIZED] = AppQuotasCodec.encode(appQuotas)
        }
    }

    suspend fun updateUserGifts(userGifts: List<UserGift>) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.USER_GIFTS_SERIALIZED] = UserGiftsCodec.encode(userGifts)
        }
    }

    suspend fun updateAfterTransfer(
        updatedQuotaLimitMb: Long,
        newTransferRecord: QuotaTransferRecord
    ) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.QUOTA_LIMIT_MB] = updatedQuotaLimitMb.coerceAtLeast(0L)
            val existing = QuotaTransfersCodec.decode(prefs[Keys.QUOTA_TRANSFERS_SERIALIZED])
            val merged = (listOf(newTransferRecord) + existing.filterNot { it.id == newTransferRecord.id })
                .sortedByDescending { it.timestamp }
            prefs[Keys.QUOTA_TRANSFERS_SERIALIZED] = QuotaTransfersCodec.encode(merged)
        }
    }

    suspend fun saveAlertState(cycleTs: Long, thresholdPct: Int) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.ALERTED_CYCLE_TS] = cycleTs
            prefs[Keys.ALERTED_THRESHOLD_PCT] = thresholdPct
        }
    }

    suspend fun setThemePreset(preset: AppThemePreset) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.APP_THEME_ID] = preset.id
        }
    }

    suspend fun setQuotaGaugeStyle(style: QuotaGaugeStyle) {
        context.quotaDataStore.edit { prefs ->
            prefs[Keys.QUOTA_STYLE_ID] = style.id
        }
    }

    suspend fun clearSession() {
        context.quotaDataStore.edit { prefs ->
            val savedThemeId = prefs[Keys.APP_THEME_ID]
            val savedQuotaStyleId = prefs[Keys.QUOTA_STYLE_ID]
            prefs.clear()
            if (savedThemeId != null) {
                prefs[Keys.APP_THEME_ID] = savedThemeId
            }
            if (savedQuotaStyleId != null) {
                prefs[Keys.QUOTA_STYLE_ID] = savedQuotaStyleId
            }
        }
    }
}
