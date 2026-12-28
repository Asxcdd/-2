package com.example.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToLong

data class AdminUserItem(
    val username: String,
    val password: String,
    val quotaLimitMb: Long,
    val usedMb: Double,
    val isActive: Boolean,
    val selfPaused: Boolean,
    val speedLimitKbps: Long,
    val networkMode: NetworkMode,
    val adminPin: String,
    val blockedPackages: List<String>,
    val sessionStartTimestamp: Long
) {
    val remainingMb: Double
        get() = (quotaLimitMb.toDouble() - usedMb).coerceAtLeast(0.0)

    val isExhausted: Boolean
        get() = quotaLimitMb > 0L && usedMb >= quotaLimitMb.toDouble()
}

data class AdminGiftItem(
    val id: String,
    val title: String,
    val occasionMessage: String,
    val quotaMb: Double,
    val targetType: String,
    val targetUser: String,
    val claimDurationMinutes: Long,
    val usageDurationHours: Double,
    val createdAt: Long,
    val claimExpiresAt: Long,
    val recipientUsernames: List<String>
) {
    val isClaimWindowExpired: Boolean
        get() = claimExpiresAt > 0L && System.currentTimeMillis() > claimExpiresAt
}

data class AdminAppConfig(
    val latestVersionCode: Int = 1,
    val latestVersionName: String = "",
    val apkUrl: String = "",
    val apkSizeMb: Double = 0.0,
    val forceUpdate: Boolean = false,
    val updateNotes: String = "",
    val targetType: String = "all",
    val targetUser: String = "",
    val expiresAt: Long = 0L,
    val hideAfterHours: Double = 0.0
)

data class AdminOverviewData(
    val users: List<AdminUserItem>,
    val gifts: List<AdminGiftItem>,
    val appConfig: AdminAppConfig
)

class AdminFirebaseRepository(private val context: Context) {

    companion object {
        private const val ADMIN_APP_NAME = "gigatak_admin_portal"
        private val USERNAME_REGEX = Regex("^[a-zA-Z0-9_-]{2,32}$")
    }

    fun isValidUsername(username: String): Boolean = USERNAME_REGEX.matches(username.trim())

