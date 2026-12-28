package com.example.data

import java.util.Locale
import kotlin.math.roundToLong

const val BYTES_PER_MB: Long = 1024L * 1024L
const val BYTES_PER_GB: Long = 1024L * 1024L * 1024L

fun roundMbTo2Decimals(mb: Double): Double {
    val safe = mb.coerceAtLeast(0.0)
    return (safe * 100.0).roundToLong() / 100.0
}

data class TopAppUsage(
    val appName: String,
    val packageName: String,
    val usedMb: Double
) {
    fun toFirebaseMap(): Map<String, Any> = mapOf(
        "app_name" to appName,
        "package_name" to packageName,
        "used_mb" to roundMbTo2Decimals(usedMb)
    )
}

data class InstalledAppInfo(
    val appName: String,
    val packageName: String
) {
    fun toFirebaseMap(): Map<String, Any> = mapOf(
        "app_name" to appName,
        "package_name" to packageName
    )
}

data class AppUpdateConfig(
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val apkUrl: String = "",
    val apkSizeMb: Double = 0.0,
    val updateNotes: String = "",
    val forceUpdate: Boolean = false,
    val targetType: String = "all",
    val targetUser: String = "",
    val expiresAt: Long = 0L,
    val hideAfterHours: Double = 0.0
)

enum class NetworkMode(
    val id: String,
    val labelAr: String,
    val descriptionAr: String
) {
    ALL(
        id = "all",
        labelAr = "الكل (واي فاي وداتا)",
        descriptionAr = "احتساب الباقة وتطبيق القيود على الواي فاي وبيانات الموبايل"
    ),
    WIFI_ONLY(
        id = "wifi_only",
        labelAr = "واي فاي فقط",
        descriptionAr = "احتساب الباقة والحظر على الواي فاي فقط وتمرير بيانات الموبايل"
    ),
    MOBILE_ONLY(
        id = "mobile_only",
        labelAr = "بيانات الموبايل فقط",
        descriptionAr = "احتساب الباقة والحظر على بيانات الموبايل فقط وتمرير الواي فاي"
    );

    companion object {
        fun fromId(id: String?): NetworkMode {
            val normalized = id?.trim()?.lowercase(Locale.US)
            return entries.firstOrNull { it.id == normalized } ?: ALL
        }
    }
}

data class QuotaTransferRecord(
    val id: String = "",
    val timestamp: Long = 0L,
    val direction: String = "sent",
    val peerUsername: String = "",
    val amountMb: Double = 0.0
) {
    val isSent: Boolean
        get() = direction.equals("sent", ignoreCase = true)
}

data class AppQuotaRule(
    val packageName: String,
    val appName: String,
    val quotaMb: Double,
    val usedMb: Double = 0.0
) {
    val firebaseKey: String
        get() = AppQuotasCodec.firebaseKeyForPackage(packageName)

    val safeQuotaMb: Double
        get() = roundMbTo2Decimals(quotaMb)

    val safeUsedMb: Double
        get() = roundMbTo2Decimals(usedMb)

    val isExceeded: Boolean
        get() = safeQuotaMb > 0.0 && safeUsedMb >= safeQuotaMb

    val remainingMb: Double
        get() = (safeQuotaMb - safeUsedMb).coerceAtLeast(0.0)

    val usageFraction: Float
        get() = if (safeQuotaMb <= 0.0) 1f else (safeUsedMb / safeQuotaMb).toFloat().coerceIn(0f, 1f)

    fun toFirebaseMap(): Map<String, Any> = mapOf(
        "package_name" to packageName.trim(),
        "app_name" to appName.trim().ifEmpty { packageName.trim() },
        "quota_mb" to safeQuotaMb,
        "used_mb" to safeUsedMb
    )
}

enum class AppThemePreset(
    val id: String,
    val displayNameAr: String,
    val subtitleAr: String,
    val isDark: Boolean
) {
    CRISP_DAYLIGHT("crisp_daylight", "أبيض وأحمر (الرسمي)", "فاتح • خلفية بيضاء وأحمر الشعار", false),
    EMERALD_CYBER("emerald_cyber", "جيجاتك الداكن", "داكن • أحمر العلامة وأوبسيديان", true),
    AURORA_VIOLET("aurora_violet", "الجرافيت القرمزي", "داكن • رمادي جرافيت وأحمر", true),
    SUNSET_AMBER("sunset_amber", "الإسبريسو الدافئ", "داكن • بني داكن ولمسات قرمزية", true);

    companion object {
        fun fromId(id: String?): AppThemePreset =
            entries.firstOrNull { it.id == id } ?: CRISP_DAYLIGHT
    }
}

