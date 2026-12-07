package com.example.service

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Process
import com.example.data.BYTES_PER_MB
import com.example.data.NetworkMode
import com.example.data.TopAppUsage
import com.example.data.roundMbTo2Decimals

object AppUsageTracker {

    private const val MAX_TOP_APPS = 10
    private const val MIN_REPORTABLE_MB = 0.01

    @Suppress("DEPRECATION")
    fun queryTopApps(
        context: Context,
        startTimeMs: Long,
        endTimeMs: Long,
        networkMode: NetworkMode = NetworkMode.ALL
    ): List<TopAppUsage> {
        if (!QuotaServiceController.hasUsageAccessPermission(context)) {
            return emptyList()
        }
        val effectiveEnd = endTimeMs.coerceAtLeast(System.currentTimeMillis())
        val effectiveStart = if (startTimeMs in 1L until effectiveEnd) {
            startTimeMs
        } else {
            effectiveEnd - 24L * 60L * 60L * 1000L
        }

        val networkStatsManager = context.getSystemService(NetworkStatsManager::class.java)
            ?: return emptyList()
        val usageStatsManager = context.getSystemService(UsageStatsManager::class.java)
        val pm = context.packageManager

        val foregroundTimeByPackage = buildMap {
            if (usageStatsManager != null) {
                try {
                    val stats = usageStatsManager.queryUsageStats(
                        UsageStatsManager.INTERVAL_DAILY,
                        effectiveStart,
                        effectiveEnd
                    )
                    for (entry in stats.orEmpty()) {
                        val pkg = entry.packageName ?: continue
                        val prev = get(pkg) ?: 0L
                        put(pkg, prev + entry.totalTimeInForeground)
                    }
                } catch (_: Exception) {
                    // Fallback gracefully to NetworkStats UID resolution
                }
            }
        }

        val transports = when (networkMode) {
            NetworkMode.ALL -> listOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE)
            NetworkMode.WIFI_ONLY -> listOf(ConnectivityManager.TYPE_WIFI)
            NetworkMode.MOBILE_ONLY -> listOf(ConnectivityManager.TYPE_MOBILE)
        }