    private fun getOrInitAdminApp(): FirebaseApp? {
        return try {
            val apps = FirebaseApp.getApps(context)
            apps.firstOrNull { it.name == ADMIN_APP_NAME }?.let { return it }
            val defaultApp = apps.firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
                ?: FirebaseApp.getInstance()
            FirebaseApp.initializeApp(
                context.applicationContext,
                defaultApp.options,
                ADMIN_APP_NAME
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun adminAuth(): FirebaseAuth? = getOrInitAdminApp()?.let { FirebaseAuth.getInstance(it) }

    private fun adminDb(): FirebaseDatabase? = getOrInitAdminApp()?.let {
        FirebaseDatabase.getInstance(it, FirebaseQuotaRepository.FIREBASE_DATABASE_URL)
    }

    fun isAdminSignedIn(): Boolean = try {
        adminAuth()?.currentUser != null
    } catch (_: Exception) {
        false
    }

    fun currentAdminEmail(): String = try {
        adminAuth()?.currentUser?.email.orEmpty()
    } catch (_: Exception) {
        ""
    }

    fun signOutAdmin() {
        try {
            adminAuth()?.signOut()
        } catch (_: Exception) {
        }
    }

    suspend fun signInAdmin(email: String, password: String): Result<String> {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty() || password.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال البريد الإلكتروني وكلمة المرور."))
        }
        val auth = adminAuth()
            ?: return Result.failure(IllegalStateException("تعذر تهيئة خدمة المصادقة."))
        return suspendCancellableCoroutine { cont ->
            auth.signInWithEmailAndPassword(cleanEmail, password)
                .addOnSuccessListener { result ->
                    if (cont.isActive) {
                        cont.resume(Result.success(result.user?.email ?: cleanEmail))
                    }
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) {
                        cont.resume(Result.failure(Exception(mapAdminAuthError(err))))
                    }
                }
        }
    }

    suspend fun signUpAdmin(email: String, password: String): Result<String> {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty() || password.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال البريد الإلكتروني وكلمة المرور."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("كلمة المرور يجب أن تكون 6 أحرف على الأقل."))
        }
        val auth = adminAuth()
            ?: return Result.failure(IllegalStateException("تعذر تهيئة خدمة المصادقة."))
        return suspendCancellableCoroutine { cont ->
            auth.createUserWithEmailAndPassword(cleanEmail, password)
                .addOnSuccessListener { result ->
                    if (cont.isActive) {
                        cont.resume(Result.success(result.user?.email ?: cleanEmail))
                    }
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) {
                        cont.resume(Result.failure(Exception(mapAdminAuthError(err))))
                    }
                }
        }
    }

    suspend fun fetchOverview(): Result<AdminOverviewData> {
        val db = adminDb()
            ?: return Result.failure(IllegalStateException("تعذر الاتصال بقاعدة البيانات."))
        val rootRef = db.reference

        val usersSnap = rootRef.child("users").awaitGet()
            .getOrElse { return Result.failure(Exception(mapDbError(it))) }
        val giftsSnap = rootRef.child("gifts").awaitGet().getOrNull()
        val userGiftsSnap = rootRef.child("user_gifts").awaitGet().getOrNull()
        val configSnap = rootRef.child("app_config").awaitGet().getOrNull()

        val users = mutableListOf<AdminUserItem>()
        for (child in usersSnap.children) {
            val username = child.key?.trim().orEmpty()
            if (!isValidUsername(username)) continue
            users.add(parseAdminUser(username, child))
        }
        users.sortBy { it.username.lowercase(Locale.ROOT) }

        val recipientsByGift = mutableMapOf<String, MutableSet<String>>()
        if (userGiftsSnap != null) {
            for (userNode in userGiftsSnap.children) {
                val uname = userNode.key ?: continue
                for (giftNode in userNode.children) {
                    val gid = giftNode.key ?: continue
                    recipientsByGift.getOrPut(gid) { linkedSetOf() }.add(uname)
                }
            }
        }

        val gifts = mutableListOf<AdminGiftItem>()
        if (giftsSnap != null) {
            for (child in giftsSnap.children) {
                val id = child.key?.trim().orEmpty()
                if (id.isEmpty()) continue
                val targetType = child.child("target_type").asText("all")
                val targetUser = child.child("target_user").asText("")
                val recipients = recipientsByGift[id]?.toList().orEmpty()
                gifts.add(
                    AdminGiftItem(
                        id = id,
                        title = child.child("title").asText("هدية جيجاتك"),
                        occasionMessage = child.child("occasion_message").asText(""),
                        quotaMb = child.child("quota_mb").asDouble(0.0),
                        targetType = if (targetType == "user") "user" else "all",
                        targetUser = targetUser,
                        claimDurationMinutes = child.child("claim_duration_minutes").asLong(0L),
                        usageDurationHours = child.child("usage_duration_hours").asDouble(0.0),
                        createdAt = child.child("created_at").asLong(0L),
                        claimExpiresAt = child.child("claim_expires_at").asLong(0L),
                        recipientUsernames = recipients
                    )
                )
            }
        }
        gifts.sortByDescending { it.createdAt }

        val appConfig = if (configSnap != null && configSnap.exists()) {
            val rawTargetType = configSnap.child("target_type").asText("all").trim().lowercase(Locale.ROOT)
            AdminAppConfig(
                latestVersionCode = configSnap.child("latest_version_code").asLong(1L).toInt().coerceAtLeast(1),
                latestVersionName = configSnap.child("latest_version_name").asText(""),
                apkUrl = configSnap.child("apk_url").asText(""),
                apkSizeMb = configSnap.child("apk_size_mb").asDouble(0.0),
                forceUpdate = configSnap.child("force_update").asBool(false),
                updateNotes = configSnap.child("update_notes").asText(""),
                targetType = if (rawTargetType == "user") "user" else "all",
                targetUser = configSnap.child("target_user").asText("").trim(),
                expiresAt = configSnap.child("expires_at").asLong(0L).coerceAtLeast(0L),
                hideAfterHours = configSnap.child("hide_after_hours").asDouble(0.0).coerceAtLeast(0.0)
            )
        } else {
            AdminAppConfig()
        }

        return Result.success(
            AdminOverviewData(
                users = users,
                gifts = gifts,
                appConfig = appConfig
            )
        )
    }

    suspend fun createUser(
        rawUsername: String,
        password: String,
        quotaGb: Double,
        speedLimitKbps: Long,
        networkMode: NetworkMode,
        adminPin: String,
        existingUsernames: Set<String>
    ): Result<Unit> {
        val username = rawUsername.trim()
        if (!isValidUsername(username)) {
            return Result.failure(
                IllegalArgumentException("اسم المستخدم غير صالح (٢-٣٢ حرفاً إنجليزياً أو أرقاماً أو _ أو -).")
            )
        }
        if (existingUsernames.contains(username)) {
            return Result.failure(IllegalArgumentException("اسم المستخدم موجود بالفعل."))
        }
        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال كلمة المرور."))
        }
        if (quotaGb <= 0.0) {
            return Result.failure(IllegalArgumentException("حجم الباقة يجب أن يكون أكبر من 0."))
        }
        val db = adminDb()
            ?: return Result.failure(IllegalStateException("تعذر الاتصال بقاعدة البيانات."))
        val quotaLimitMb = (quotaGb * 1024.0).roundToLong().coerceAtLeast(1L)
        val payload = mapOf<String, Any>(
            "password" to password,
            "quota_limit_mb" to quotaLimitMb,
            "used_mb" to 0,
            "is_active" to true,
            "self_paused" to false,
            "session_start_timestamp" to System.currentTimeMillis(),
            "speed_limit_kbps" to speedLimitKbps.coerceAtLeast(0L),
            "network_mode" to networkMode.id,
            "admin_pin" to adminPin.trim(),
            "blocked_packages" to emptyList<String>()
        )
        return db.reference.child("users").child(username).awaitSetValue(payload)
            .recoverCatching { throw Exception(mapDbError(it)) }
    }

    suspend fun updateUser(
        username: String,
        password: String,
        quotaLimitMb: Long,
        speedLimitKbps: Long,
        networkMode: NetworkMode,
        adminPin: String,
        selfPaused: Boolean,
        isActive: Boolean
    ): Result<Unit> {
        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("كلمة المرور لا يمكن أن تكون فارغة."))
        }
        if (quotaLimitMb < 0L) {
            return Result.failure(IllegalArgumentException("حجم الباقة يجب أن يكون 0 أو أكثر."))
        }
        val db = adminDb()
            ?: return Result.failure(IllegalStateException("تعذر الاتصال بقاعدة البيانات."))
        val patch = mapOf<String, Any>(
            "password" to password,
            "quota_limit_mb" to quotaLimitMb,
            "speed_limit_kbps" to speedLimitKbps.coerceAtLeast(0L),
            "network_mode" to networkMode.id,
            "admin_pin" to adminPin.trim(),
            "self_paused" to selfPaused,
            "is_active" to isActive
        )
        return db.reference.child("users").child(username).awaitUpdateChildren(patch)
            .recoverCatching { throw Exception(mapDbError(it)) }
    }

    suspend fun setUserActive(username: String, active: Boolean): Result<Unit> {
        val db = adminDb()
            ?: return Result.failure(IllegalStateException("تعذر الاتصال بقاعدة البيانات."))
        return db.reference.child("users").child(username)
            .awaitUpdateChildren(mapOf("is_active" to active))
            .recoverCatching { throw Exception(mapDbError(it)) }
    }

    suspend fun resetUserUsage(username: String): Result<Unit> {
        val db = adminDb()
            ?: return Result.failure(IllegalStateException("تعذر الاتصال بقاعدة البيانات."))
        val patch = mapOf<String, Any>(
            "used_mb" to 0,
            "session_start_timestamp" to System.currentTimeMillis()
        )
        return db.reference.child("users").child(username).awaitUpdateChildren(patch)
            .recoverCatching { throw Exception(mapDbError(it)) }
    }

    suspend fun deleteUser(username: String): Result<Unit> {
        val db = adminDb()
            ?: return Result.failure(IllegalStateException("تعذر الاتصال بقاعدة البيانات."))
        return db.reference.child("users").child(username).awaitRemoveValue()
            .recoverCatching { throw Exception(mapDbError(it)) }
    }

    suspend fun sendGift(
        targetType: String,
        targetUser: String,
        title: String,
        occasionMessage: String,
        quotaMb: Double,
        claimMinutes: Long,
        usageHours: Double,
        allUsernames: List<String>
    ): Result<Unit> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال عنوان الهدية."))
        }
        if (quotaMb <= 0.0) {
            return Result.failure(IllegalArgumentException("رصيد الهدية يجب أن يكون أكبر من 0 MB."))
        }
        if (claimMinutes < 1L) {
            return Result.failure(IllegalArgumentException("مهلة الاستلام يجب أن تكون دقيقة واحدة على الأقل."))
        }
        if (usageHours <= 0.0) {
            return Result.failure(IllegalArgumentException("مدة صلاحية الاستخدام يجب أن تكون أكبر من 0 ساعة."))
        }
        val normalizedTarget = if (targetType == "user") "user" else "all"
        val cleanTargetUser = if (normalizedTarget == "user") targetUser.trim() else ""
        val recipients = if (normalizedTarget == "all") {
            allUsernames.filter { isValidUsername(it) }
        } else {
            listOf(cleanTargetUser).filter { isValidUsername(it) }
        }
        if (recipients.isEmpty()) {
            return Result.failure(IllegalArgumentException("لا يوجد مستخدمون مستهدفون لإرسال الهدية."))
        }
        val db = adminDb()
            ?: return Result.failure(IllegalStateException("تعذر الاتصال بقاعدة البيانات."))

        val now = System.currentTimeMillis()
        val claimExpiresAt = now + claimMinutes * 60_000L
        val giftId = "gift_${now}_${(1000..9999).random()}"
        val roundedQuota = (quotaMb * 100.0).roundToLong() / 100.0
        val roundedUsageHours = (usageHours * 100.0).roundToLong() / 100.0

        val patch = mutableMapOf<String, Any?>()
        patch["gifts/$giftId"] = mapOf<String, Any>(
            "id" to giftId,
            "title" to cleanTitle,
            "occasion_message" to occasionMessage.trim(),
            "quota_mb" to roundedQuota,
            "target_type" to normalizedTarget,
            "target_user" to cleanTargetUser,
            "claim_duration_minutes" to claimMinutes,
            "usage_duration_hours" to roundedUsageHours,
            "created_at" to now,
            "claim_expires_at" to claimExpiresAt
        )
        recipients.forEach { uname ->
            patch["user_gifts/$uname/$giftId"] = mapOf<String, Any>(
                "gift_id" to giftId,
                "title" to cleanTitle,
                "occasion_message" to occasionMessage.trim(),
                "quota_mb" to roundedQuota,
                "claim_duration_minutes" to claimMinutes,
                "usage_duration_hours" to roundedUsageHours,
                "created_at" to now,
                "claim_expires_at" to claimExpiresAt,
                "claimed_at" to 0L,
                "quota_expires_at" to 0L,
                "remaining_mb" to 0.0,
                "status" to "unclaimed"
            )
        }
        return db.reference.awaitUpdateChildrenNullable(patch)
            .recoverCatching { throw Exception(mapDbError(it)) }
    }

    suspend fun deleteGift(gift: AdminGiftItem): Result<Unit> {
        val db = adminDb()
            ?: return Result.failure(IllegalStateException("تعذر الاتصال بقاعدة البيانات."))
        val patch = mutableMapOf<String, Any?>()
        patch["gifts/${gift.id}"] = null
        gift.recipientUsernames.forEach { uname ->
            if (isValidUsername(uname)) {
                patch["user_gifts/$uname/${gift.id}"] = null
            }
        }
        return db.reference.awaitUpdateChildrenNullable(patch)
            .recoverCatching { throw Exception(mapDbError(it)) }
    }

    suspend fun saveAppConfig(config: AdminAppConfig): Result<Unit> {
        if (config.latestVersionCode < 1) {
            return Result.failure(IllegalArgumentException("رقم الإصدار يجب أن يكون أكبر من 0."))
        }
        if (config.latestVersionName.isBlank()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال اسم الإصدار."))
        }
        if (!config.apkUrl.trim().startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("رابط ملف APK يجب أن يبدأ بـ https://"))
        }
        val normalizedTargetType = if (config.targetType.equals("user", ignoreCase = true)) "user" else "all"
        val cleanTargetUser = if (normalizedTargetType == "user") config.targetUser.trim() else ""
        if (normalizedTargetType == "user" && cleanTargetUser.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى اختيار المستخدم المستهدف بالتحديث."))
        }
        val db = adminDb()
            ?: return Result.failure(IllegalStateException("تعذر الاتصال بقاعدة البيانات."))
        val roundedSize = (config.apkSizeMb.coerceAtLeast(0.0) * 100.0).roundToLong() / 100.0
        val roundedHours = (config.hideAfterHours.coerceAtLeast(0.0) * 100.0).roundToLong() / 100.0
        val payload = mapOf<String, Any>(
            "latest_version_code" to config.latestVersionCode,
            "latest_version_name" to config.latestVersionName.trim(),
            "apk_url" to config.apkUrl.trim(),
            "apk_size_mb" to roundedSize,
            "force_update" to config.forceUpdate,
            "update_notes" to config.updateNotes.trim(),
            "target_type" to normalizedTargetType,
            "target_user" to cleanTargetUser,
            "expires_at" to config.expiresAt.coerceAtLeast(0L),
            "hide_after_hours" to roundedHours
        )
        return db.reference.child("app_config").awaitSetValue(payload)
            .recoverCatching { throw Exception(mapDbError(it)) }
    }

    private fun parseAdminUser(username: String, snap: DataSnapshot): AdminUserItem {
        val blocked = snap.child("blocked_packages").children
            .mapNotNull { it.getValue(String::class.java)?.trim() }
            .filter { it.isNotEmpty() }
        return AdminUserItem(
            username = username,
            password = snap.child("password").asText(""),
            quotaLimitMb = snap.child("quota_limit_mb").asLong(0L),
            usedMb = snap.child("used_mb").asDouble(0.0),
            isActive = snap.child("is_active").asBool(true),
            selfPaused = snap.child("self_paused").asBool(false),
            speedLimitKbps = snap.child("speed_limit_kbps").asLong(0L),
            networkMode = NetworkMode.fromId(snap.child("network_mode").asText("all")),
            adminPin = snap.child("admin_pin").asText(""),
            blockedPackages = blocked,
            sessionStartTimestamp = snap.child("session_start_timestamp").asLong(0L)
        )
    }

    private fun mapAdminAuthError(error: Throwable?): String {
        val code = (error as? FirebaseAuthException)?.errorCode
        val raw = error?.localizedMessage.orEmpty()
        return when {
            error is FirebaseAuthUserCollisionException || code == "ERROR_EMAIL_ALREADY_IN_USE" ->
                "هذا البريد الإلكتروني مسجّل بالفعل. بدّل إلى تسجيل الدخول."
            code == "ERROR_WEAK_PASSWORD" ->
                "كلمة المرور يجب أن تكون 6 أحرف على الأقل."
            code == "ERROR_INVALID_EMAIL" ->
                "صيغة البريد الإلكتروني غير صحيحة."
            error is FirebaseAuthInvalidUserException ||
                error is FirebaseAuthInvalidCredentialsException ||
                code == "ERROR_INVALID_CREDENTIAL" ||
                code == "ERROR_USER_NOT_FOUND" ||
                code == "ERROR_WRONG_PASSWORD" ||
                raw.contains("INVALID_LOGIN_CREDENTIALS", ignoreCase = true) ||
                raw.contains("credential is incorrect", ignoreCase = true) ->
                "البريد الإلكتروني أو كلمة المرور غير صحيحة."
            code == "ERROR_TOO_MANY_REQUESTS" ->
                "تم إجراء محاولات كثيرة، يرجى الانتظار قليلاً والمحاولة مرة أخرى."
            code == "ERROR_NETWORK_REQUEST_FAILED" ->
                "تعذر الاتصال بالخادم، يرجى التحقق من اتصال الإنترنت."
            else -> raw.ifBlank { "تعذر إتمام تسجيل دخول الإدارة." }
        }
    }

    private fun mapDbError(error: Throwable?): String {
        val raw = error?.localizedMessage.orEmpty()
        return when {
            raw.contains("permission denied", ignoreCase = true) ||
                raw.contains("permission_denied", ignoreCase = true) ||
                raw.contains("401") ->
                "تم رفض صلاحية الوصول لقاعدة البيانات. تأكد من قواعد Firebase Auth."
            else -> raw.ifBlank { "تعذر الاتصال بقاعدة بيانات Firebase." }
        }
    }
}

