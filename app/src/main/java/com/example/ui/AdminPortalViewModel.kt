package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminAppConfig
import com.example.data.AdminFirebaseRepository
import com.example.data.AdminGiftItem
import com.example.data.AdminUserItem
import com.example.data.NetworkMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminPortalUiState(
    val isAuthenticated: Boolean = false,
    val adminEmail: String = "",
    val isSignupMode: Boolean = false,
    val isAuthBusy: Boolean = false,
    val authError: String? = null,
    val isLoading: Boolean = false,
    val isActionBusy: Boolean = false,
    val feedbackMessage: String? = null,
    val feedbackIsError: Boolean = false,
    val users: List<AdminUserItem> = emptyList(),
    val gifts: List<AdminGiftItem> = emptyList(),
    val appConfig: AdminAppConfig = AdminAppConfig()
)

class AdminPortalViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AdminFirebaseRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(
        AdminPortalUiState(
            isAuthenticated = repository.isAdminSignedIn(),
            adminEmail = repository.currentAdminEmail()
        )
    )
    val uiState: StateFlow<AdminPortalUiState> = _uiState.asStateFlow()

    init {
        if (_uiState.value.isAuthenticated) {
            refreshOverview()
        }
    }

    fun toggleAuthMode() {
        _uiState.update {
            it.copy(isSignupMode = !it.isSignupMode, authError = null)
        }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null, feedbackIsError = false) }
    }

    fun submitAuth(email: String, password: String) {
        if (_uiState.value.isAuthBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthBusy = true, authError = null) }
            val result = if (_uiState.value.isSignupMode) {
                repository.signUpAdmin(email, password)
            } else {
                repository.signInAdmin(email, password)
            }
            result.fold(
                onSuccess = { signedInEmail ->
                    _uiState.update {
                        it.copy(
                            isAuthenticated = true,
                            adminEmail = signedInEmail,
                            isAuthBusy = false,
                            authError = null
                        )
                    }
                    refreshOverview()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isAuthBusy = false,
                            authError = err.message ?: "تعذر تسجيل دخول الإدارة."
                        )
                    }
                }
            )
        }
    }

    fun logoutAdmin() {
        repository.signOutAdmin()
        _uiState.update {
            AdminPortalUiState(isAuthenticated = false)
        }
    }

    fun refreshOverview() {
        if (!_uiState.value.isAuthenticated) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            repository.fetchOverview().fold(
                onSuccess = { data ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            users = data.users,
                            gifts = data.gifts,
                            appConfig = data.appConfig
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            feedbackMessage = err.message ?: "تعذر تحميل بيانات الإدارة.",
                            feedbackIsError = true
                        )
                    }
                }
            )
        }
    }

    fun createUser(
        username: String,
        password: String,
        quotaGb: Double,
        speedLimitKbps: Long,
        networkMode: NetworkMode,
        adminPin: String,
        onDone: () -> Unit
    ) {
        runAction(
            successMsg = "تمت إضافة المستخدم ${username.trim()} بنجاح",
            onSuccess = onDone
        ) {
            repository.createUser(
                rawUsername = username,
                password = password,
                quotaGb = quotaGb,
                speedLimitKbps = speedLimitKbps,
                networkMode = networkMode,
                adminPin = adminPin,
                existingUsernames = _uiState.value.users.map { it.username }.toSet()
            )
        }
    }

    fun updateUser(
        username: String,
        password: String,
        quotaLimitMb: Long,
        speedLimitKbps: Long,
        networkMode: NetworkMode,
        adminPin: String,
        selfPaused: Boolean,
        isActive: Boolean,
        onDone: () -> Unit
    ) {
        runAction(
            successMsg = "تم تحديث بيانات $username بنجاح",
            onSuccess = onDone
        ) {
            repository.updateUser(
                username = username,
                password = password,
                quotaLimitMb = quotaLimitMb,
                speedLimitKbps = speedLimitKbps,
                networkMode = networkMode,
                adminPin = adminPin,
                selfPaused = selfPaused,
                isActive = isActive
            )
        }
    }

    fun toggleUserActive(user: AdminUserItem) {
        val next = !user.isActive
        runAction(
            successMsg = if (next) "تم تفعيل حساب ${user.username}" else "تم إيقاف حساب ${user.username}"
        ) {
            repository.setUserActive(user.username, next)
        }
    }

    fun resetUserUsage(user: AdminUserItem) {
        runAction(successMsg = "تم تصفير استهلاك ${user.username}") {
            repository.resetUserUsage(user.username)
        }
    }

    fun deleteUser(username: String, onDone: () -> Unit) {
        runAction(
            successMsg = "تم حذف المستخدم $username",
            onSuccess = onDone
        ) {
            repository.deleteUser(username)
        }
    }

    fun sendGift(
        targetType: String,
        targetUser: String,
        title: String,
        occasionMessage: String,
        quotaMb: Double,
        claimMinutes: Long,
        usageHours: Double,
        onDone: () -> Unit
    ) {
        runAction(
            successMsg = "تم إرسال الهدية بنجاح",
            onSuccess = onDone
        ) {
            repository.sendGift(
                targetType = targetType,
                targetUser = targetUser,
                title = title,
                occasionMessage = occasionMessage,
                quotaMb = quotaMb,
                claimMinutes = claimMinutes,
                usageHours = usageHours,
                allUsernames = _uiState.value.users.map { it.username }
            )
        }
    }

    fun deleteGift(gift: AdminGiftItem) {
        runAction(successMsg = "تم حذف الهدية") {
            repository.deleteGift(gift)
        }
    }

    fun saveAppConfig(config: AdminAppConfig) {
        runAction(successMsg = "تم نشر إعدادات التحديث بنجاح") {
            repository.saveAppConfig(config)
        }
    }

    private fun runAction(
        successMsg: String,
        onSuccess: (() -> Unit)? = null,
        block: suspend () -> Result<Unit>
    ) {
        if (_uiState.value.isActionBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true, feedbackMessage = null) }
            block().fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isActionBusy = false,
                            feedbackMessage = successMsg,
                            feedbackIsError = false
                        )
                    }
                    onSuccess?.invoke()
                    refreshOverview()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isActionBusy = false,
                            feedbackMessage = err.message ?: "حدث خطأ أثناء تنفيذ العملية.",
                            feedbackIsError = true
                        )
                    }
                }
            )
        }
    }
}