enum class QuotaGaugeStyle(
    val id: String,
    val displayNameAr: String,
    val descriptionAr: String
) {
    DEFAULT(
        id = "default",
        displayNameAr = "العرض الافتراضي",
        descriptionAr = "مقياس دائري متزن يوضح المتبقي ونسبة الاستهلاك"
    ),
    REMAINING_BAR(
        id = "remaining_bar",
        displayNameAr = "شريط الباقة المتبقية",
        descriptionAr = "شريط أفقي واضح يبرز الرصيد المتبقي من إجمالي الباقة"
    );

    companion object {
        fun fromId(id: String?): QuotaGaugeStyle = when (id) {
            REMAINING_BAR.id -> REMAINING_BAR
            else -> DEFAULT
        }
    }
}

data class AppearancePreferences(
    val themePreset: AppThemePreset = AppThemePreset.CRISP_DAYLIGHT,
    val quotaGaugeStyle: QuotaGaugeStyle = QuotaGaugeStyle.DEFAULT
)

enum class QuotaAlertLevel(val thresholdPct: Int) {
    WARNING_75(75),
    WARNING_90(90)
}

object QuotaAlertEvaluator {
    data class EvaluationResult(
        val alertToSend: QuotaAlertLevel?,
        val updatedCycleTs: Long,
        val updatedThresholdPct: Int
    )

    fun evaluate(
        isLoggedIn: Boolean,
        isActive: Boolean,
        quotaLimitMb: Long,
        usedBytes: Long,
        sessionCycleTs: Long,
        lastAlertedCycleTs: Long,
        lastAlertedThresholdPct: Int
    ): EvaluationResult {
        if (!isLoggedIn || !isActive || quotaLimitMb <= 0L) {
            return EvaluationResult(null, lastAlertedCycleTs, lastAlertedThresholdPct)
        }

        val effectiveCycleTs = if (sessionCycleTs > 0L) sessionCycleTs else 1L
        val limitBytes = quotaLimitMb * BYTES_PER_MB
        if (limitBytes <= 0L) {
            return EvaluationResult(null, lastAlertedCycleTs, lastAlertedThresholdPct)
        }

        val percentage = (usedBytes.coerceAtLeast(0L).toDouble() * 100.0) / limitBytes.toDouble()

        // Reset threshold markers when starting a new quota cycle or when admin lowered usage below 75%
        var currentCycleTs = lastAlertedCycleTs
        var currentThreshold = lastAlertedThresholdPct
        if (currentCycleTs != effectiveCycleTs || percentage < 75.0) {
            currentCycleTs = effectiveCycleTs
            currentThreshold = 0
        }

        if (percentage >= 100.0) {
            // Quota already exceeded; blocking notification handles 100% state
            val marked = maxOf(currentThreshold, 90)
            return EvaluationResult(null, currentCycleTs, marked)
        }

        return when {
            percentage >= 90.0 && currentThreshold < 90 -> {
                EvaluationResult(QuotaAlertLevel.WARNING_90, currentCycleTs, 90)
            }
            percentage >= 75.0 && currentThreshold < 75 -> {
                EvaluationResult(QuotaAlertLevel.WARNING_75, currentCycleTs, 75)
            }
            else -> {
                EvaluationResult(null, currentCycleTs, currentThreshold)
            }
        }
    }
}

data class UserQuotaRecord(
    val username: String,
    val quotaLimitMb: Long,
    val usedMb: Double,
    val isActive: Boolean,
    val isSelfPaused: Boolean = false,
    val sessionStartTimestamp: Long = System.currentTimeMillis(),
    val adminPin: String = "",
    val blockedPackages: List<String> = emptyList(),
    val speedLimitKbps: Long = 0L,
    val topApps: List<TopAppUsage> = emptyList(),
    val appQuotas: List<AppQuotaRule> = emptyList(),
    val networkMode: NetworkMode = NetworkMode.ALL,
    val quotaTransfers: List<QuotaTransferRecord> = emptyList()
)

