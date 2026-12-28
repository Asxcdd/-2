package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AppConfigRemoteUpdate
import com.example.data.AppQuotaRule
import com.example.data.AppQuotasCodec
import com.example.data.AppThemePreset
import com.example.data.AppUpdateConfig
import com.example.data.AuthResult
import com.example.data.BYTES_PER_MB
import com.example.data.DataFormatter
import com.example.data.FirebaseQuotaRepository
import com.example.data.GiftQuotaEngine
import com.example.data.GiftStatus
import com.example.data.NetworkMode
import com.example.data.QuotaGaugeStyle
import com.example.data.QuotaPreferences
import com.example.data.QuotaStatusSnapshot
import com.example.data.TransferQuotaResult
import com.example.data.UserGift
import com.example.data.roundMbTo2Decimals
import com.example.service.QuotaRuntimeState
import com.example.service.QuotaServiceController
import com.example.updater.ApkValidationResult
import com.example.updater.AppUpdateManager
import com.example.updater.UpdateCheckResult
import com.example.updater.UpdateDialogState
import com.example.updater.canDismissUpdateState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

data class TransferUiState(
    val isTransferring: Boolean = false,
    val isLoadingTargets: Boolean = false,
    val availableTargets: List<String> = emptyList(),
    val errorMessage: String? = null,
    val successMessage: String? = null
)

data class GiftClaimUiState(
    val isClaiming: Boolean = false,
    val revealedGift: UserGift? = null,
    val errorMessage: String? = null
)

data class MainUiState(
    val isInitializing: Boolean = true,
    val isLoggingIn: Boolean = false,
    val loginError: String? = null,
    val updateDialogState: UpdateDialogState = UpdateDialogState.Hidden,
    val themePreset: AppThemePreset = AppThemePreset.CRISP_DAYLIGHT,
    val quotaGaugeStyle: QuotaGaugeStyle = QuotaGaugeStyle.DEFAULT,
    val transferState: TransferUiState = TransferUiState(),
    val giftClaimState: GiftClaimUiState = GiftClaimUiState(),
    val snapshot: QuotaStatusSnapshot = QuotaStatusSnapshot()
)

