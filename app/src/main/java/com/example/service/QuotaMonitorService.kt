package com.example.service

import android.app.Service
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats
import android.os.Build
import android.os.IBinder
import android.os.RemoteException
import androidx.core.app.ServiceCompat
import com.example.data.AppQuotaRule
import com.example.data.AppQuotasCodec
import com.example.data.BYTES_PER_MB
import com.example.data.FirebaseQuotaRepository
import com.example.data.GiftDefinition
import com.example.data.GiftQuotaEngine
import com.example.data.GiftStatus
import com.example.data.InstalledAppInfo
import com.example.data.InstalledAppsCodec
import com.example.data.NetworkMode
import com.example.data.QuotaAlertEvaluator
import com.example.data.QuotaPreferences
import com.example.data.QuotaRemoteUpdate
import com.example.data.QuotaTransferRecord
import com.example.data.TopAppUsage
import com.example.data.TopAppsCodec
import com.example.data.UserGift
import com.example.data.UserGiftsCodec
import com.example.data.roundMbTo2Decimals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

class QuotaMonitorService : Service() {

    companion object {
        const val ACTION_START = "com.example.service.ACTION_START_MONITOR"
        const val ACTION_FORCE_SYNC = "com.example.service.ACTION_FORCE_SYNC"
        const val TRAFFIC_PREFS_NAME = "quota_traffic_delta_prefs"

        private const val KEY_ACTIVE_USER = "active_user"
        private const val KEY_BASE_USED_BYTES = "base_used_bytes"
        private const val KEY_PENDING_DELTA_BYTES = "pending_delta_bytes"
        private const val KEY_LAST_TRAFFIC_TOTAL = "last_traffic_total_bytes"
        private const val KEY_INITIAL_FIREBASE_BYTES = "initial_firebase_bytes"
        private const val KEY_STATS_WINDOW_START_MS = "stats_window_start_ms"
        private const val KEY_GIFT_ABSORBED_WINDOW_BYTES = "gift_absorbed_window_bytes"
        private const val KEY_NOTIFIED_GIFT_IDS = "notified_gift_ids"

        private const val MONITOR_LOOP_INTERVAL_MS = 15_000L

        fun createStartIntent(context: Context): Intent {
            return Intent(context, QuotaMonitorService::class.java).apply {
                action = ACTION_START
            }
        }

        fun createForceSyncIntent(context: Context): Intent {
            return Intent(context, QuotaMonitorService::class.java).apply {
                action = ACTION_FORCE_SYNC
            }
        }

        fun clearTrafficDeltaPrefs(context: Context) {
            context.getSharedPreferences(TRAFFIC_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMutex = Mutex()

    private lateinit var preferences: QuotaPreferences
    private lateinit var trafficPrefs: SharedPreferences
    private lateinit var firebaseRepo: FirebaseQuotaRepository
    private lateinit var connectivityManager: ConnectivityManager
    private var networkStatsManager: NetworkStatsManager? = null

    private var isMonitoringStarted = false
    private var monitorJobs: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private var activeUsername: String = ""
    private var quotaLimitMb: Long = 0L
    private var firebaseUsedMb: Double = 0.0
    private var currentUsedBytes: Long = 0L
    private var userIsActive: Boolean = false
    private var sessionStartTimestamp: Long = 0L
    private var statsWindowStartMs: Long = 0L
    private var initialFirebaseBytes: Long = 0L
    private var isWifiConnected: Boolean = false
    private var isMobileConnected: Boolean = false
    private var networkMode: NetworkMode = NetworkMode.ALL
    private var quotaTransfers: List<QuotaTransferRecord> = emptyList()
    private var lastSyncEpochMs: Long = 0L
    private var syncStatusMessage: String = "جاري المراقبة المباشرة"
    private var lastNotifiedRemainingMb: Long = -1L
    private var lastNotifiedBlockedState: Boolean? = null
    private var lastNotifiedSpeedLimitKbps: Long = -1L
    private var lastNotifiedBlockedPackagesCount: Int = -1
    private var lastNotifiedNetworkMode: NetworkMode? = null
    private var lastNotifiedBypassState: Boolean? = null
    private var lastNotifiedGiftMb: Double = -1.0

    private var adminPin: String = ""
    private var blockedPackages: Set<String> = emptySet()
    private var speedLimitKbps: Long = 0L
    private var isSelfPaused: Boolean = false
    private var lastNotifiedSelfPaused: Boolean? = null
    private var lastNotifiedExceededAppCount: Int = -1
    private var topApps: List<TopAppUsage> = emptyList()
    private var lastSyncedTopAppsEncoded: String = ""
    private var appQuotas: List<AppQuotaRule> = emptyList()
    private var lastSyncedAppQuotasEncoded: String = ""
    private var installedApps: List<InstalledAppInfo> = emptyList()
    private var lastSyncedInstalledAppsEncoded: String = ""
    private var giftDefinitions: List<GiftDefinition> = emptyList()
    private var rawUserGiftStates: Map<String, UserGift> = emptyMap()
    private var userGifts: List<UserGift> = emptyList()
    private var lastSyncedUserGiftsEncoded: String = ""
    private val pendingGiftSyncById = linkedMapOf<String, UserGift>()
    private var alertedCycleTs: Long = 0L
    private var alertedThresholdPct: Int = 0

    private var baseUsedBytes: Long = 0L
    private var pendingDeltaBytes: Long = 0L
    private var lastTrafficTotalBytes: Long = -1L
    private var giftAbsorbedWindowBytes: Long = 0L

    override fun onCreate() {
        super.onCreate()
        preferences = QuotaPreferences(applicationContext)
        trafficPrefs = applicationContext.getSharedPreferences(TRAFFIC_PREFS_NAME, Context.MODE_PRIVATE)
        firebaseRepo = FirebaseQuotaRepository(applicationContext)
        connectivityManager = getSystemService(ConnectivityManager::class.java)
        networkStatsManager = getSystemService(NetworkStatsManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForeground()

        if (intent?.action == ACTION_FORCE_SYNC && isMonitoringStarted) {
            serviceScope.launch {
                val latestSession = preferences.getSessionSnapshot()
                val now = System.currentTimeMillis()
                stateMutex.withLock {
                    if (latestSession.networkMode != networkMode) {
                        networkMode = latestSession.networkMode
                        statsWindowStartMs = now
                        initialFirebaseBytes = currentUsedBytes
                        giftAbsorbedWindowBytes = 0L
                        lastTrafficTotalBytes = safeTotalRxTxBytes()
                        saveDeltaPrefsLocked()
                    }
                    isSelfPaused = latestSession.isSelfPaused
                    appQuotas = latestSession.appQuotas
                    if (latestSession.userGifts.isNotEmpty() || userGifts.isEmpty()) {
                        val mergedFromSession = mergePreservingLocalGiftProgressLocked(
                            latestSession.userGifts,
                            userGifts,
                            now
                        )
                        userGifts = mergedFromSession
                    }
                    if (latestSession.quotaLimitMb > 0L || latestSession.quotaLimitMb != quotaLimitMb) {
                        quotaLimitMb = latestSession.quotaLimitMb
                    }
                    if (latestSession.quotaTransfers.isNotEmpty()) {
                        quotaTransfers = latestSession.quotaTransfers
                    }
                }
                publishAndEnforceState(forceNotify = true)
                measureWifiUsageAndSync(forceFirebaseSync = true)
            }
            return START_STICKY
        }

        if (!isMonitoringStarted) {
            isMonitoringStarted = true
            startMonitoringPipeline()
        }
        return START_STICKY
    }

    private fun promoteToForeground() {
        val notification = QuotaNotificationHelper.buildMonitorNotification(
            this,
            QuotaRuntimeState.status.value
        )
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            QuotaNotificationHelper.MONITOR_NOTIFICATION_ID,
            notification,
            fgType
        )
    }

    private fun startMonitoringPipeline() {
        registerWifiCallback()

        monitorJobs = serviceScope.launch {
            val session = preferences.getSessionSnapshot()
            if (!session.isLoggedIn || session.username.isBlank()) {
                QuotaServiceController.stopAllProtection(applicationContext)
                stopSelf()
                return@launch
            }

            stateMutex.withLock {
                activeUsername = session.username
                quotaLimitMb = session.quotaLimitMb
                firebaseUsedMb = roundMbTo2Decimals(session.usedMb)
                userIsActive = session.isActive
                isSelfPaused = session.isSelfPaused
                adminPin = session.adminPin
                blockedPackages = session.blockedPackages
                speedLimitKbps = session.speedLimitKbps
                topApps = session.topApps
                appQuotas = session.appQuotas
                networkMode = session.networkMode
                quotaTransfers = session.quotaTransfers
                userGifts = session.userGifts
                alertedCycleTs = session.alertedCycleTs
                alertedThresholdPct = session.alertedThresholdPct
                val now = System.currentTimeMillis()
                sessionStartTimestamp = if (session.sessionStartTimestamp > 0L) {
                    session.sessionStartTimestamp
                } else {
                    now
                }
                lastSyncEpochMs = session.lastSyncEpochMs
                val (wifiNow, mobileNow) = detectActiveTransports()
                isWifiConnected = wifiNow
                isMobileConnected = mobileNow
                syncStatusMessage = "المزامنة المباشرة نشطة"

                restoreOrInitDeltaPrefsLocked(
                    username = activeUsername,
                    sessionUsedBytes = session.effectiveUsedBytes,
                    nowMs = now
                )
                currentUsedBytes = (baseUsedBytes + pendingDeltaBytes).coerceAtLeast(0L)
            }

            measureWifiUsageAndSync(forceFirebaseSync = false)

            // 1. Real-time Firebase ValueEventListener
            launch {
                firebaseRepo.observeUserQuota(activeUsername).collect { update ->
                    when (update) {
                        is QuotaRemoteUpdate.Updated -> {
                            val remote = update.record
                            val now = System.currentTimeMillis()
                            var needsImmediateEnforce = false
                            val savedSessionTs: Long
                            val savedAdminPin: String
                            val savedBlockedPackages: Set<String>
                            val savedSpeedLimit: Long
                            val savedAppQuotas: List<AppQuotaRule>
                            val savedNetworkMode: NetworkMode
                            val savedTransfers: List<QuotaTransferRecord>
                            val savedSelfPaused: Boolean

                            stateMutex.withLock {
                                val remoteUsedBytes = (remote.usedMb * BYTES_PER_MB).roundToLong()
                                val wasResetByAdmin =
                                    (remote.usedMb <= 0.0 && firebaseUsedMb > 0.0) ||
                                        (remote.sessionStartTimestamp > 0L &&
                                            remote.sessionStartTimestamp != sessionStartTimestamp)

                                if (wasResetByAdmin) {
                                    sessionStartTimestamp = if (remote.sessionStartTimestamp > 0L) {
                                        remote.sessionStartTimestamp
                                    } else {
                                        now
                                    }
                                    baseUsedBytes = remoteUsedBytes
                                    pendingDeltaBytes = 0L
                                    initialFirebaseBytes = remoteUsedBytes
                                    giftAbsorbedWindowBytes = 0L
                                    statsWindowStartMs = now
                                    lastTrafficTotalBytes = safeTotalRxTxBytes()
                                    currentUsedBytes = remoteUsedBytes
                                    topApps = emptyList()
                                    lastSyncedTopAppsEncoded = ""
                                    lastSyncedAppQuotasEncoded = ""
                                    saveDeltaPrefsLocked()
                                    needsImmediateEnforce = true
                                } else if (remoteUsedBytes > currentUsedBytes) {
                                    // Sync upward if another device (e.g., PC client) or admin increased usage
                                    baseUsedBytes = remoteUsedBytes
                                    pendingDeltaBytes = 0L
                                    initialFirebaseBytes = remoteUsedBytes
                                    giftAbsorbedWindowBytes = 0L
                                    statsWindowStartMs = now
                                    lastTrafficTotalBytes = safeTotalRxTxBytes()
                                    currentUsedBytes = remoteUsedBytes
                                    saveDeltaPrefsLocked()
                                    needsImmediateEnforce = true
                                }

                                val nextBlocked = remote.blockedPackages
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() && it != applicationContext.packageName }
                                    .toSet()
                                val nextSpeed = remote.speedLimitKbps.coerceAtLeast(0L)

                                val existingByPkg = appQuotas.associateBy { it.packageName }
                                val mergedAppQuotas = remote.appQuotas.map { remoteRule ->
                                    val localRule = existingByPkg[remoteRule.packageName]
                                    val resolvedUsedMb = if (wasResetByAdmin) {
                                        roundMbTo2Decimals(remoteRule.safeUsedMb)
                                    } else {
                                        maxOf(remoteRule.safeUsedMb, localRule?.safeUsedMb ?: 0.0)
                                    }
                                    remoteRule.copy(usedMb = resolvedUsedMb)
                                }

                                if (nextBlocked != blockedPackages ||
                                    nextSpeed != speedLimitKbps ||
                                    remote.networkMode != networkMode ||
                                    mergedAppQuotas != appQuotas
                                ) {
                                    if (remote.networkMode != networkMode) {
                                        statsWindowStartMs = now
                                        initialFirebaseBytes = currentUsedBytes
                                        giftAbsorbedWindowBytes = 0L
                                        lastTrafficTotalBytes = safeTotalRxTxBytes()
                                        saveDeltaPrefsLocked()
                                    }
                                    needsImmediateEnforce = true
                                }
                                if (remote.isActive != userIsActive ||
                                    remote.isSelfPaused != isSelfPaused ||
                                    remote.quotaLimitMb != quotaLimitMb
                                ) {
                                    needsImmediateEnforce = true
                                }

                                quotaLimitMb = remote.quotaLimitMb
                                firebaseUsedMb = roundMbTo2Decimals(remote.usedMb)
                                userIsActive = remote.isActive
                                isSelfPaused = remote.isSelfPaused
                                adminPin = remote.adminPin
                                blockedPackages = nextBlocked
                                speedLimitKbps = nextSpeed
                                appQuotas = mergedAppQuotas
                                networkMode = remote.networkMode
                                quotaTransfers = remote.quotaTransfers
                                if (topApps.isEmpty() && remote.topApps.isNotEmpty()) {
                                    topApps = remote.topApps
                                }
                                syncStatusMessage = "تم تحديث بيانات الباقة"

                                savedSessionTs = sessionStartTimestamp
                                savedAdminPin = adminPin
                                savedBlockedPackages = blockedPackages
                                savedSpeedLimit = speedLimitKbps
                                savedAppQuotas = appQuotas
                                savedNetworkMode = networkMode
                                savedTransfers = quotaTransfers
                                savedSelfPaused = isSelfPaused
                            }

                            preferences.updateRemoteQuota(
                                quotaLimitMb = remote.quotaLimitMb,
                                usedMb = remote.usedMb,
                                isActive = remote.isActive,
                                isSelfPaused = savedSelfPaused,
                                sessionStartTimestamp = savedSessionTs,
                                adminPin = savedAdminPin,
                                blockedPackages = savedBlockedPackages,
                                speedLimitKbps = savedSpeedLimit,
                                appQuotas = savedAppQuotas,
                                networkMode = savedNetworkMode,
                                quotaTransfers = savedTransfers
                            )
                            if (needsImmediateEnforce) {
                                publishAndEnforceState(forceNotify = true)
                            } else {
                                measureWifiUsageAndSync(forceFirebaseSync = false)
                            }
                        }

                        QuotaRemoteUpdate.UserRemoved -> {
                            val savedSessionTs: Long
                            val savedAdminPin: String
                            val savedBlockedPackages: Set<String>
                            val savedSpeedLimit: Long
                            val savedAppQuotas: List<AppQuotaRule>
                            val savedNetworkMode: NetworkMode
                            val savedTransfers: List<QuotaTransferRecord>
                            val savedSelfPaused: Boolean
                            stateMutex.withLock {
                                userIsActive = false
                                syncStatusMessage = "تم إيقاف الحساب من الإدارة"
                                savedSessionTs = sessionStartTimestamp
                                savedAdminPin = adminPin
                                savedBlockedPackages = blockedPackages
                                savedSpeedLimit = speedLimitKbps
                                savedAppQuotas = appQuotas
                                savedNetworkMode = networkMode
                                savedTransfers = quotaTransfers
                                savedSelfPaused = isSelfPaused
                            }
                            preferences.updateRemoteQuota(
                                quotaLimitMb = quotaLimitMb,
                                usedMb = firebaseUsedMb,
                                isActive = false,
                                isSelfPaused = savedSelfPaused,
                                sessionStartTimestamp = savedSessionTs,
                                adminPin = savedAdminPin,
                                blockedPackages = savedBlockedPackages,
                                speedLimitKbps = savedSpeedLimit,
                                appQuotas = savedAppQuotas,
                                networkMode = savedNetworkMode,
                                quotaTransfers = savedTransfers
                            )
                            publishAndEnforceState(forceNotify = true)
                        }

                        QuotaRemoteUpdate.NotConfigured -> {
                            stateMutex.withLock {
                                syncStatusMessage = "تعذر تهيئة خدمة المزامنة"
                            }
                            publishRuntimeState()
                        }

                        is QuotaRemoteUpdate.Error -> {
                            stateMutex.withLock {
                                syncStatusMessage = "تحذير المزامنة: ${update.message}"
                            }
                            publishRuntimeState()
                        }
                    }
                }
            }

            // 2. Real-time Firebase listeners for timed Gifts (gifts + user_gifts/{username})
            launch {
                firebaseRepo.observeGifts().collect { defs ->
                    val now = System.currentTimeMillis()
                    val (updatedGifts, expiredToSync) = stateMutex.withLock {
                        giftDefinitions = defs
                        rebuildAndEvaluateGiftsLocked(now)
                    }
                    handleGiftSideEffects(updatedGifts, expiredToSync, now)
                }
            }

            launch {
                firebaseRepo.observeUserGifts(activeUsername).collect { remoteStates ->
                    val now = System.currentTimeMillis()
                    val (updatedGifts, expiredToSync) = stateMutex.withLock {
                        rawUserGiftStates = remoteStates
                        rebuildAndEvaluateGiftsLocked(now)
                    }
                    handleGiftSideEffects(updatedGifts, expiredToSync, now)
                }
            }

            // 3. Reliable 15-second Wi-Fi measurement & Firebase sync loop
            launch {
                while (isActive) {
                    delay(MONITOR_LOOP_INTERVAL_MS)
                    measureWifiUsageAndSync(forceFirebaseSync = true)
                }
            }
        }
    }

    private fun mergePreservingLocalGiftProgressLocked(
        remoteMerged: List<UserGift>,
        existingLocal: List<UserGift>,
        nowMs: Long
    ): List<UserGift> {
        val localById = existingLocal.associateBy { it.giftId }
        val adjusted = remoteMerged.map { remote ->
            val local = localById[remote.giftId]
            if (local != null &&
                local.status == GiftStatus.CLAIMED &&
                remote.status == GiftStatus.CLAIMED &&
                local.claimedAt == remote.claimedAt
            ) {
                remote.copy(remainingMb = minOf(remote.safeRemainingMb, local.safeRemainingMb))
            } else {
                remote
            }
        }
        return GiftQuotaEngine.evaluateExpirations(adjusted, nowMs).gifts
    }

    private fun rebuildAndEvaluateGiftsLocked(nowMs: Long): Pair<List<UserGift>, List<UserGift>> {
        val merged = GiftQuotaEngine.mergeGiftsForUser(
            username = activeUsername,
            definitions = giftDefinitions,
            userGiftStates = rawUserGiftStates,
            nowMs = nowMs
        )
        val preserved = mergePreservingLocalGiftProgressLocked(merged, userGifts, nowMs)
        val eval = GiftQuotaEngine.evaluateExpirations(preserved, nowMs)
        userGifts = eval.gifts
        eval.newlyExpiredGifts.forEach { expired ->
            pendingGiftSyncById[expired.giftId] = expired
        }
        return eval.gifts to eval.newlyExpiredGifts
    }

    private suspend fun handleGiftSideEffects(
        updatedGifts: List<UserGift>,
        expiredToSync: List<UserGift>,
        nowMs: Long
    ) {
        preferences.updateUserGifts(updatedGifts)
        notifyUnseenClaimableGifts(updatedGifts, nowMs)
        if (expiredToSync.isNotEmpty() && activeUsername.isNotBlank()) {
            firebaseRepo.syncUserGiftStates(activeUsername, expiredToSync)
        }
        publishAndEnforceState(forceNotify = true)
    }

    private fun notifyUnseenClaimableGifts(gifts: List<UserGift>, nowMs: Long) {
        val notified = trafficPrefs.getStringSet(KEY_NOTIFIED_GIFT_IDS, emptySet())
            ?.toMutableSet() ?: mutableSetOf()
        var added = false
        gifts.filter { it.isClaimable(nowMs) }.forEach { gift ->
            if (gift.giftId !in notified) {
                QuotaNotificationHelper.notifyNewGiftAvailable(applicationContext, gift)
                notified.add(gift.giftId)
                added = true
            }
        }
        if (added) {
            trafficPrefs.edit().putStringSet(KEY_NOTIFIED_GIFT_IDS, notified).apply()
        }
    }

    private fun restoreOrInitDeltaPrefsLocked(
        username: String,
        sessionUsedBytes: Long,
        nowMs: Long
    ) {
        val savedUser = trafficPrefs.getString(KEY_ACTIVE_USER, null)
        val currentTrafficTotal = safeTotalRxTxBytes()

        if (savedUser == username) {
            baseUsedBytes = trafficPrefs.getLong(KEY_BASE_USED_BYTES, sessionUsedBytes).coerceAtLeast(sessionUsedBytes)
            pendingDeltaBytes = trafficPrefs.getLong(KEY_PENDING_DELTA_BYTES, 0L).coerceAtLeast(0L)
            initialFirebaseBytes = trafficPrefs.getLong(KEY_INITIAL_FIREBASE_BYTES, baseUsedBytes).coerceAtLeast(0L)
            giftAbsorbedWindowBytes = trafficPrefs.getLong(KEY_GIFT_ABSORBED_WINDOW_BYTES, 0L).coerceAtLeast(0L)
            statsWindowStartMs = trafficPrefs.getLong(KEY_STATS_WINDOW_START_MS, nowMs)
            val savedTrafficTotal = trafficPrefs.getLong(KEY_LAST_TRAFFIC_TOTAL, -1L)

            // If TrafficStats counter reset (e.g., device reboot), fold previous pending and re-baseline
            if (currentTrafficTotal >= 0L && savedTrafficTotal >= 0L && currentTrafficTotal < savedTrafficTotal) {
                baseUsedBytes += pendingDeltaBytes
                pendingDeltaBytes = 0L
                initialFirebaseBytes = baseUsedBytes
                giftAbsorbedWindowBytes = 0L
                statsWindowStartMs = nowMs
                lastTrafficTotalBytes = currentTrafficTotal
            } else {
                lastTrafficTotalBytes = if (savedTrafficTotal >= 0L) savedTrafficTotal else currentTrafficTotal
            }
        } else {
            baseUsedBytes = sessionUsedBytes.coerceAtLeast(0L)
            pendingDeltaBytes = 0L
            initialFirebaseBytes = baseUsedBytes
            giftAbsorbedWindowBytes = 0L
            statsWindowStartMs = nowMs
            lastTrafficTotalBytes = currentTrafficTotal
        }
        saveDeltaPrefsLocked()
    }

    private fun saveDeltaPrefsLocked() {
        trafficPrefs.edit()
            .putString(KEY_ACTIVE_USER, activeUsername)
            .putLong(KEY_BASE_USED_BYTES, baseUsedBytes)
            .putLong(KEY_PENDING_DELTA_BYTES, pendingDeltaBytes)
            .putLong(KEY_LAST_TRAFFIC_TOTAL, lastTrafficTotalBytes)
            .putLong(KEY_INITIAL_FIREBASE_BYTES, initialFirebaseBytes)
            .putLong(KEY_GIFT_ABSORBED_WINDOW_BYTES, giftAbsorbedWindowBytes)
            .putLong(KEY_STATS_WINDOW_START_MS, statsWindowStartMs)
            .apply()
    }

    private suspend fun measureWifiUsageAndSync(forceFirebaseSync: Boolean) {
        val hasUsageAccess = QuotaServiceController.hasUsageAccessPermission(applicationContext)
        val now = System.currentTimeMillis()
        var crossedLimitNow = false
        var queriedTopApps: List<TopAppUsage>? = null
        var topAppsChanged = false
        var appQuotasChanged = false
        var updatedAppQuotasSnapshot: List<AppQuotaRule>? = null
        var userGiftsChanged = false
        var updatedUserGiftsSnapshot: List<UserGift>? = null

        val (cycleWindowStart, currentNetworkMode, shouldRefreshInstalled) = stateMutex.withLock {
            Triple(
                if (sessionStartTimestamp > 0L) sessionStartTimestamp else statsWindowStartMs,
                networkMode,
                installedApps.isEmpty() || forceFirebaseSync
            )
        }
        val currentQuotaPackages = stateMutex.withLock {
            appQuotas.map { it.packageName }.toSet()
        }
        val queriedInstalledApps = if (shouldRefreshInstalled) {
            AppUsageTracker.queryInstalledApps(applicationContext)
        } else {
            null
        }
        if (hasUsageAccess) {
            queriedTopApps = AppUsageTracker.queryTopApps(
                context = applicationContext,
                startTimeMs = cycleWindowStart,
                endTimeMs = now,
                networkMode = currentNetworkMode
            )
        }
        val queriedAppQuotaUsageMb = if (hasUsageAccess && currentQuotaPackages.isNotEmpty()) {
            AppUsageTracker.queryUsageForPackages(
                context = applicationContext,
                targetPackages = currentQuotaPackages,
                startTimeMs = cycleWindowStart,
                endTimeMs = now,
                networkMode = currentNetworkMode
            )
        } else {
            emptyMap()
        }

        val networkWindowBytes = if (hasUsageAccess) {
            queryUsageBytesViaNetworkStats(
                startTimeMs = statsWindowStartMs,
                endTimeMs = now,
                mode = currentNetworkMode
            )
        } else {
            0L
        }

        val alertEvaluation: QuotaAlertEvaluator.EvaluationResult
        var alertStateChanged = false
        val (wifiNow, mobileNow) = detectActiveTransports()

        stateMutex.withLock {
            isWifiConnected = wifiNow
            isMobileConnected = mobileNow
            val trafficTotal = safeTotalRxTxBytes()
            val networkMatchesMode = when (networkMode) {
                NetworkMode.ALL -> isWifiConnected || isMobileConnected
                NetworkMode.WIFI_ONLY -> isWifiConnected
                NetworkMode.MOBILE_ONLY -> isMobileConnected
            }
            val isAllowedToCount = networkMatchesMode &&
                userIsActive &&
                !isSelfPaused &&
                !QuotaRuntimeState.status.value.isVpnBlocking

            if (queriedInstalledApps != null) {
                installedApps = queriedInstalledApps
            }

            if (queriedTopApps != null) {
                val prevEncoded = TopAppsCodec.encode(topApps)
                val nextEncoded = TopAppsCodec.encode(queriedTopApps)
                if (nextEncoded != prevEncoded) {
                    topApps = queriedTopApps
                    topAppsChanged = true
                }
            }

            if (appQuotas.isNotEmpty() && queriedAppQuotaUsageMb.isNotEmpty()) {
                val nextRules = appQuotas.map { rule ->
                    val measuredMb = queriedAppQuotaUsageMb[rule.packageName]
                    if (measuredMb != null) {
                        val effectiveUsed = roundMbTo2Decimals(maxOf(measuredMb, rule.safeUsedMb))
                        rule.copy(usedMb = effectiveUsed)
                    } else {
                        rule
                    }
                }
                if (AppQuotasCodec.encode(nextRules) != AppQuotasCodec.encode(appQuotas)) {
                    appQuotas = nextRules
                    appQuotasChanged = true
                    updatedAppQuotasSnapshot = nextRules
                }
            }

            // Always evaluate timed gift expirations (claim window & post-claim quota validity)
            val prevGiftsEncoded = UserGiftsCodec.encode(userGifts)
            val giftEval = GiftQuotaEngine.evaluateExpirations(userGifts, now)
            userGifts = giftEval.gifts
            giftEval.newlyExpiredGifts.forEach { expired ->
                pendingGiftSyncById[expired.giftId] = expired
            }

            if (isAllowedToCount) {
                val trafficDelta = if (trafficTotal >= 0L) {
                    val delta = if (lastTrafficTotalBytes >= 0L && trafficTotal >= lastTrafficTotalBytes) {
                        trafficTotal - lastTrafficTotalBytes
                    } else {
                        0L
                    }
                    lastTrafficTotalBytes = trafficTotal
                    delta
                } else {
                    0L
                }

                val accountedNonGiftWindowBytes = (currentUsedBytes - initialFirebaseBytes).coerceAtLeast(0L)
                val netStatsUncountedDelta = if (hasUsageAccess) {
                    (networkWindowBytes - giftAbsorbedWindowBytes - accountedNonGiftWindowBytes)
                        .coerceAtLeast(0L)
                } else {
                    0L
                }

                val rawDeltaBytes = maxOf(trafficDelta, netStatsUncountedDelta)
                val prevBytes = currentUsedBytes
                val prevActiveGiftBytes = userGifts
                    .filter { it.isActiveQuota(now) }
                    .sumOf { (it.safeRemainingMb * BYTES_PER_MB).roundToLong() }

                if (rawDeltaBytes > 0L) {
                    val deduction = GiftQuotaEngine.deductUsageMb(
                        gifts = userGifts,
                        deltaMb = rawDeltaBytes.toDouble() / BYTES_PER_MB.toDouble(),
                        nowMs = now
                    )
                    userGifts = deduction.updatedGifts
                    deduction.modifiedGifts.forEach { modified ->
                        pendingGiftSyncById[modified.giftId] = modified
                    }

                    val absorbedBytes = (deduction.absorbedMb * BYTES_PER_MB)
                        .roundToLong()
                        .coerceIn(0L, rawDeltaBytes)
                    giftAbsorbedWindowBytes += absorbedBytes
                    val nonGiftDeltaBytes = (rawDeltaBytes - absorbedBytes).coerceAtLeast(0L)
                    pendingDeltaBytes += nonGiftDeltaBytes
                }

                currentUsedBytes = (baseUsedBytes + pendingDeltaBytes).coerceAtLeast(0L)
                saveDeltaPrefsLocked()

                val remainingActiveGiftBytes = userGifts
                    .filter { it.isActiveQuota(now) }
                    .sumOf { (it.safeRemainingMb * BYTES_PER_MB).roundToLong() }
                val limitBytes = quotaLimitMb * BYTES_PER_MB
                val wasBlocked = prevBytes >= limitBytes && prevActiveGiftBytes <= 0L
                val isNowBlocked = currentUsedBytes >= limitBytes && remainingActiveGiftBytes <= 0L
                if (!wasBlocked && isNowBlocked) {
                    crossedLimitNow = true
                }
            } else {
                // Keep baseline aligned while blocked, offline, self-paused, or on a bypassed transport
                if (trafficTotal >= 0L) {
                    lastTrafficTotalBytes = trafficTotal
                    saveDeltaPrefsLocked()
                }
            }

            val nextGiftsEncoded = UserGiftsCodec.encode(userGifts)
            if (nextGiftsEncoded != prevGiftsEncoded) {
                userGiftsChanged = true
                updatedUserGiftsSnapshot = userGifts
            }

            alertEvaluation = QuotaAlertEvaluator.evaluate(
                isLoggedIn = activeUsername.isNotBlank(),
                isActive = userIsActive,
                quotaLimitMb = quotaLimitMb,
                usedBytes = currentUsedBytes,
                sessionCycleTs = sessionStartTimestamp,
                lastAlertedCycleTs = alertedCycleTs,
                lastAlertedThresholdPct = alertedThresholdPct
            )
            if (alertEvaluation.updatedCycleTs != alertedCycleTs ||
                alertEvaluation.updatedThresholdPct != alertedThresholdPct
            ) {
                alertedCycleTs = alertEvaluation.updatedCycleTs
                alertedThresholdPct = alertEvaluation.updatedThresholdPct
                alertStateChanged = true
            }
        }

        if (topAppsChanged && queriedTopApps != null) {
            preferences.updateTopApps(queriedTopApps)
        }
        if (appQuotasChanged && updatedAppQuotasSnapshot != null) {
            preferences.updateAppQuotas(updatedAppQuotasSnapshot)
        }
        if (userGiftsChanged && updatedUserGiftsSnapshot != null) {
            preferences.updateUserGifts(updatedUserGiftsSnapshot)
            notifyUnseenClaimableGifts(updatedUserGiftsSnapshot, now)
        }
        if (alertStateChanged) {
            preferences.saveAlertState(
                alertEvaluation.updatedCycleTs,
                alertEvaluation.updatedThresholdPct
            )
        }

        val snapshot = publishAndEnforceState(forceNotify = false)
        alertEvaluation.alertToSend?.let { alertLevel ->
            QuotaNotificationHelper.notifyQuotaThresholdAlert(
                context = applicationContext,
                level = alertLevel,
                snapshot = snapshot
            )
        }

        if (crossedLimitNow || forceFirebaseSync || appQuotasChanged || userGiftsChanged) {
            syncUsedMbToFirebase(forceImmediate = crossedLimitNow || userGiftsChanged)
        }
    }

    private fun queryUsageBytesViaNetworkStats(
        startTimeMs: Long,
        endTimeMs: Long,
        mode: NetworkMode
    ): Long {
        val manager = networkStatsManager ?: return 0L
        if (endTimeMs <= startTimeMs) return 0L

        val transports = when (mode) {
            NetworkMode.ALL -> listOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE)
            NetworkMode.WIFI_ONLY -> listOf(ConnectivityManager.TYPE_WIFI)
            NetworkMode.MOBILE_ONLY -> listOf(ConnectivityManager.TYPE_MOBILE)
        }

        var sumBytes = 0L
        for (transport in transports) {
            sumBytes += try {
                @Suppress("DEPRECATION")
                val bucket = manager.querySummaryForDevice(
                    transport,
                    null,
                    startTimeMs,
                    endTimeMs
                )
                if (bucket != null) {
                    (bucket.rxBytes + bucket.txBytes).coerceAtLeast(0L)
                } else {
                    0L
                }
            } catch (_: SecurityException) {
                0L
            } catch (_: RemoteException) {
                0L
            } catch (_: Exception) {
                0L
            }
        }
        return sumBytes
    }

    private suspend fun syncUsedMbToFirebase(forceImmediate: Boolean) {
        val usernameSnap: String
        val computedUsedMb: Double
        val previousFirebaseMb: Double
        val syncedBytesSnap: Long
        val topAppsSnap: List<TopAppUsage>
        val encodedTopApps: String
        val prevSyncedTopApps: String
        val installedAppsSnap: List<InstalledAppInfo>
        val encodedInstalledApps: String
        val prevSyncedInstalledApps: String
        val appQuotasSnap: List<AppQuotaRule>
        val encodedAppQuotas: String
        val prevSyncedAppQuotas: String
        val pendingGiftsSnap: List<UserGift>

        stateMutex.withLock {
            usernameSnap = activeUsername
            syncedBytesSnap = currentUsedBytes
            computedUsedMb = roundMbTo2Decimals(
                syncedBytesSnap.toDouble() / BYTES_PER_MB.toDouble()
            )
            previousFirebaseMb = firebaseUsedMb
            topAppsSnap = topApps
            encodedTopApps = TopAppsCodec.encode(topAppsSnap)
            prevSyncedTopApps = lastSyncedTopAppsEncoded
            installedAppsSnap = installedApps
            encodedInstalledApps = InstalledAppsCodec.encode(installedAppsSnap)
            prevSyncedInstalledApps = lastSyncedInstalledAppsEncoded
            appQuotasSnap = appQuotas
            encodedAppQuotas = AppQuotasCodec.encode(appQuotasSnap)
            prevSyncedAppQuotas = lastSyncedAppQuotasEncoded
            pendingGiftsSnap = pendingGiftSyncById.values.toList()
        }

        if (usernameSnap.isBlank()) return

        val changed = abs(computedUsedMb - previousFirebaseMb) >= 0.01
        val topAppsChanged = encodedTopApps != prevSyncedTopApps && topAppsSnap.isNotEmpty()
        val appQuotasChanged = encodedAppQuotas != prevSyncedAppQuotas && appQuotasSnap.isNotEmpty()
        val installedAppsChanged =
            encodedInstalledApps != prevSyncedInstalledApps && installedAppsSnap.isNotEmpty()
        var anyNetworkAttempt = false

        if (changed || forceImmediate) {
            anyNetworkAttempt = true
            val result = firebaseRepo.updateUsedMb(usernameSnap, computedUsedMb)
            val now = System.currentTimeMillis()
            if (result.isSuccess) {
                val formattedMb = String.format(Locale.US, "%.2f", computedUsedMb)
                stateMutex.withLock {
                    firebaseUsedMb = computedUsedMb
                    baseUsedBytes = syncedBytesSnap
                    pendingDeltaBytes = (currentUsedBytes - syncedBytesSnap).coerceAtLeast(0L)
                    lastSyncEpochMs = now
                    syncStatusMessage = "تمت المزامنة ($formattedMb ميجابايت)"
                    saveDeltaPrefsLocked()
                }
                preferences.updateLocalUsage(computedUsedMb, now, topAppsSnap)
            } else {
                stateMutex.withLock {
                    syncStatusMessage = "غير متصل بالخادم • حفظ محلي"
                }
            }
        }

        if (topAppsChanged || (forceImmediate && topAppsSnap.isNotEmpty())) {
            anyNetworkAttempt = true
            val topResult = firebaseRepo.updateTopApps(usernameSnap, topAppsSnap)
            if (topResult.isSuccess) {
                stateMutex.withLock {
                    lastSyncedTopAppsEncoded = encodedTopApps
                }
            }
        }

        if (appQuotasChanged) {
            anyNetworkAttempt = true
            val appQuotaResult = firebaseRepo.updateAppQuotasUsage(usernameSnap, appQuotasSnap)
            if (appQuotaResult.isSuccess) {
                stateMutex.withLock {
                    lastSyncedAppQuotasEncoded = encodedAppQuotas
                }
            }
        }

        if (installedAppsChanged) {
            anyNetworkAttempt = true
            val installedResult = firebaseRepo.updateInstalledApps(usernameSnap, installedAppsSnap)
            if (installedResult.isSuccess) {
                stateMutex.withLock {
                    lastSyncedInstalledAppsEncoded = encodedInstalledApps
                }
            }
        }

        if (pendingGiftsSnap.isNotEmpty()) {
            anyNetworkAttempt = true
            val giftsSyncResult = firebaseRepo.syncUserGiftStates(usernameSnap, pendingGiftsSnap)
            if (giftsSyncResult.isSuccess) {
                stateMutex.withLock {
                    pendingGiftsSnap.forEach { synced ->
                        if (pendingGiftSyncById[synced.giftId] == synced) {
                            pendingGiftSyncById.remove(synced.giftId)
                        }
                    }
                    lastSyncedUserGiftsEncoded = UserGiftsCodec.encode(userGifts)
                }
            }
        }

        if (anyNetworkAttempt) {
            publishAndEnforceState(forceNotify = false)
        }
    }

    private suspend fun publishAndEnforceState(forceNotify: Boolean) = publishRuntimeState().also { snapshot ->
        if (snapshot.shouldBlockTraffic) {
            QuotaServiceController.activateSinkholeVpn(applicationContext)
        } else {
            QuotaServiceController.activateAllowVpn(
                context = applicationContext,
                blockedPackages = snapshot.effectiveBlockedPackages,
                speedLimitKbps = snapshot.effectiveSpeedLimitKbps
            )
        }

        val remainingMb = snapshot.remainingMb
        val isBlocked = snapshot.shouldBlockTraffic
        val exceededCount = snapshot.exceededAppQuotaPackages.size
        val giftRemainingMb = snapshot.activeGiftRemainingMb
        if (forceNotify ||
            remainingMb != lastNotifiedRemainingMb ||
            isBlocked != lastNotifiedBlockedState ||
            snapshot.isSelfPaused != lastNotifiedSelfPaused ||
            snapshot.effectiveSpeedLimitKbps != lastNotifiedSpeedLimitKbps ||
            snapshot.effectiveBlockedPackages.size != lastNotifiedBlockedPackagesCount ||
            exceededCount != lastNotifiedExceededAppCount ||
            snapshot.networkMode != lastNotifiedNetworkMode ||
            snapshot.isBypassedByNetworkMode != lastNotifiedBypassState ||
            abs(giftRemainingMb - lastNotifiedGiftMb) >= 0.05
        ) {
            lastNotifiedRemainingMb = remainingMb
            lastNotifiedBlockedState = isBlocked
            lastNotifiedSelfPaused = snapshot.isSelfPaused
            lastNotifiedSpeedLimitKbps = snapshot.effectiveSpeedLimitKbps
            lastNotifiedBlockedPackagesCount = snapshot.effectiveBlockedPackages.size
            lastNotifiedExceededAppCount = exceededCount
            lastNotifiedNetworkMode = snapshot.networkMode
            lastNotifiedBypassState = snapshot.isBypassedByNetworkMode
            lastNotifiedGiftMb = giftRemainingMb
            QuotaNotificationHelper.notifyMonitorUpdate(applicationContext, snapshot)
        }
    }

    private suspend fun publishRuntimeState() = stateMutex.withLock {
        val current = QuotaRuntimeState.status.value
        val updated = current.copy(
            isLoggedIn = activeUsername.isNotBlank(),
            username = activeUsername,
            quotaLimitMb = quotaLimitMb,
            usedBytes = currentUsedBytes,
            isActive = userIsActive,
            isSelfPaused = isSelfPaused,
            sessionStartTimestamp = sessionStartTimestamp,
            isWifiConnected = isWifiConnected,
            isMobileConnected = isMobileConnected,
            networkMode = networkMode,
            isMonitoring = true,
            lastSyncEpochMs = lastSyncEpochMs,
            syncStatusMessage = syncStatusMessage,
            vpnPermissionGranted = QuotaServiceController.isVpnPermissionGranted(applicationContext),
            hasUsageAccessPermission = QuotaServiceController.hasUsageAccessPermission(applicationContext),
            isBatteryOptimizationIgnored = QuotaServiceController.isBatteryOptimizationIgnored(applicationContext),
            isFirebaseConfigured = firebaseRepo.isFirebaseConfigured(),
            adminPin = adminPin,
            blockedPackages = blockedPackages,
            speedLimitKbps = speedLimitKbps,
            topApps = topApps,
            appQuotas = appQuotas,
            installedApps = if (installedApps.isNotEmpty()) installedApps else current.installedApps,
            installedAppsCount = if (installedApps.isNotEmpty()) installedApps.size else current.installedAppsCount,
            quotaTransfers = quotaTransfers,
            userGifts = userGifts
        )
        QuotaRuntimeState.update { updated }
        updated
    }

    private fun registerWifiCallback() {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                onTransportStateChanged()
            }

            override fun onLost(network: Network) {
                onTransportStateChanged()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                onTransportStateChanged()
            }
        }