data class PersistedSession(
    val isLoggedIn: Boolean = false,
    val username: String = "",
    val quotaLimitMb: Long = 0L,
    val usedMb: Double = 0.0,
    val isActive: Boolean = false,
    val isSelfPaused: Boolean = false,
    val sessionStartTimestamp: Long = 0L,
    val lastSyncEpochMs: Long = 0L,
    val adminPin: String = "",
    val blockedPackages: Set<String> = emptySet(),
    val speedLimitKbps: Long = 0L,
    val topApps: List<TopAppUsage> = emptyList(),
    val appQuotas: List<AppQuotaRule> = emptyList(),
    val alertedCycleTs: Long = 0L,
    val alertedThresholdPct: Int = 0,
    val networkMode: NetworkMode = NetworkMode.ALL,
    val quotaTransfers: List<QuotaTransferRecord> = emptyList(),
    val userGifts: List<UserGift> = emptyList()
) {
    val effectiveUsedBytes: Long
        get() = (usedMb.coerceAtLeast(0.0) * BYTES_PER_MB).roundToLong()

    val shouldBlockTraffic: Boolean
        get() = !isLoggedIn || !isActive || isSelfPaused ||
            effectiveUsedBytes >= (quotaLimitMb.coerceAtLeast(0L) * BYTES_PER_MB)
}