private suspend fun com.google.firebase.database.DatabaseReference.awaitGet(): Result<DataSnapshot> =
    suspendCancellableCoroutine { cont ->
        get()
            .addOnSuccessListener { if (cont.isActive) cont.resume(Result.success(it)) }
            .addOnFailureListener { if (cont.isActive) cont.resume(Result.failure(it)) }
    }

private suspend fun com.google.firebase.database.DatabaseReference.awaitSetValue(value: Any?): Result<Unit> =
    suspendCancellableCoroutine { cont ->
        setValue(value)
            .addOnSuccessListener { if (cont.isActive) cont.resume(Result.success(Unit)) }
            .addOnFailureListener { if (cont.isActive) cont.resume(Result.failure(it)) }
    }

private suspend fun com.google.firebase.database.DatabaseReference.awaitUpdateChildren(
    values: Map<String, Any>
): Result<Unit> = suspendCancellableCoroutine { cont ->
    updateChildren(values)
        .addOnSuccessListener { if (cont.isActive) cont.resume(Result.success(Unit)) }
        .addOnFailureListener { if (cont.isActive) cont.resume(Result.failure(it)) }
}

private suspend fun com.google.firebase.database.DatabaseReference.awaitUpdateChildrenNullable(
    values: Map<String, Any?>
): Result<Unit> = suspendCancellableCoroutine { cont ->
    updateChildren(values)
        .addOnSuccessListener { if (cont.isActive) cont.resume(Result.success(Unit)) }
        .addOnFailureListener { if (cont.isActive) cont.resume(Result.failure(it)) }
}