        networkCallback = callback
        try {
            connectivityManager.registerNetworkCallback(request, callback)
        } catch (_: Exception) {
            // Safe fallback
        }
    }

    private fun onTransportStateChanged() {
        serviceScope.launch {
            val (wifiNow, mobileNow) = detectActiveTransports()
            stateMutex.withLock {
                isWifiConnected = wifiNow
                isMobileConnected = mobileNow
                val total = safeTotalRxTxBytes()
                if (total >= 0L) {
                    lastTrafficTotalBytes = total
                    saveDeltaPrefsLocked()
                }
            }
            measureWifiUsageAndSync(forceFirebaseSync = false)
        }
    }

    @Suppress("DEPRECATION")
    private fun detectActiveTransports(): Pair<Boolean, Boolean> {
        var wifi = false
        var mobile = false
        try {
            for (net in connectivityManager.allNetworks) {
                val caps = connectivityManager.getNetworkCapabilities(net) ?: continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) wifi = true
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) mobile = true
            }
            if (!wifi && !mobile) {
                val activeCaps = connectivityManager.activeNetwork?.let {
                    connectivityManager.getNetworkCapabilities(it)
                }
                if (activeCaps != null && !activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) wifi = true
                    if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) mobile = true
                }
            }
        } catch (_: Exception) {
            // Fallback
        }
        return wifi to mobile
    }

    private fun safeTotalRxTxBytes(): Long {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        if (rx == TrafficStats.UNSUPPORTED.toLong() || tx == TrafficStats.UNSUPPORTED.toLong()) {
            return -1L
        }
        return (rx + tx).coerceAtLeast(0L)
    }

    override fun onDestroy() {
        networkCallback?.let {
            try {
                connectivityManager.unregisterNetworkCallback(it)
            } catch (_: Exception) {
                // Ignore
            }
        }
        monitorJobs?.cancel()
        QuotaRuntimeState.update { it.copy(isMonitoring = false) }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