data class QuotaStatusSnapshot(
    val isLoggedIn: Boolean = false,
    val username: String = "",
    val quotaLimitMb: Long = 0L,
    val usedBytes: Long = 0L,
    val isActive: Boolean = false,
    val isSelfPaused: Boolean = false,
    val sessionStartTimestamp: Long = 0L,
    val isWifiConnected: Boolean = false,
    val isMobileConnected: Boolean = false,
    val networkMode: NetworkMode = NetworkMode.ALL,
    val isMonitoring: Boolean = false,
    val isVpnBlocking: Boolean = false,
    val vpnPermissionGranted: Boolean = false,
    val hasUsageAccessPermission: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = false,
    val isAlwaysOnActive: Boolean = false,
    val isLockdownEnabled: Boolean = false,
    val lastSyncEpochMs: Long = 0L,
    val syncStatusMessage: String = "",
    val isFirebaseConfigured: Boolean = true,
    val adminPin: String = "",
    val blockedPackages: Set<String> = emptySet(),
    val speedLimitKbps: Long = 0L,
    val topApps: List<TopAppUsage> = emptyList(),
    val appQuotas: List<AppQuotaRule> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val installedAppsCount: Int = 0,
    val quotaTransfers: List<QuotaTransferRecord> = emptyList(),
    val userGifts: List<UserGift> = emptyList()
) {
    val effectiveUsedMb: Double
        get() = roundMbTo2Decimals(usedBytes.coerceAtLeast(0L).toDouble() / BYTES_PER_MB.toDouble())

    val quotaLimitBytes: Long
        get() = quotaLimitMb.coerceAtLeast(0L) * BYTES_PER_MB

    val remainingBytes: Long
        get() = (quotaLimitBytes - usedBytes.coerceAtLeast(0L)).coerceAtLeast(0L)

    val remainingMb: Long
        get() = remainingBytes / BYTES_PER_MB

    fun activeClaimedGifts(nowMs: Long = System.currentTimeMillis()): List<UserGift> =
        userGifts.filter { it.isActiveQuota(nowMs) }

    fun unclaimedAvailableGifts(nowMs: Long = System.currentTimeMillis()): List<UserGift> =
        userGifts.filter { it.isClaimable(nowMs) }

    val activeGiftRemainingMb: Double
        get() {
            val nowMs = System.currentTimeMillis()
            return roundMbTo2Decimals(
                userGifts
                    .filter { it.isActiveQuota(nowMs) }
                    .sumOf { it.safeRemainingMb }
            )
        }

    val activeGiftRemainingBytes: Long
        get() = (activeGiftRemainingMb * BYTES_PER_MB).roundToLong().coerceAtLeast(0L)

    val unclaimedGiftsCount: Int
        get() {
            val nowMs = System.currentTimeMillis()
            return userGifts.count { it.isClaimable(nowMs) }
        }

    val totalEffectiveRemainingBytes: Long
        get() = remainingBytes + activeGiftRemainingBytes

    val isBypassedByNetworkMode: Boolean
        get() = when (networkMode) {
            NetworkMode.ALL -> false
            NetworkMode.WIFI_ONLY -> isMobileConnected && !isWifiConnected
            NetworkMode.MOBILE_ONLY -> isWifiConnected && !isMobileConnected
        }

    val isTrackedNetworkConnected: Boolean
        get() = when (networkMode) {
            NetworkMode.ALL -> isWifiConnected || isMobileConnected
            NetworkMode.WIFI_ONLY -> isWifiConnected
            NetworkMode.MOBILE_ONLY -> isMobileConnected
        }

    val exceededAppQuotaPackages: Set<String>
        get() = appQuotas
            .filter { it.isExceeded }
            .map { it.packageName.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    val effectiveBlockedPackages: Set<String>
        get() = if (isBypassedByNetworkMode) emptySet() else (blockedPackages + exceededAppQuotaPackages)

    val effectiveSpeedLimitKbps: Long
        get() = if (isBypassedByNetworkMode) 0L else speedLimitKbps

    val shouldBlockTraffic: Boolean
        get() = !isLoggedIn || !isActive || isSelfPaused ||
            (!isBypassedByNetworkMode && usedBytes.coerceAtLeast(0L) >= quotaLimitBytes && activeGiftRemainingBytes <= 0L)

    val usageFraction: Float
        get() {
            val limit = quotaLimitBytes
            return if (limit <= 0L) 1f else (usedBytes.coerceAtLeast(0L).toFloat() / limit.toFloat()).coerceIn(0f, 1f)
        }

    val blockReason: BlockReason?
        get() = when {
            !isLoggedIn -> null
            !isActive -> BlockReason.ACCOUNT_DISABLED
            isSelfPaused -> BlockReason.SELF_PAUSED
            !isBypassedByNetworkMode &&
                usedBytes.coerceAtLeast(0L) >= quotaLimitBytes &&
                activeGiftRemainingBytes <= 0L -> BlockReason.QUOTA_EXCEEDED
            else -> null
        }
}

enum class BlockReason {
    ACCOUNT_DISABLED,
    SELF_PAUSED,
    QUOTA_EXCEEDED
}

object DataFormatter {
    fun formatBytes(bytes: Long): String {
        val safeBytes = bytes.coerceAtLeast(0L)
        return when {
            safeBytes >= BYTES_PER_GB -> {
                String.format(Locale.US, "%.2f جيجابايت", safeBytes.toDouble() / BYTES_PER_GB.toDouble())
            }
            safeBytes >= BYTES_PER_MB -> {
                String.format(Locale.US, "%.2f ميجابايت", safeBytes.toDouble() / BYTES_PER_MB.toDouble())
            }
            safeBytes >= 1024L -> {
                String.format(Locale.US, "%.0f كيلوبايت", safeBytes.toDouble() / 1024.0)
            }
            else -> "$safeBytes بايت"
        }
    }

    fun formatMb(mb: Long): String {
        val safeMb = mb.coerceAtLeast(0L)
        return if (safeMb >= 1024L) {
            String.format(Locale.US, "%.2f جيجابايت", safeMb.toDouble() / 1024.0)
        } else {
            "$safeMb ميجابايت"
        }
    }

    fun formatMbDouble(mb: Double): String {
        val safeMb = mb.coerceAtLeast(0.0)
        return if (safeMb >= 1024.0) {
            String.format(Locale.US, "%.2f جيجابايت", safeMb / 1024.0)
        } else {
            String.format(Locale.US, "%.2f ميجابايت", safeMb)
        }
    }
}

object TopAppsCodec {
    fun encode(items: List<TopAppUsage>): String {
        if (items.isEmpty()) return ""
        return items.joinToString("\n") { item ->
            val safeName = item.appName.replace("|", " ").replace("\n", " ").trim()
            val safePkg = item.packageName.replace("|", "").replace("\n", "").trim()
            "$safePkg|$safeName|${roundMbTo2Decimals(item.usedMb)}"
        }
    }

    fun decode(raw: String?): List<TopAppUsage> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size < 3) return@mapNotNull null
                val pkg = parts[0].trim()
                val name = parts[1].trim()
                val usedMb = parts[2].trim().toDoubleOrNull() ?: return@mapNotNull null
                if (pkg.isEmpty() || name.isEmpty()) return@mapNotNull null
                TopAppUsage(appName = name, packageName = pkg, usedMb = roundMbTo2Decimals(usedMb))
            }
            .toList()
    }
}