        val bytesByUid = HashMap<Int, Long>()
        for (transport in transports) {
            var networkStats: NetworkStats? = null
            try {
                networkStats = networkStatsManager.querySummary(
                    transport,
                    null,
                    effectiveStart,
                    effectiveEnd
                )
                val bucket = NetworkStats.Bucket()
                while (networkStats != null && networkStats.hasNextBucket()) {
                    networkStats.getNextBucket(bucket)
                    val uid = bucket.uid
                    if (uid < Process.FIRST_APPLICATION_UID) continue
                    val total = (bucket.rxBytes + bucket.txBytes).coerceAtLeast(0L)
                    if (total > 0L) {
                        bytesByUid[uid] = (bytesByUid[uid] ?: 0L) + total
                    }
                }
            } catch (_: SecurityException) {
                // Skip transport if restricted on this OS version
            } catch (_: Exception) {
                // Skip unavailable transport
            } finally {
                try {
                    networkStats?.close()
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }

        if (bytesByUid.isEmpty()) return emptyList()

        val bytesByPackage = HashMap<String, Long>()
        for ((uid, bytes) in bytesByUid) {
            val packages = try {
                pm.getPackagesForUid(uid)?.toList().orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
            if (packages.isEmpty()) continue

            val chosenPackage = pickPrimaryPackage(
                pm = pm,
                packages = packages,
                selfPackage = context.packageName,
                foregroundTimeByPackage = foregroundTimeByPackage
            ) ?: continue

            bytesByPackage[chosenPackage] = (bytesByPackage[chosenPackage] ?: 0L) + bytes
        }

        return bytesByPackage.entries
            .asSequence()
            .mapNotNull { (pkg, bytes) ->
                val usedMb = roundMbTo2Decimals(bytes.toDouble() / BYTES_PER_MB.toDouble())
                if (usedMb < MIN_REPORTABLE_MB) return@mapNotNull null
                val label = resolveAppLabel(pm, pkg)
                TopAppUsage(
                    appName = label,
                    packageName = pkg,
                    usedMb = usedMb
                )
            }
            .sortedByDescending { it.usedMb }
            .take(MAX_TOP_APPS)
            .toList()
    }

    @Suppress("DEPRECATION")
    fun queryUsageForPackages(
        context: Context,
        targetPackages: Set<String>,
        startTimeMs: Long,
        endTimeMs: Long,
        networkMode: NetworkMode = NetworkMode.ALL
    ): Map<String, Double> {
        if (targetPackages.isEmpty() || !QuotaServiceController.hasUsageAccessPermission(context)) {
            return emptyMap()
        }
        val effectiveEnd = endTimeMs.coerceAtLeast(System.currentTimeMillis())
        val effectiveStart = if (startTimeMs in 1L until effectiveEnd) {
            startTimeMs
        } else {
            effectiveEnd - 24L * 60L * 60L * 1000L
        }

        val networkStatsManager = context.getSystemService(NetworkStatsManager::class.java)
            ?: return emptyMap()
        val pm = context.packageManager

        val packagesByUid = HashMap<Int, MutableList<String>>()
        for (pkg in targetPackages) {
            val trimmed = pkg.trim()
            if (trimmed.isEmpty() || trimmed == context.packageName) continue
            try {
                val appInfo = pm.getApplicationInfo(trimmed, 0)
                packagesByUid.getOrPut(appInfo.uid) { mutableListOf() }.add(trimmed)
            } catch (_: Exception) {
                // App not installed
            }
        }
        if (packagesByUid.isEmpty()) return emptyMap()

        val transports = when (networkMode) {
            NetworkMode.ALL -> listOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE)
            NetworkMode.WIFI_ONLY -> listOf(ConnectivityManager.TYPE_WIFI)
            NetworkMode.MOBILE_ONLY -> listOf(ConnectivityManager.TYPE_MOBILE)
        }

        val bytesByUid = HashMap<Int, Long>()
        for (transport in transports) {
            var networkStats: NetworkStats? = null
            try {
                networkStats = networkStatsManager.querySummary(
                    transport,
                    null,
                    effectiveStart,
                    effectiveEnd
                )
                val bucket = NetworkStats.Bucket()
                while (networkStats != null && networkStats.hasNextBucket()) {
                    networkStats.getNextBucket(bucket)
                    val uid = bucket.uid
                    if (uid !in packagesByUid) continue
                    val total = (bucket.rxBytes + bucket.txBytes).coerceAtLeast(0L)
                    if (total > 0L) {
                        bytesByUid[uid] = (bytesByUid[uid] ?: 0L) + total
                    }
                }
            } catch (_: SecurityException) {
                // Skip restricted transport
            } catch (_: Exception) {
                // Skip unavailable transport
            } finally {
                try {
                    networkStats?.close()
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }

        val usageMbByPackage = HashMap<String, Double>()
        for ((uid, pkgList) in packagesByUid) {
            val totalMb = roundMbTo2Decimals((bytesByUid[uid] ?: 0L).toDouble() / BYTES_PER_MB.toDouble())
            for (pkg in pkgList) {
                usageMbByPackage[pkg] = totalMb
            }
        }
        return usageMbByPackage
    }

    private fun pickPrimaryPackage(
        pm: PackageManager,
        packages: List<String>,
        selfPackage: String,
        foregroundTimeByPackage: Map<String, Long>
    ): String? {
        val candidates = packages.filter { it != selfPackage }
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates[0]

        val mostUsedForeground = candidates.maxByOrNull { foregroundTimeByPackage[it] ?: 0L }
        if (mostUsedForeground != null && (foregroundTimeByPackage[mostUsedForeground] ?: 0L) > 0L) {
            return mostUsedForeground
        }

        val launchable = candidates.firstOrNull { pkg ->
            try {
                pm.getLaunchIntentForPackage(pkg) != null
            } catch (_: Exception) {
                false
            }
        }
        return launchable ?: candidates.first()
    }

    private fun resolveAppLabel(pm: PackageManager, packageName: String): String {
        return try {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString().trim().ifBlank { packageName }
        } catch (_: Exception) {
            packageName
        }
    }

    fun queryInstalledApps(context: Context): List<com.example.data.InstalledAppInfo> {
        val pm = context.packageManager
        val selfPackage = context.packageName
        val seenPackages = HashSet<String>()
        val result = ArrayList<com.example.data.InstalledAppInfo>()

        // 1. All launchable apps (works reliably for every user-facing app, YouTube, Chrome, games, etc.)
        try {
            val launcherIntent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
                addCategory(android.content.Intent.CATEGORY_LAUNCHER)
            }
            val resolved = pm.queryIntentActivities(launcherIntent, 0)
            for (info in resolved) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == selfPackage || !seenPackages.add(pkg)) continue
                val label = info.loadLabel(pm)?.toString()?.trim()?.ifBlank { pkg } ?: pkg
                result.add(com.example.data.InstalledAppInfo(appName = label, packageName = pkg))
            }
        } catch (_: Exception) {
            // Fallback to getInstalledApplications
        }

        // 2. Also include any non-system installed applications via QUERY_ALL_PACKAGES
        try {
            val installed = pm.getInstalledApplications(0)
            for (appInfo in installed) {
                val pkg = appInfo.packageName ?: continue
                if (pkg == selfPackage || !seenPackages.add(pkg)) continue
                val isSystemApp = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                val isUpdatedSystem = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                if (!isSystemApp || isUpdatedSystem) {
                    val label = pm.getApplicationLabel(appInfo).toString().trim().ifBlank { pkg }
                    result.add(com.example.data.InstalledAppInfo(appName = label, packageName = pkg))
                }
            }
        } catch (_: Exception) {
            // Ignore if restricted
        }

        return result.sortedBy { it.appName.lowercase(java.util.Locale.getDefault()) }
    }
}