private data class LocalUiFlags(
    val isInitializing: Boolean = true,
    val isLoggingIn: Boolean = false,
    val loginError: String? = null,
    val updateDialogState: UpdateDialogState = UpdateDialogState.Hidden,
    val transferState: TransferUiState = TransferUiState(),
    val giftClaimState: GiftClaimUiState = GiftClaimUiState()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = QuotaPreferences(appContext)
    private val repository = FirebaseQuotaRepository(appContext)

    private val uiFlags = MutableStateFlow(LocalUiFlags())
    private var dismissedUpdateVersionCode: Int? = null
    private var activeDownloadJob: Job? = null
    private var latestAppConfig: AppUpdateConfig? = null
    private var updateExpiryJob: Job? = null

    val uiState: StateFlow<MainUiState> = combine(
        uiFlags,
        QuotaRuntimeState.status,
        preferences.appearanceFlow
    ) { flags, snapshot, appearance ->
        MainUiState(
            isInitializing = flags.isInitializing,
            isLoggingIn = flags.isLoggingIn,
            loginError = flags.loginError,
            updateDialogState = flags.updateDialogState,
            themePreset = appearance.themePreset,
            quotaGaugeStyle = appearance.quotaGaugeStyle,
            transferState = flags.transferState,
            giftClaimState = flags.giftClaimState,
            snapshot = snapshot
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState()
    )

    init {
        restoreSession()
        observeFirebaseAppConfig()
        checkForAppUpdates()
    }

    private fun restoreSession() {
        viewModelScope.launch {
            QuotaRuntimeState.refreshCapabilities(appContext)
            val session = preferences.getSessionSnapshot()
            if (session.isLoggedIn && session.username.isNotBlank()) {
                QuotaRuntimeState.update {
                    it.copy(
                        isLoggedIn = true,
                        username = session.username,
                        quotaLimitMb = session.quotaLimitMb,
                        usedBytes = session.effectiveUsedBytes,
                        isActive = session.isActive,
                        isSelfPaused = session.isSelfPaused,
                        sessionStartTimestamp = session.sessionStartTimestamp,
                        lastSyncEpochMs = session.lastSyncEpochMs,
                        adminPin = session.adminPin,
                        blockedPackages = session.blockedPackages,
                        speedLimitKbps = session.speedLimitKbps,
                        topApps = session.topApps,
                        appQuotas = session.appQuotas,
                        networkMode = session.networkMode,
                        quotaTransfers = session.quotaTransfers,
                        userGifts = GiftQuotaEngine.evaluateExpirations(
                            session.userGifts,
                            System.currentTimeMillis()
                        ).gifts
                    )
                }
                QuotaServiceController.startProtection(appContext)
                if (QuotaServiceController.isVpnPermissionGranted(appContext)) {
                    val runtime = QuotaRuntimeState.status.value
                    if (runtime.shouldBlockTraffic) {
                        QuotaServiceController.activateSinkholeVpn(appContext)
                    } else {
                        QuotaServiceController.activateAllowVpn(
                            context = appContext,
                            blockedPackages = runtime.effectiveBlockedPackages,
                            speedLimitKbps = runtime.effectiveSpeedLimitKbps
                        )
                    }
                }
                refreshTransferTargets()
            }
            uiFlags.update { it.copy(isInitializing = false) }
        }
    }

    private fun observeFirebaseAppConfig() {
        viewModelScope.launch {
            repository.observeAppConfig().collect { update ->
                if (update is AppConfigRemoteUpdate.Updated) {
                    latestAppConfig = update.config
                    evaluateLatestAppConfig()
                }
            }
        }
        viewModelScope.launch {
            QuotaRuntimeState.status
                .map { if (it.isLoggedIn) it.username.trim() else "" }
                .distinctUntilChanged()
                .collect {
                    evaluateLatestAppConfig()
                }
        }
    }

    private fun evaluateLatestAppConfig() {
        updateExpiryJob?.cancel()
        updateExpiryJob = null
        val config = latestAppConfig ?: return
        val nowMs = System.currentTimeMillis()
        val snap = QuotaRuntimeState.status.value
        val activeUsername = if (snap.isLoggedIn) snap.username else ""

        val result = AppUpdateManager.fromAppConfig(
            config = config,
            installedVersionCode = BuildConfig.VERSION_CODE,
            currentUsername = activeUsername,
            nowMs = nowMs
        )
        if (result is UpdateCheckResult.UpdateAvailable) {
            val info = result.info
            if (info.versionCode != dismissedUpdateVersionCode) {
                uiFlags.update { flags ->
                    when (flags.updateDialogState) {
                        is UpdateDialogState.Hidden,
                        is UpdateDialogState.Available -> {
                            flags.copy(updateDialogState = UpdateDialogState.Available(info))
                        }
                        else -> flags
                    }
                }
            }
            if (config.expiresAt > nowMs) {
                val waitMs = (config.expiresAt - nowMs).coerceAtLeast(1_000L)
                updateExpiryJob = viewModelScope.launch {
                    delay(waitMs)
                    evaluateLatestAppConfig()
                }
            }
        } else {
            uiFlags.update { flags ->
                if (flags.updateDialogState is UpdateDialogState.Available) {
                    flags.copy(updateDialogState = UpdateDialogState.Hidden)
                } else {
                    flags
                }
            }
        }
    }

    fun checkForAppUpdates() {
        viewModelScope.launch {
            when (val result = AppUpdateManager.checkForUpdate()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val info = result.info
                    if (info.versionCode != dismissedUpdateVersionCode) {
                        uiFlags.update { flags ->
                            if (flags.updateDialogState is UpdateDialogState.Hidden) {
                                flags.copy(updateDialogState = UpdateDialogState.Available(info))
                            } else {
                                flags
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
    }

    fun startUpdateDownload() {
        val info = when (val current = uiFlags.value.updateDialogState) {
            is UpdateDialogState.Available -> current.info
            is UpdateDialogState.Error -> current.info
            is UpdateDialogState.InstallerLaunched -> current.info
            else -> return
        }

        activeDownloadJob?.cancel()
        activeDownloadJob = viewModelScope.launch {
            uiFlags.update {
                it.copy(
                    updateDialogState = UpdateDialogState.Downloading(
                        info = info,
                        bytesDownloaded = 0L,
                        totalBytes = -1L,
                        progress = null
                    )
                )
            }

            try {
                val result = AppUpdateManager.downloadApk(appContext, info.apkUrl) { downloaded, total, progress ->
                    uiFlags.update { flags ->
                        if (flags.updateDialogState is UpdateDialogState.Downloading) {
                            flags.copy(
                                updateDialogState = UpdateDialogState.Downloading(
                                    info = info,
                                    bytesDownloaded = downloaded,
                                    totalBytes = total,
                                    progress = progress
                                )
                            )
                        } else {
                            flags
                        }
                    }
                }

                result.onSuccess { apkFile ->
                    when (val validation = AppUpdateManager.inspectDownloadedApk(appContext, apkFile)) {
                        ApkValidationResult.InvalidApk -> {
                            uiFlags.update {
                                it.copy(
                                    updateDialogState = UpdateDialogState.Error(
                                        info = info,
                                        message = "ملف التحديث الذي تم تنزيله تالف أو غير مكتمل. يمكنك إعادة المحاولة أو التنزيل عبر المتصفح."
                                    )
                                )
                            }
                        }

                        is ApkValidationResult.PackageMismatch -> {
                            uiFlags.update {
                                it.copy(
                                    updateDialogState = UpdateDialogState.Error(
                                        info = info,
                                        message = "حزمة ملف التحديث (${validation.actual}) لا تطابق حزمة التطبيق المثبتة (${validation.expected}). يمكنك التنزيل عبر المتصفح أو إغلاق هذه النافذة."
                                    )
                                )
                            }
                        }

                        ApkValidationResult.SignatureMismatch -> {
                            uiFlags.update {
                                it.copy(
                                    updateDialogState = UpdateDialogState.Error(
                                        info = info,
                                        message = "توقيع ملف التحديث يختلف عن توقيع النسخة المثبتة حالياً، ولن يتمكن النظام من التثبيت فوقها مباشرة. يمكنك التنزيل عبر المتصفح أو إغلاق هذه النافذة.",
                                        isSignatureMismatch = true
                                    )
                                )
                            }
                        }

                        ApkValidationResult.Valid -> {
                            launchOrRequestInstallPermission(info, apkFile)
                        }
                    }
                }.onFailure { err ->
                    uiFlags.update {
                        it.copy(
                            updateDialogState = UpdateDialogState.Error(
                                info = info,
                                message = err.message ?: "حدث خطأ أثناء تنزيل التحديث."
                            )
                        )
                    }
                }
            } catch (_: CancellationException) {
                uiFlags.update {
                    it.copy(
                        updateDialogState = UpdateDialogState.Error(
                            info = info,
                            message = "تم إلغاء تنزيل التحديث. يمكنك إعادة المحاولة أو التنزيل عبر المتصفح أو الإغلاق."
                        )
                    )
                }
            } finally {
                activeDownloadJob = null
            }
        }
    }

    fun cancelUpdateDownload() {
        val current = uiFlags.value.updateDialogState
        if (current is UpdateDialogState.Downloading) {
            activeDownloadJob?.cancel()
            activeDownloadJob = null
            uiFlags.update {
                it.copy(
                    updateDialogState = UpdateDialogState.Error(
                        info = current.info,
                        message = "تم إلغاء تنزيل التحديث. يمكنك إعادة المحاولة أو التنزيل عبر المتصفح أو الإغلاق."
                    )
                )
            }
        }
    }

    fun relaunchApkInstaller() {
        val current = uiFlags.value.updateDialogState
        val (info, apkFile) = when (current) {
            is UpdateDialogState.InstallerLaunched -> current.info to current.apkFile
            is UpdateDialogState.NeedsInstallPermission -> current.info to current.apkFile
            else -> return
        }
        if (!apkFile.exists()) {
            startUpdateDownload()
            return
        }
        launchOrRequestInstallPermission(info, apkFile)
    }

    private fun launchOrRequestInstallPermission(
        info: com.example.updater.RemoteVersionInfo,
        apkFile: java.io.File
    ) {
        if (AppUpdateManager.canInstallPackages(appContext)) {
            val launched = AppUpdateManager.launchApkInstaller(appContext, apkFile)
            uiFlags.update {
                it.copy(
                    updateDialogState = if (launched) {
                        UpdateDialogState.InstallerLaunched(info = info, apkFile = apkFile)
                    } else {
                        UpdateDialogState.Error(
                            info = info,
                            message = "تعذر فتح مثبت الحزم لتثبيت التحديث. يمكنك إعادة المحاولة أو التنزيل عبر المتصفح."
                        )
                    }
                )
            }
        } else {
            uiFlags.update {
                it.copy(
                    updateDialogState = UpdateDialogState.NeedsInstallPermission(
                        info = info,
                        apkFile = apkFile
                    )
                )
            }
        }
    }

    fun onResumeUpdatePermissionCheck() {
        when (val state = uiFlags.value.updateDialogState) {
            is UpdateDialogState.NeedsInstallPermission -> {
                if (AppUpdateManager.canInstallPackages(appContext)) {
                    launchOrRequestInstallPermission(state.info, state.apkFile)
                }
            }

            is UpdateDialogState.InstallerLaunched -> {
                uiFlags.update {
                    it.copy(
                        updateDialogState = state.copy(
                            statusMessage = "لم يكتمل تثبيت التحديث (قد يكون تم إلغاء التثبيت أو رفضه بسبب اختلاف التوقيع). يمكنك إعادة المحاولة أو التنزيل عبر المتصفح أو الإغلاق."
                        )
                    )
                }
            }

            else -> Unit
        }
    }

    fun dismissUpdateDialog() {
        val current = uiFlags.value.updateDialogState
        if (!canDismissUpdateState(current)) return

        val versionCode = when (current) {
            is UpdateDialogState.Available -> current.info.versionCode
            is UpdateDialogState.NeedsInstallPermission -> current.info.versionCode
            is UpdateDialogState.InstallerLaunched -> current.info.versionCode
            is UpdateDialogState.Error -> current.info.versionCode
            is UpdateDialogState.Downloading -> current.info.versionCode
            UpdateDialogState.Hidden -> null
        }
        if (versionCode != null) {
            dismissedUpdateVersionCode = versionCode
        }
        uiFlags.update { it.copy(updateDialogState = UpdateDialogState.Hidden) }
    }

    fun login(
        username: String,
        password: String,
        onRequireVpnPermissionCheck: () -> Unit
    ) {
        viewModelScope.launch {
            uiFlags.update { it.copy(isLoggingIn = true, loginError = null) }
            when (val result = repository.authenticateUser(username, password)) {
                is AuthResult.Success -> {
                    val record = result.record
                    preferences.saveLoginSession(record)
                    QuotaRuntimeState.update {
                        it.copy(
                            isLoggedIn = true,
                            username = record.username,
                            quotaLimitMb = record.quotaLimitMb,
                            usedBytes = (record.usedMb * BYTES_PER_MB).roundToLong(),
                            isActive = record.isActive,
                            isSelfPaused = record.isSelfPaused,
                            sessionStartTimestamp = record.sessionStartTimestamp,
                            lastSyncEpochMs = System.currentTimeMillis(),
                            syncStatusMessage = "المزامنة المباشرة نشطة",
                            adminPin = record.adminPin,
                            blockedPackages = record.blockedPackages.toSet(),
                            speedLimitKbps = record.speedLimitKbps,
                            topApps = record.topApps,
                            appQuotas = record.appQuotas,
                            networkMode = record.networkMode,
                            quotaTransfers = record.quotaTransfers,
                            userGifts = emptyList()
                        )
                    }
                    QuotaServiceController.startProtection(appContext)
                    uiFlags.update {
                        it.copy(
                            isLoggingIn = false,
                            loginError = null,
                            giftClaimState = GiftClaimUiState()
                        )
                    }
                    refreshTransferTargets()
                    onRequireVpnPermissionCheck()
                }

                AuthResult.InvalidUsernameFormat -> {
                    uiFlags.update {
                        it.copy(
                            isLoggingIn = false,
                            loginError = "يجب أن يتكون اسم المستخدم من ٢ إلى ٣٢ حرفاً (أحرف إنجليزية أو أرقام أو _ أو -)."
                        )
                    }
                }

                AuthResult.InvalidCredentials -> {
                    uiFlags.update {
                        it.copy(
                            isLoggingIn = false,
                            loginError = "اسم المستخدم أو كلمة المرور غير صحيحة."
                        )
                    }
                }

                AuthResult.NotConfigured -> {
                    uiFlags.update {
                        it.copy(
                            isLoggingIn = false,
                            loginError = "تعذر الاتصال بالخادم حالياً، يرجى التحقق من الإنترنت والمحاولة لاحقاً."
                        )
                    }
                }

                is AuthResult.Error -> {
                    val friendlyMessage = if (
                        result.message.contains("permission denied", ignoreCase = true) ||
                        result.message.contains("permission_denied", ignoreCase = true) ||
                        result.message.contains("401")
                    ) {
                        "انتهت صلاحية قواعد قاعدة البيانات (Firebase Rules) — افتح لوحة Firebase → Realtime Database → Rules وجدّد القواعد ثم اضغط Publish."
                    } else {
                        result.message
                    }
                    uiFlags.update {
                        it.copy(
                            isLoggingIn = false,
                            loginError = friendlyMessage
                        )
                    }
                }
            }
        }
    }

    fun onVpnPermissionOutcome(granted: Boolean) {
        QuotaRuntimeState.refreshCapabilities(appContext)
        val snapshot = QuotaRuntimeState.status.value
        if (snapshot.isLoggedIn) {
            QuotaServiceController.startProtection(appContext)
            if (granted) {
                if (snapshot.shouldBlockTraffic) {
                    QuotaServiceController.activateSinkholeVpn(appContext)
                } else {
                    QuotaServiceController.activateAllowVpn(
                        context = appContext,
                        blockedPackages = snapshot.effectiveBlockedPackages,
                        speedLimitKbps = snapshot.effectiveSpeedLimitKbps
                    )
                }
            }
        }
    }

    fun refreshSystemCapabilities() {
        QuotaRuntimeState.refreshCapabilities(appContext)
    }

    fun syncNow() {
        QuotaServiceController.requestImmediateSync(appContext)
    }

    fun logout() {
        viewModelScope.launch {
            QuotaServiceController.stopAllProtection(appContext)
            repository.signOut()
            preferences.clearSession()
            uiFlags.update {
                it.copy(
                    loginError = null,
                    transferState = TransferUiState(),
                    giftClaimState = GiftClaimUiState()
                )
            }
        }
    }

    fun clearError() {
        uiFlags.update { it.copy(loginError = null) }
    }

    fun selectThemePreset(preset: AppThemePreset) {
        viewModelScope.launch {
            preferences.setThemePreset(preset)
        }
    }

    fun selectQuotaGaugeStyle(style: QuotaGaugeStyle) {
        viewModelScope.launch {
            preferences.setQuotaGaugeStyle(style)
        }
    }

    fun setNetworkMode(mode: NetworkMode) {
        val currentSnapshot = QuotaRuntimeState.status.value
        val username = currentSnapshot.username.trim()
        if (username.isEmpty()) return

        viewModelScope.launch {
            preferences.updateNetworkMode(mode)
            QuotaRuntimeState.update { it.copy(networkMode = mode) }
            val updatedSnapshot = QuotaRuntimeState.status.value
            if (QuotaServiceController.isVpnPermissionGranted(appContext)) {
                if (updatedSnapshot.shouldBlockTraffic) {
                    QuotaServiceController.activateSinkholeVpn(appContext)
                } else {
                    QuotaServiceController.activateAllowVpn(
                        context = appContext,
                        blockedPackages = updatedSnapshot.effectiveBlockedPackages,
                        speedLimitKbps = updatedSnapshot.effectiveSpeedLimitKbps
                    )
                }
            }
            QuotaServiceController.requestImmediateSync(appContext)
            repository.updateNetworkMode(username, mode)
        }
    }

    fun setSelfPaused(paused: Boolean) {
        val currentSnapshot = QuotaRuntimeState.status.value
        val username = currentSnapshot.username.trim()
        if (username.isEmpty()) return

        viewModelScope.launch {
            preferences.updateSelfPaused(paused)
            QuotaRuntimeState.update { it.copy(isSelfPaused = paused) }
            val updated = QuotaRuntimeState.status.value
            if (QuotaServiceController.isVpnPermissionGranted(appContext)) {
                if (updated.shouldBlockTraffic) {
                    QuotaServiceController.activateSinkholeVpn(appContext)
                } else {
                    QuotaServiceController.activateAllowVpn(
                        context = appContext,
                        blockedPackages = updated.effectiveBlockedPackages,
                        speedLimitKbps = updated.effectiveSpeedLimitKbps
                    )
                }
            }
            QuotaServiceController.requestImmediateSync(appContext)
            repository.updateSelfPaused(username, paused)
        }
    }

    fun updateAdminPin(newPin: String) {
        val currentSnapshot = QuotaRuntimeState.status.value
        val username = currentSnapshot.username.trim()
        if (username.isEmpty()) return
        val sanitizedPin = newPin.trim()

        viewModelScope.launch {
            preferences.updateAdminPin(sanitizedPin)
            QuotaRuntimeState.update { it.copy(adminPin = sanitizedPin) }
            QuotaServiceController.requestImmediateSync(appContext)
            repository.updateAdminPin(username, sanitizedPin)
        }
    }

    fun upsertAppQuota(packageName: String, appName: String, quotaMb: Double) {
        val currentSnapshot = QuotaRuntimeState.status.value
        val username = currentSnapshot.username.trim()
        val pkg = packageName.trim()
        val safeQuotaMb = roundMbTo2Decimals(quotaMb)
        if (username.isEmpty() || pkg.isEmpty() || safeQuotaMb <= 0.0) return

        viewModelScope.launch {
            val existingRule = currentSnapshot.appQuotas.firstOrNull { it.packageName == pkg }
            val knownTopUsage = currentSnapshot.topApps.firstOrNull { it.packageName == pkg }?.usedMb ?: 0.0
            val initialUsedMb = roundMbTo2Decimals(maxOf(existingRule?.safeUsedMb ?: 0.0, knownTopUsage))
            val newRule = AppQuotaRule(
                packageName = pkg,
                appName = appName.trim().ifEmpty { pkg },
                quotaMb = safeQuotaMb,
                usedMb = initialUsedMb
            )

            val updatedList = (currentSnapshot.appQuotas.filterNot { it.packageName == pkg } + newRule)
                .sortedBy { it.appName.lowercase() }

            preferences.updateAppQuotas(updatedList)
            QuotaRuntimeState.update { it.copy(appQuotas = updatedList) }

            val afterUpdate = QuotaRuntimeState.status.value
            if (QuotaServiceController.isVpnPermissionGranted(appContext) && !afterUpdate.shouldBlockTraffic) {
                QuotaServiceController.activateAllowVpn(
                    context = appContext,
                    blockedPackages = afterUpdate.effectiveBlockedPackages,
                    speedLimitKbps = afterUpdate.effectiveSpeedLimitKbps
                )
            }
            QuotaServiceController.requestImmediateSync(appContext)
            repository.upsertAppQuota(username, newRule)
        }
    }

    fun deleteAppQuota(packageName: String) {
        val currentSnapshot = QuotaRuntimeState.status.value
        val username = currentSnapshot.username.trim()
        val pkg = packageName.trim()
        if (username.isEmpty() || pkg.isEmpty()) return

        viewModelScope.launch {
            val updatedList = currentSnapshot.appQuotas.filterNot { it.packageName == pkg }
            preferences.updateAppQuotas(updatedList)
            QuotaRuntimeState.update { it.copy(appQuotas = updatedList) }

            val afterUpdate = QuotaRuntimeState.status.value
            if (QuotaServiceController.isVpnPermissionGranted(appContext) && !afterUpdate.shouldBlockTraffic) {
                QuotaServiceController.activateAllowVpn(
                    context = appContext,
                    blockedPackages = afterUpdate.effectiveBlockedPackages,
                    speedLimitKbps = afterUpdate.effectiveSpeedLimitKbps
                )
            }
            QuotaServiceController.requestImmediateSync(appContext)
            repository.deleteAppQuota(username, pkg)
        }
    }

    fun refreshTransferTargets() {
        val currentUsername = QuotaRuntimeState.status.value.username.trim()
        if (currentUsername.isEmpty()) return
        viewModelScope.launch {
            uiFlags.update {
                it.copy(transferState = it.transferState.copy(isLoadingTargets = true))
            }
            val targets = repository.fetchAvailableTransferTargets(currentUsername)
            uiFlags.update {
                it.copy(
                    transferState = it.transferState.copy(
                        isLoadingTargets = false,
                        availableTargets = targets
                    )
                )
            }
        }
    }

    fun clearTransferFeedback() {
        uiFlags.update {
            it.copy(transferState = it.transferState.copy(errorMessage = null, successMessage = null))
        }
    }

    fun transferQuota(targetRawUsername: String, amountRawInput: String) {
        val snapshot = QuotaRuntimeState.status.value
        val sender = snapshot.username.trim()
        val target = targetRawUsername.trim()
        val amountMb = amountRawInput.trim().toLongOrNull() ?: -1L

        if (sender.isEmpty()) return
        if (!repository.isValidUsername(target)) {
            uiFlags.update {
                it.copy(
                    transferState = it.transferState.copy(
                        isTransferring = false,
                        errorMessage = "اختر مستخدماً صحيحاً للمستلم أو أدخل اسم المستخدم (٢-٣٢ حرفاً إنجليزياً أو رقماً).",
                        successMessage = null
                    )
                )
            }
            return
        }
        if (target == sender) {
            uiFlags.update {
                it.copy(
                    transferState = it.transferState.copy(
                        isTransferring = false,
                        errorMessage = "لا يمكنك التحويل لنفس الحساب.",
                        successMessage = null
                    )
                )
            }
            return
        }
        if (amountMb <= 0L) {
            uiFlags.update {
                it.copy(
                    transferState = it.transferState.copy(
                        isTransferring = false,
                        errorMessage = "أدخل كمية صحيحة أكبر من 0 ميجابايت.",
                        successMessage = null
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            uiFlags.update {
                it.copy(
                    transferState = it.transferState.copy(
                        isTransferring = true,
                        errorMessage = null,
                        successMessage = null
                    )
                )
            }
            when (
                val result = repository.transferQuota(
                    senderRawUsername = sender,
                    targetRawUsername = target,
                    amountMb = amountMb,
                    localSenderUsedMb = snapshot.effectiveUsedMb
                )
            ) {
                is TransferQuotaResult.Success -> {
                    preferences.updateAfterTransfer(
                        updatedQuotaLimitMb = result.updatedSenderQuotaLimitMb,
                        newTransferRecord = result.senderTransferRecord
                    )
                    QuotaRuntimeState.update { current ->
                        val updatedHistory = (listOf(result.senderTransferRecord) +
                            current.quotaTransfers.filterNot { it.id == result.senderTransferRecord.id })
                            .sortedByDescending { it.timestamp }
                            .take(30)
                        current.copy(
                            quotaLimitMb = result.updatedSenderQuotaLimitMb,
                            quotaTransfers = updatedHistory
                        )
                    }
                    QuotaServiceController.requestImmediateSync(appContext)
                    uiFlags.update {
                        it.copy(
                            transferState = it.transferState.copy(
                                isTransferring = false,
                                errorMessage = null,
                                successMessage = "تم تحويل ${DataFormatter.formatMb(amountMb)} إلى $target بنجاح."
                            )
                        )
                    }
                }

                TransferQuotaResult.InvalidTargetUsername -> {
                    uiFlags.update {
                        it.copy(
                            transferState = it.transferState.copy(
                                isTransferring = false,
                                errorMessage = "صيغة اسم المستخدم المستلم غير صالحة.",
                                successMessage = null
                            )
                        )
                    }
                }

                TransferQuotaResult.SelfTransferNotAllowed -> {
                    uiFlags.update {
                        it.copy(
                            transferState = it.transferState.copy(
                                isTransferring = false,
                                errorMessage = "لا يمكنك التحويل لنفس الحساب.",
                                successMessage = null
                            )
                        )
                    }
                }

                TransferQuotaResult.InvalidAmount -> {
                    uiFlags.update {
                        it.copy(
                            transferState = it.transferState.copy(
                                isTransferring = false,
                                errorMessage = "يجب أن تكون الكمية أكبر من 0 ميجابايت.",
                                successMessage = null
                            )
                        )
                    }
                }

                TransferQuotaResult.TargetUserNotFound -> {
                    uiFlags.update {
                        it.copy(
                            transferState = it.transferState.copy(
                                isTransferring = false,
                                errorMessage = "المستخدم المستلم غير موجود في قاعدة البيانات.",
                                successMessage = null
                            )
                        )
                    }
                }

                is TransferQuotaResult.InsufficientQuota -> {
                    uiFlags.update {
                        it.copy(
                            transferState = it.transferState.copy(
                                isTransferring = false,
                                errorMessage = "الرصيد المتاح غير كافٍ (المتاح حالياً: ${DataFormatter.formatMb(result.availableMb)}).",
                                successMessage = null
                            )
                        )
                    }
                }

                TransferQuotaResult.NotConfigured -> {
                    uiFlags.update {
                        it.copy(
                            transferState = it.transferState.copy(
                                isTransferring = false,
                                errorMessage = "خدمة المزامنة غير متاحة حالياً.",
                                successMessage = null
                            )
                        )
                    }
                }

                is TransferQuotaResult.Error -> {
                    uiFlags.update {
                        it.copy(
                            transferState = it.transferState.copy(
                                isTransferring = false,
                                errorMessage = result.message,
                                successMessage = null
                            )
                        )
                    }
                }
            }
        }
    }

    fun claimGift(gift: UserGift) {
        val currentSnapshot = QuotaRuntimeState.status.value
        val username = currentSnapshot.username.trim()
        if (username.isEmpty() || uiFlags.value.giftClaimState.isClaiming) return

        val now = System.currentTimeMillis()
        if (!gift.isClaimable(now)) {
            expireStaleGiftsLocally()
            uiFlags.update {
                it.copy(
                    giftClaimState = it.giftClaimState.copy(
                        isClaiming = false,
                        errorMessage = "انتهت مهلة استلام هذه الهدية ولم تعد متاحة."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            uiFlags.update {
                it.copy(
                    giftClaimState = it.giftClaimState.copy(
                        isClaiming = true,
                        errorMessage = null
                    )
                )
            }

            repository.claimUserGift(username, gift)
                .onSuccess { claimedGift ->
                    val currentGifts = QuotaRuntimeState.status.value.userGifts
                    val updatedList = (listOf(claimedGift) + currentGifts.filterNot { it.giftId == claimedGift.giftId })
                        .let { GiftQuotaEngine.evaluateExpirations(it, System.currentTimeMillis()).gifts }
                        .sortedWith(
                            compareBy<UserGift>(
                                {
                                    when {
                                        it.isClaimable(System.currentTimeMillis()) -> 0
                                        it.isActiveQuota(System.currentTimeMillis()) -> 1
                                        else -> 2
                                    }
                                },
                                { if (it.status == GiftStatus.CLAIMED) it.quotaExpiresAt else Long.MAX_VALUE },
                                { -it.createdAt }
                            )
                        )
                    preferences.updateUserGifts(updatedList)
                    QuotaRuntimeState.update { it.copy(userGifts = updatedList) }

                    val afterSnapshot = QuotaRuntimeState.status.value
                    if (QuotaServiceController.isVpnPermissionGranted(appContext)) {
                        if (afterSnapshot.shouldBlockTraffic) {
                            QuotaServiceController.activateSinkholeVpn(appContext)
                        } else {
                            QuotaServiceController.activateAllowVpn(
                                context = appContext,
                                blockedPackages = afterSnapshot.effectiveBlockedPackages,
                                speedLimitKbps = afterSnapshot.effectiveSpeedLimitKbps
                            )
                        }
                    }
                    QuotaServiceController.requestImmediateSync(appContext)
                    uiFlags.update {
                        it.copy(
                            giftClaimState = GiftClaimUiState(
                                isClaiming = false,
                                revealedGift = claimedGift,
                                errorMessage = null
                            )
                        )
                    }
                }
                .onFailure { error ->
                    expireStaleGiftsLocally()
                    uiFlags.update {
                        it.copy(
                            giftClaimState = it.giftClaimState.copy(
                                isClaiming = false,
                                errorMessage = error.localizedMessage ?: "تعذر استلام الهدية الآن."
                            )
                        )
                    }
                }
        }
    }

    fun expireStaleGiftsLocally() {
        val currentSnapshot = QuotaRuntimeState.status.value
        val username = currentSnapshot.username.trim()
        if (username.isEmpty() || currentSnapshot.userGifts.isEmpty()) return

        val now = System.currentTimeMillis()
        val evaluation = GiftQuotaEngine.evaluateExpirations(currentSnapshot.userGifts, now)
        if (evaluation.newlyExpiredGifts.isEmpty()) return

        viewModelScope.launch {
            preferences.updateUserGifts(evaluation.gifts)
            QuotaRuntimeState.update { it.copy(userGifts = evaluation.gifts) }
            val afterSnapshot = QuotaRuntimeState.status.value
            if (QuotaServiceController.isVpnPermissionGranted(appContext)) {
                if (afterSnapshot.shouldBlockTraffic) {
                    QuotaServiceController.activateSinkholeVpn(appContext)
                } else {
                    QuotaServiceController.activateAllowVpn(
                        context = appContext,
                        blockedPackages = afterSnapshot.effectiveBlockedPackages,
                        speedLimitKbps = afterSnapshot.effectiveSpeedLimitKbps
                    )
                }
            }
            repository.syncUserGiftStates(username, evaluation.newlyExpiredGifts)
            QuotaServiceController.requestImmediateSync(appContext)
        }
    }

    fun dismissClaimedGiftReveal() {
        uiFlags.update {
            it.copy(giftClaimState = it.giftClaimState.copy(revealedGift = null))
        }
    }

    fun clearGiftError() {
        uiFlags.update {
            it.copy(giftClaimState = it.giftClaimState.copy(errorMessage = null))
        }
    }
}