object InstalledAppsCodec {
    fun encode(items: List<InstalledAppInfo>): String {
        if (items.isEmpty()) return ""
        return items.joinToString("\n") { item ->
            val safeName = item.appName.replace("|", " ").replace("\n", " ").trim()
            val safePkg = item.packageName.replace("|", "").replace("\n", "").trim()
            "$safePkg|$safeName"
        }
    }
}

object AppQuotasCodec {
    private val INVALID_KEY_CHARS = Regex("[.$#\\[\\]/\\s]+")

    fun firebaseKeyForPackage(packageName: String): String {
        val cleaned = packageName.trim().replace(INVALID_KEY_CHARS, "_").trim('_')
        return cleaned.ifEmpty { "app_unknown" }
    }

    fun encode(items: List<AppQuotaRule>): String {
        if (items.isEmpty()) return ""
        return items
            .sortedBy { it.packageName.lowercase(Locale.US) }
            .joinToString("\n") { item ->
                val safePkg = item.packageName.replace("|", "").replace("\n", "").trim()
                val safeName = item.appName.replace("|", " ").replace("\n", " ").trim()
                "$safePkg|$safeName|${item.safeQuotaMb}|${item.safeUsedMb}"
            }
    }

    fun decode(raw: String?): List<AppQuotaRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size < 4) return@mapNotNull null
                val pkg = parts[0].trim()
                val name = parts[1].trim()
                val quotaMb = parts[2].trim().toDoubleOrNull() ?: return@mapNotNull null
                val usedMb = parts[3].trim().toDoubleOrNull() ?: 0.0
                if (pkg.isEmpty() || quotaMb <= 0.0) return@mapNotNull null
                AppQuotaRule(
                    packageName = pkg,
                    appName = name.ifEmpty { pkg },
                    quotaMb = roundMbTo2Decimals(quotaMb),
                    usedMb = roundMbTo2Decimals(usedMb)
                )
            }
            .sortedBy { it.appName.lowercase(Locale.getDefault()) }
            .toList()
    }
}

object QuotaTransfersCodec {
    private const val MAX_CACHED_TRANSFERS = 30

    fun encode(items: List<QuotaTransferRecord>): String {
        if (items.isEmpty()) return ""
        return items
            .sortedByDescending { it.timestamp }
            .take(MAX_CACHED_TRANSFERS)
            .joinToString("\n") { item ->
                val safeId = item.id.replace("|", "").replace("\n", "").trim()
                val safeDir = if (item.isSent) "sent" else "received"
                val safePeer = item.peerUsername.replace("|", "").replace("\n", "").trim()
                val safeMb = roundMbTo2Decimals(item.amountMb)
                "$safeId|${item.timestamp}|$safeDir|$safePeer|$safeMb"
            }
    }

    fun decode(raw: String?): List<QuotaTransferRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size < 5) return@mapNotNull null
                val id = parts[0].trim()
                val ts = parts[1].trim().toLongOrNull() ?: 0L
                val dir = parts[2].trim().lowercase(Locale.US)
                val peer = parts[3].trim()
                val amount = parts[4].trim().toDoubleOrNull() ?: return@mapNotNull null
                if (peer.isEmpty() || amount <= 0.0) return@mapNotNull null
                QuotaTransferRecord(
                    id = id,
                    timestamp = ts,
                    direction = if (dir == "sent") "sent" else "received",
                    peerUsername = peer,
                    amountMb = roundMbTo2Decimals(amount)
                )
            }
            .sortedByDescending { it.timestamp }
            .toList()
    }
}