private suspend fun com.google.firebase.database.DatabaseReference.awaitRemoveValue(): Result<Unit> =
    suspendCancellableCoroutine { cont ->
        removeValue()
            .addOnSuccessListener { if (cont.isActive) cont.resume(Result.success(Unit)) }
            .addOnFailureListener { if (cont.isActive) cont.resume(Result.failure(it)) }
    }

private fun DataSnapshot.asText(default: String): String {
    val v = value ?: return default
    return v.toString()
}

private fun DataSnapshot.asLong(default: Long): Long {
    val v = value ?: return default
    return when (v) {
        is Long -> v
        is Int -> v.toLong()
        is Double -> v.toLong()
        is Float -> v.toLong()
        is Number -> v.toLong()
        is String -> v.trim().toLongOrNull() ?: v.trim().toDoubleOrNull()?.toLong() ?: default
        else -> default
    }
}

private fun DataSnapshot.asDouble(default: Double): Double {
    val v = value ?: return default
    return when (v) {
        is Double -> v
        is Float -> v.toDouble()
        is Long -> v.toDouble()
        is Int -> v.toDouble()
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull() ?: default
        else -> default
    }
}

private fun DataSnapshot.asBool(default: Boolean): Boolean {
    val v = value ?: return default
    return when (v) {
        is Boolean -> v
        is Number -> v.toInt() != 0
        is String -> v.equals("true", ignoreCase = true) || v == "1"
        else -> default
    }
}
