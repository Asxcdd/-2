package com.example.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.resume

sealed interface AuthResult {
    data class Success(val record: UserQuotaRecord) : AuthResult
    data object InvalidCredentials : AuthResult
    data object InvalidUsernameFormat : AuthResult
    data object NotConfigured : AuthResult
    data class Error(val message: String) : AuthResult
}

sealed interface QuotaRemoteUpdate {
    data class Updated(val record: UserQuotaRecord) : QuotaRemoteUpdate
    data object UserRemoved : QuotaRemoteUpdate
    data object NotConfigured : QuotaRemoteUpdate
    data class Error(val message: String) : QuotaRemoteUpdate
}

sealed interface AppConfigRemoteUpdate {
    data class Updated(val config: AppUpdateConfig) : AppConfigRemoteUpdate
    data object NotAvailable : AppConfigRemoteUpdate
}

sealed interface TransferQuotaResult {
    data class Success(
        val updatedSenderQuotaLimitMb: Long,
        val senderTransferRecord: QuotaTransferRecord
    ) : TransferQuotaResult

    data object InvalidAmount : TransferQuotaResult
    data object InvalidTargetUsername : TransferQuotaResult
    data object SelfTransferNotAllowed : TransferQuotaResult
    data object TargetUserNotFound : TransferQuotaResult
    data class InsufficientQuota(val availableMb: Long) : TransferQuotaResult
    data object NotConfigured : TransferQuotaResult
    data class Error(val message: String) : TransferQuotaResult
}

class FirebaseQuotaRepository(private val context: Context) {

    companion object {
        const val FIREBASE_DATABASE_URL =
            "https://limit-app-fb76a-default-rtdb.europe-west1.firebasedatabase.app"
        private val USERNAME_REGEX = Regex("^[a-zA-Z0-9_-]{2,32}$")
    }

    fun isFirebaseConfigured(): Boolean {
        return try {
            FirebaseApp.getApps(context).isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    fun isValidUsername(username: String): Boolean = USERNAME_REGEX.matches(username.trim())

    private fun rootRef() =
        FirebaseDatabase.getInstance(FIREBASE_DATABASE_URL).reference

    private fun usersRef() = rootRef().child("users")

    private fun appConfigRef() = rootRef().child("app_config")

    private fun giftsRef() = rootRef().child("gifts")

    private fun userGiftsRef(username: String) = rootRef().child("user_gifts").child(username)

    fun signOut() {
        try {
            if (isFirebaseConfigured()) {
                FirebaseAuth.getInstance().signOut()
            }
        } catch (_: Exception) {
        }
    }

    private fun deriveAuthEmail(username: String): String =
        "${username.trim().lowercase(Locale.ROOT)}@gigatak.app"

    private fun deriveAuthPassword(username: String, rawPassword: String): String {
        val material = "gigatak-auth-v1:${username.trim().lowercase(Locale.ROOT)}:$rawPassword"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(40)
    }

    private suspend fun signInWithEmail(email: String, password: String): Result<Unit> =
        suspendCancellableCoroutine { continuation ->
            FirebaseAuth.getInstance()
                .signInWithEmailAndPassword(email, password)
                .addOnSuccessListener {
                    if (continuation.isActive) continuation.resume(Result.success(Unit))
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resume(Result.failure(error))
                }
        }

    private suspend fun createUserWithEmail(email: String, password: String): Result<Unit> =
        suspendCancellableCoroutine { continuation ->
            FirebaseAuth.getInstance()
                .createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener {
                    if (continuation.isActive) continuation.resume(Result.success(Unit))
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resume(Result.failure(error))
                }
        }

    private suspend fun deleteCurrentAuthUserSafely() {
        val user = try {
            FirebaseAuth.getInstance().currentUser
        } catch (_: Exception) {
            null
        } ?: return
        suspendCancellableCoroutine { continuation ->
            user.delete()
                .addOnCompleteListener {
                    if (continuation.isActive) continuation.resume(Unit)
                }
        }
        signOut()
    }

    private fun isCredentialFailure(error: Throwable?): Boolean {
        val code = (error as? FirebaseAuthException)?.errorCode
        return error is FirebaseAuthInvalidUserException ||
            error is FirebaseAuthInvalidCredentialsException ||
            code == "ERROR_INVALID_CREDENTIAL" ||
            code == "ERROR_USER_NOT_FOUND" ||
            code == "ERROR_WRONG_PASSWORD"
    }

    private fun mapAuthErrorMessage(error: Throwable?): String {
        val code = (error as? FirebaseAuthException)?.errorCode
        val raw = error?.localizedMessage.orEmpty()
        return when {
            isCredentialFailure(error) ||
                raw.contains("credential is incorrect", ignoreCase = true) ||
                raw.contains("INVALID_LOGIN_CREDENTIALS", ignoreCase = true) ->
                "اسم المستخدم أو كلمة المرور غير صحيحة."
            code == "ERROR_TOO_MANY_REQUESTS" || raw.contains("TOO_MANY", ignoreCase = true) ->
                "تم إجراء محاولات كثيرة متتالية، يرجى الانتظار قليلاً ثم المحاولة مرة أخرى."
            code == "ERROR_NETWORK_REQUEST_FAILED" || raw.contains("network", ignoreCase = true) ->
                "تعذر الاتصال بالخادم، يرجى التحقق من اتصال الإنترنت."
            code == "ERROR_OPERATION_NOT_ALLOWED" ->
                "تسجيل الدخول عبر Email/Password غير مفعّل في Firebase Authentication."
            raw.contains("permission denied", ignoreCase = true) ||
                raw.contains("permission_denied", ignoreCase = true) ||
                raw.contains("401") ->
                "تم رفض صلاحية الوصول لقاعدة البيانات (Firebase Rules). تأكد من نشر القواعد الصحيحة."
            else -> raw.ifBlank { "تعذر الاتصال بخدمة المصادقة، يرجى المحاولة لاحقاً." }
        }
    }

    suspend fun authenticateUser(rawUsername: String, rawPassword: String): AuthResult {
        val username = rawUsername.trim()
        if (!isValidUsername(username)) {
            return AuthResult.InvalidUsernameFormat
        }
        if (rawPassword.isEmpty()) {
            return AuthResult.InvalidCredentials
        }
        if (!isFirebaseConfigured()) {
            return AuthResult.NotConfigured
        }

        val email = deriveAuthEmail(username)
        val derivedPassword = deriveAuthPassword(username, rawPassword)
        var createdNewAuthAccount = false

        val signInAttempt = signInWithEmail(email, derivedPassword)
        if (signInAttempt.isFailure) {
            val signInError = signInAttempt.exceptionOrNull()
            if (!isCredentialFailure(signInError)) {
                return AuthResult.Error(mapAuthErrorMessage(signInError))
            }
            val createAttempt = createUserWithEmail(email, derivedPassword)
            if (createAttempt.isFailure) {
                val createError = createAttempt.exceptionOrNull()
                return if (createError is FirebaseAuthUserCollisionException ||
                    (createError as? FirebaseAuthException)?.errorCode == "ERROR_EMAIL_ALREADY_IN_USE"
                ) {
                    AuthResult.InvalidCredentials
                } else {
                    AuthResult.Error(mapAuthErrorMessage(createError))
                }
            }
            createdNewAuthAccount = true
        }

        return try {
            val userRef = usersRef().child(username)
            val result = suspendCancellableCoroutine<AuthResult> { continuation ->
                userRef.get()
                    .addOnSuccessListener { snapshot ->
                        if (!continuation.isActive) return@addOnSuccessListener
                        try {
                            if (!snapshot.exists()) {
                                continuation.resume(AuthResult.InvalidCredentials)
                                return@addOnSuccessListener
                            }
                            val storedPassword = snapshot.child("password").toStringSafe()
                            if (storedPassword == null || !constantTimeEquals(storedPassword, rawPassword)) {
                                continuation.resume(AuthResult.InvalidCredentials)
                                return@addOnSuccessListener
                            }
                            var record = parseUserRecord(username, snapshot)
                            if (record.sessionStartTimestamp <= 0L) {
                                val now = System.currentTimeMillis()
                                userRef.child("session_start_timestamp").setValue(now)
                                record = record.copy(sessionStartTimestamp = now)
                            }
                            continuation.resume(AuthResult.Success(record))
                        } catch (e: Exception) {
                            continuation.resume(
                                AuthResult.Error(
                                    e.localizedMessage ?: "حدث خطأ أثناء قراءة بيانات الحساب."
                                )
                            )
                        }
                    }
                    .addOnFailureListener { error ->
                        if (!continuation.isActive) return@addOnFailureListener
                        continuation.resume(
                            AuthResult.Error(
                                error.localizedMessage ?: "تعذر الاتصال بالخادم، يرجى التحقق من الإنترنت."
                            )
                        )
                    }
            }

            if (result !is AuthResult.Success && createdNewAuthAccount) {
                deleteCurrentAuthUserSafely()
            }
            result
        } catch (_: IllegalStateException) {
            if (createdNewAuthAccount) deleteCurrentAuthUserSafely()
            AuthResult.NotConfigured
        } catch (e: Exception) {
            if (createdNewAuthAccount) deleteCurrentAuthUserSafely()
            AuthResult.Error(e.localizedMessage ?: "حدث خطأ غير متوقع أثناء تسجيل الدخول.")
        }
    }

    fun observeUserQuota(rawUsername: String): Flow<QuotaRemoteUpdate> = callbackFlow {
        val username = rawUsername.trim()
        if (!isValidUsername(username)) {
            trySend(QuotaRemoteUpdate.Error("صيغة اسم المستخدم غير صالحة"))
            close()
            return@callbackFlow
        }
        if (!isFirebaseConfigured()) {
            trySend(QuotaRemoteUpdate.NotConfigured)
            close()
            return@callbackFlow
        }

        val userRef = try {
            usersRef().child(username)
        } catch (_: IllegalStateException) {
            trySend(QuotaRemoteUpdate.NotConfigured)
            close()
            return@callbackFlow
        }

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(QuotaRemoteUpdate.UserRemoved)
                    return
                }
                try {
                    trySend(QuotaRemoteUpdate.Updated(parseUserRecord(username, snapshot)))
                } catch (e: Exception) {
                    trySend(QuotaRemoteUpdate.Error(e.localizedMessage ?: "خطأ في قراءة البيانات"))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(QuotaRemoteUpdate.Error(error.message))
            }
        }

        userRef.addValueEventListener(listener)
        awaitClose {
            userRef.removeEventListener(listener)
        }
    }

    fun observeAppConfig(): Flow<AppConfigRemoteUpdate> = callbackFlow {
        if (!isFirebaseConfigured()) {
            trySend(AppConfigRemoteUpdate.NotAvailable)
            close()
            return@callbackFlow
        }

        val configRef = try {
            appConfigRef()
        } catch (_: IllegalStateException) {
            trySend(AppConfigRemoteUpdate.NotAvailable)
            close()
            return@callbackFlow
        }

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(AppConfigRemoteUpdate.NotAvailable)
                    return
                }
                try {
                    val config = parseAppConfig(snapshot)
                    trySend(AppConfigRemoteUpdate.Updated(config))
                } catch (_: Exception) {
                    trySend(AppConfigRemoteUpdate.NotAvailable)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(AppConfigRemoteUpdate.NotAvailable)
            }
        }

        configRef.addValueEventListener(listener)
        awaitClose {
            configRef.removeEventListener(listener)
        }
    }

    suspend fun updateUsedMb(rawUsername: String, usedMb: Double): Result<Unit> {
        val username = rawUsername.trim()
        if (!isValidUsername(username)) {
            return Result.failure(IllegalArgumentException("اسم المستخدم غير صالح"))
        }
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("خدمة المزامنة غير متاحة حالياً"))
        }

        val roundedMb = roundMbTo2Decimals(usedMb)
        return try {
            val usedMbRef = usersRef().child(username).child("used_mb")
            suspendCancellableCoroutine { continuation ->
                usedMbRef.setValue(roundedMb)
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(Unit))
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(error))
                        }
                    }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateTopApps(rawUsername: String, topApps: List<TopAppUsage>): Result<Unit> {
        val username = rawUsername.trim()
        if (!isValidUsername(username)) {
            return Result.failure(IllegalArgumentException("اسم المستخدم غير صالح"))
        }
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("خدمة المزامنة غير متاحة حالياً"))
        }

        val payload = topApps.map { it.toFirebaseMap() }
        return try {
            val topAppsRef = usersRef().child(username).child("top_apps")
            suspendCancellableCoroutine { continuation ->
                topAppsRef.setValue(payload)
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(Unit))
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(error))
                        }
                    }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateInstalledApps(
        rawUsername: String,
        installedApps: List<InstalledAppInfo>
    ): Result<Unit> {
        val username = rawUsername.trim()
        if (!isValidUsername(username)) {
            return Result.failure(IllegalArgumentException("اسم المستخدم غير صالح"))
        }
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("خدمة المزامنة غير متاحة حالياً"))
        }

        val payload = installedApps.map { it.toFirebaseMap() }
        return try {
            val installedRef = usersRef().child(username).child("installed_apps")
            suspendCancellableCoroutine { continuation ->
                installedRef.setValue(payload)
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(Unit))
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(error))
                        }
                    }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateNetworkMode(rawUsername: String, networkMode: NetworkMode): Result<Unit> {
        val username = rawUsername.trim()
        if (!isValidUsername(username)) {
            return Result.failure(IllegalArgumentException("اسم المستخدم غير صالح"))
        }
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("خدمة المزامنة غير متاحة حالياً"))
        }

        return try {
            val modeRef = usersRef().child(username).child("network_mode")
            suspendCancellableCoroutine { continuation ->
                modeRef.setValue(networkMode.id)
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(Unit))
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(error))
                        }
                    }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateSelfPaused(rawUsername: String, isSelfPaused: Boolean): Result<Unit> {
        val username = rawUsername.trim()
        if (!isValidUsername(username)) {
            return Result.failure(IllegalArgumentException("اسم المستخدم غير صالح"))
        }
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("خدمة المزامنة غير متاحة حالياً"))
        }

        return try {
            val ref = usersRef().child(username).child("self_paused")
            suspendCancellableCoroutine { continuation ->
                ref.setValue(isSelfPaused)
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(Unit))
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(error))
                        }
                    }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateAdminPin(rawUsername: String, adminPin: String): Result<Unit> {
        val username = rawUsername.trim()
        if (!isValidUsername(username)) {
            return Result.failure(IllegalArgumentException("اسم المستخدم غير صالح"))
        }
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("خدمة المزامنة غير متاحة حالياً"))
        }

        return try {
            val ref = usersRef().child(username).child("admin_pin")
            suspendCancellableCoroutine { continuation ->
                ref.setValue(adminPin.trim())
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(Unit))
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(error))
                        }
                    }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertAppQuota(rawUsername: String, rule: AppQuotaRule): Result<Unit> {
        val username = rawUsername.trim()
        if (!isValidUsername(username)) {
            return Result.failure(IllegalArgumentException("اسم المستخدم غير صالح"))
        }
        if (rule.packageName.isBlank() || rule.safeQuotaMb <= 0.0) {
            return Result.failure(IllegalArgumentException("بيانات الحصة غير صالحة"))
        }
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("خدمة المزامنة غير متاحة حالياً"))
        }

        return try {
            val key = AppQuotasCodec.firebaseKeyForPackage(rule.packageName)
            val ref = usersRef().child(username).child("app_quotas").child(key)
            suspendCancellableCoroutine { continuation ->
                ref.setValue(rule.toFirebaseMap())
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(Unit))
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(error))
                        }
                    }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteAppQuota(rawUsername: String, packageName: String): Result<Unit> {
        val username = rawUsername.trim()
        if (!isValidUsername(username)) {
            return Result.failure(IllegalArgumentException("اسم المستخدم غير صالح"))
        }
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("خدمة المزامنة غير متاحة حالياً"))
        }

        return try {
            val key = AppQuotasCodec.firebaseKeyForPackage(packageName)
            val ref = usersRef().child(username).child("app_quotas").child(key)
            suspendCancellableCoroutine { continuation ->
                ref.removeValue()
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(Unit))
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(error))
                        }
                    }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateAppQuotasUsage(
        rawUsername: String,
        appQuotas: List<AppQuotaRule>
    ): Result<Unit> {
        val username = rawUsername.trim()
        if (!isValidUsername(username) || appQuotas.isEmpty()) {
            return Result.success(Unit)
        }
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("خدمة المزامنة غير متاحة حالياً"))
        }

        return try {
            val updates = buildMap<String, Any> {
                appQuotas.forEach { rule ->
                    val key = AppQuotasCodec.firebaseKeyForPackage(rule.packageName)
                    put("app_quotas/$key/package_name", rule.packageName.trim())
                    put("app_quotas/$key/app_name", rule.appName.trim().ifEmpty { rule.packageName.trim() })
                    put("app_quotas/$key/quota_mb", rule.safeQuotaMb)
                    put("app_quotas/$key/used_mb", rule.safeUsedMb)
                }
            }
            suspendCancellableCoroutine { continuation ->
                usersRef().child(username).updateChildren(updates)
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(Unit))
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(error))
                        }
                    }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchAvailableTransferTargets(currentUsername: String): List<String> {
        val self = currentUsername.trim()
        if (!isFirebaseConfigured()) return emptyList()
        return try {
            val snapshot = suspendGetSnapshot(usersRef()) ?: return emptyList()
            if (!snapshot.exists() || !snapshot.hasChildren()) return emptyList()
            snapshot.children
                .mapNotNull { child -> child.key?.trim() }
                .filter { uname -> uname.isNotEmpty() && uname != self && isValidUsername(uname) }
                .sortedBy { it.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun transferQuota(
        senderRawUsername: String,
        targetRawUsername: String,
        amountMb: Long,
        localSenderUsedMb: Double = 0.0
    ): TransferQuotaResult {
        val sender = senderRawUsername.trim()
        val receiver = targetRawUsername.trim()

        if (!isValidUsername(sender) || !isValidUsername(receiver)) {
            return TransferQuotaResult.InvalidTargetUsername
        }
        if (sender.equals(receiver, ignoreCase = false)) {
            return TransferQuotaResult.SelfTransferNotAllowed
        }
        if (amountMb <= 0L) {
            return TransferQuotaResult.InvalidAmount
        }
        if (!isFirebaseConfigured()) {
            return TransferQuotaResult.NotConfigured
        }

        return try {
            val senderSnapshot = suspendGetSnapshot(usersRef().child(sender))
                ?: return TransferQuotaResult.Error("تعذر قراءة بيانات الحساب الحالي من الخادم.")
            if (!senderSnapshot.exists()) {
                return TransferQuotaResult.Error("الحساب الحالي غير موجود على الخادم.")
            }

            val receiverSnapshot = suspendGetSnapshot(usersRef().child(receiver))
                ?: return TransferQuotaResult.Error("تعذر التحقق من حساب المستلم.")
            if (!receiverSnapshot.exists()) {
                return TransferQuotaResult.TargetUserNotFound
            }

            val senderLimitMb = readQuotaLimitMb(senderSnapshot)
            val remoteSenderUsedMb = roundMbTo2Decimals(senderSnapshot.child("used_mb").toDoubleSafe(0.0))
            val effectiveSenderUsedMb = maxOf(remoteSenderUsedMb, roundMbTo2Decimals(localSenderUsedMb))
            val availableMb = (senderLimitMb.toDouble() - effectiveSenderUsedMb).coerceAtLeast(0.0)
            if (availableMb < amountMb.toDouble()) {
                return TransferQuotaResult.InsufficientQuota(availableMb.toLong())
            }

            val receiverLimitMb = readQuotaLimitMb(receiverSnapshot)
            val newSenderLimitMb = (senderLimitMb - amountMb).coerceAtLeast(0L)
            val newReceiverLimitMb = receiverLimitMb + amountMb

            val now = System.currentTimeMillis()
            val txId = usersRef().child(sender).child("quota_transfers").push().key
                ?: "tx_${now}_${(1000..9999).random()}"

            val sentPayload = mapOf(
                "timestamp" to now,
                "direction" to "sent",
                "peer_username" to receiver,
                "amount_mb" to amountMb.toDouble()
            )
            val receivedPayload = mapOf(
                "timestamp" to now,
                "direction" to "received",
                "peer_username" to sender,
                "amount_mb" to amountMb.toDouble()
            )

            val atomicUpdates = mapOf<String, Any>(
                "users/$sender/quota_limit_mb" to newSenderLimitMb,
                "users/$receiver/quota_limit_mb" to newReceiverLimitMb,
                "users/$sender/quota_transfers/$txId" to sentPayload,
                "users/$receiver/quota_transfers/$txId" to receivedPayload
            )

            suspendCancellableCoroutine { continuation ->
                rootRef().updateChildren(atomicUpdates)
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(
                                TransferQuotaResult.Success(
                                    updatedSenderQuotaLimitMb = newSenderLimitMb,
                                    senderTransferRecord = QuotaTransferRecord(
                                        id = txId,
                                        timestamp = now,
                                        direction = "sent",
                                        peerUsername = receiver,
                                        amountMb = amountMb.toDouble()
                                    )
                                )
                            )
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(
                                TransferQuotaResult.Error(
                                    error.localizedMessage ?: "تعذر إتمام التحويل في Firebase."
                                )
                            )
                        }
                    }
            }
        } catch (_: IllegalStateException) {
            TransferQuotaResult.NotConfigured
        } catch (e: Exception) {
            TransferQuotaResult.Error(e.localizedMessage ?: "حدث خطأ غير متوقع أثناء التحويل.")
        }
    }

    fun observeGifts(): Flow<List<GiftDefinition>> = callbackFlow {
        if (!isFirebaseConfigured()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val ref = try {
            giftsRef()
        } catch (_: IllegalStateException) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = if (snapshot.exists() && snapshot.hasChildren()) {
                    snapshot.children.mapNotNull { child -> parseGiftDefinition(child) }
                } else {
                    emptyList()
                }
                trySend(list)
            }

            override fun onCancelled(error: DatabaseError) {
                // Keep existing state on transient listener cancel
            }
        }

        ref.addValueEventListener(listener)
        awaitClose {
            ref.removeEventListener(listener)
        }
    }

    fun observeUserGifts(rawUsername: String): Flow<Map<String, UserGift>> = callbackFlow {
        val username = rawUsername.trim()
        if (!isValidUsername(username) || !isFirebaseConfigured()) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }

        val ref = try {
            userGiftsRef(username)
        } catch (_: IllegalStateException) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val map = linkedMapOf<String, UserGift>()
                if (snapshot.exists() && snapshot.hasChildren()) {
                    snapshot.children.forEach { child ->
                        parseUserGift(child)?.let { parsed ->
                            map[parsed.giftId] = parsed
                        }
                    }
                }
                trySend(map)
            }

            override fun onCancelled(error: DatabaseError) {
                // Keep existing state on transient listener cancel
            }
        }

        ref.addValueEventListener(listener)
        awaitClose {
            ref.removeEventListener(listener)
        }
    }

    suspend fun claimUserGift(rawUsername: String, gift: UserGift): Result<UserGift> {
        val username = rawUsername.trim()
        if (!isValidUsername(username) || gift.giftId.isBlank()) {
            return Result.failure(IllegalArgumentException("بيانات الهدية أو المستخدم غير صالحة."))
        }
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("خدمة المزامنة غير متاحة حالياً."))
        }

        val now = System.currentTimeMillis()
        val giftRef = userGiftsRef(username).child(gift.giftId)

        return try {
            val remoteSnapshot = suspendGetSnapshot(giftRef)
            val authoritativeGift = if (remoteSnapshot != null && remoteSnapshot.exists()) {
                parseUserGift(remoteSnapshot)?.let { remote ->
                    remote.copy(
                        title = remote.title.ifBlank { gift.title },
                        occasionMessage = remote.occasionMessage.ifBlank { gift.occasionMessage },
                        quotaMb = if (remote.quotaMb > 0.0) remote.quotaMb else gift.quotaMb,
                        claimDurationMinutes = if (remote.claimDurationMinutes > 0L) remote.claimDurationMinutes else gift.claimDurationMinutes,
                        usageDurationHours = if (remote.usageDurationHours > 0.0) remote.usageDurationHours else gift.usageDurationHours,
                        createdAt = if (remote.createdAt > 0L) remote.createdAt else gift.createdAt,
                        claimExpiresAt = if (remote.claimExpiresAt > 0L) remote.claimExpiresAt else gift.claimExpiresAt
                    )
                } ?: gift
            } else {
                gift
            }

            val claimedResult = GiftQuotaEngine.claimGift(authoritativeGift, now)
            val claimedGift = claimedResult.getOrElse { error ->
                if (authoritativeGift.status == GiftStatus.UNCLAIMED &&
                    authoritativeGift.claimExpiresAt > 0L &&
                    now > authoritativeGift.claimExpiresAt
                ) {
                    val expiredGift = authoritativeGift.copy(
                        status = GiftStatus.EXPIRED,
                        remainingMb = 0.0
                    )
                    giftRef.setValue(expiredGift.toFirebaseMap())
                }
                return Result.failure(error)
            }

            suspendCancellableCoroutine { continuation ->
                giftRef.setValue(claimedGift.toFirebaseMap())
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(claimedGift))
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(error))
                        }
                    }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncUserGiftStates(
        rawUsername: String,
        gifts: List<UserGift>
    ): Result<Unit> {
        val username = rawUsername.trim()
        if (!isValidUsername(username) || gifts.isEmpty()) {
            return Result.success(Unit)
        }
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("خدمة المزامنة غير متاحة حالياً"))
        }

        return try {
            val updates = buildMap<String, Any> {
                gifts.forEach { gift ->
                    if (gift.giftId.isNotBlank()) {
                        put(gift.giftId, gift.toFirebaseMap())
                    }
                }
            }
            if (updates.isEmpty()) return Result.success(Unit)
            suspendCancellableCoroutine { continuation ->
                userGiftsRef(username).updateChildren(updates)
                    .addOnSuccessListener {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(Unit))
                        }
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(error))
                        }
                    }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun suspendGetSnapshot(
        ref: com.google.firebase.database.DatabaseReference
    ): DataSnapshot? = suspendCancellableCoroutine { continuation ->
        ref.get()
            .addOnSuccessListener { snapshot ->
                if (continuation.isActive) {
                    continuation.resume(snapshot)
                }
            }
            .addOnFailureListener {
                if (continuation.isActive) {
                    continuation.resume(null)
                }
            }
    }

    private fun readQuotaLimitMb(snapshot: DataSnapshot): Long {
        val limitPrimary = snapshot.child("quota_limit_mb").toLongSafe(-1L)
        return if (limitPrimary >= 0L) {
            limitPrimary.coerceAtLeast(0L)
        } else {
            snapshot.child("quota_mb").toLongSafe(0L).coerceAtLeast(0L)
        }
    }

    private fun parseUserRecord(username: String, snapshot: DataSnapshot): UserQuotaRecord {
        val quotaLimitMb = readQuotaLimitMb(snapshot)
        val usedMb = roundMbTo2Decimals(snapshot.child("used_mb").toDoubleSafe(0.0))
        val isActive = snapshot.child("is_active").toBooleanSafe(false)
        val isSelfPaused = snapshot.child("self_paused").toBooleanSafe(false)
        val sessionStartTs = snapshot.child("session_start_timestamp").toLongSafe(0L)
        val adminPin = snapshot.child("admin_pin").toStringSafe()?.trim().orEmpty()
        val blockedPackages = snapshot.child("blocked_packages").toPackageListSafe()
        val speedLimitKbps = snapshot.child("speed_limit_kbps").toLongSafe(0L).coerceAtLeast(0L)
        val topApps = snapshot.child("top_apps").toTopAppsListSafe()
        val appQuotas = snapshot.child("app_quotas").toAppQuotasListSafe()
        val networkMode = NetworkMode.fromId(snapshot.child("network_mode").toStringSafe())
        val quotaTransfers = snapshot.child("quota_transfers").toQuotaTransfersListSafe()

        return UserQuotaRecord(
            username = username,
            quotaLimitMb = quotaLimitMb,
            usedMb = usedMb,
            isActive = isActive,
            isSelfPaused = isSelfPaused,
            sessionStartTimestamp = sessionStartTs,
            adminPin = adminPin,
            blockedPackages = blockedPackages,
            speedLimitKbps = speedLimitKbps,
            topApps = topApps,
            appQuotas = appQuotas,
            networkMode = networkMode,
            quotaTransfers = quotaTransfers
        )
    }

    private fun parseAppConfig(snapshot: DataSnapshot): AppUpdateConfig {
        val latestVersionCode = snapshot.child("latest_version_code").toLongSafe(0L).toInt()
        val latestVersionName = snapshot.child("latest_version_name").toStringSafe()?.trim().orEmpty()
        val apkUrl = snapshot.child("apk_url").toStringSafe()?.trim().orEmpty()
        val apkSizeMb = snapshot.child("apk_size_mb").toDoubleSafe(0.0).coerceAtLeast(0.0)
        val updateNotes = snapshot.child("update_notes").toStringSafe()?.trim().orEmpty()
        val forceUpdate = snapshot.child("force_update").toBooleanSafe(false)
        val rawTargetType = snapshot.child("target_type").toStringSafe()?.trim()?.lowercase().orEmpty()
        val targetType = if (rawTargetType == "user") "user" else "all"
        val targetUser = snapshot.child("target_user").toStringSafe()?.trim().orEmpty()
        val expiresAt = snapshot.child("expires_at").toLongSafe(0L).coerceAtLeast(0L)
        val hideAfterHours = snapshot.child("hide_after_hours").toDoubleSafe(0.0).coerceAtLeast(0.0)
        return AppUpdateConfig(
            latestVersionCode = latestVersionCode,
            latestVersionName = latestVersionName,
            apkUrl = apkUrl,
            apkSizeMb = roundMbTo2Decimals(apkSizeMb),
            updateNotes = updateNotes,
            forceUpdate = forceUpdate,
            targetType = targetType,
            targetUser = targetUser,
            expiresAt = expiresAt,
            hideAfterHours = hideAfterHours
        )
    }

    private fun parseGiftDefinition(snapshot: DataSnapshot): GiftDefinition? {
        val id = snapshot.child("id").toStringSafe()?.trim()?.ifEmpty { snapshot.key.orEmpty() }
            ?: snapshot.key.orEmpty()
        val quotaMb = roundMbTo4Decimals(snapshot.child("quota_mb").toDoubleSafe(0.0))
        if (id.isBlank() || quotaMb <= 0.0) return null

        val claimMins = snapshot.child("claim_duration_minutes").toLongSafe(60L).coerceAtLeast(1L)
        val usageHours = snapshot.child("usage_duration_hours").toDoubleSafe(24.0).coerceAtLeast(0.01)
        val createdAt = snapshot.child("created_at").toLongSafe(0L)
        val rawClaimExp = snapshot.child("claim_expires_at").toLongSafe(0L)
        val resolvedClaimExp = if (rawClaimExp > 0L) rawClaimExp else (createdAt + claimMins * 60_000L)

        return GiftDefinition(
            id = id,
            title = snapshot.child("title").toStringSafe()?.trim().orEmpty().ifEmpty { "هدية باقة" },
            occasionMessage = snapshot.child("occasion_message").toStringSafe()?.trim().orEmpty(),
            quotaMb = quotaMb,
            targetType = snapshot.child("target_type").toStringSafe()?.trim().orEmpty().ifEmpty { "user" },
            targetUser = snapshot.child("target_user").toStringSafe()?.trim().orEmpty(),
            claimDurationMinutes = claimMins,
            usageDurationHours = usageHours,
            createdAt = createdAt,
            claimExpiresAt = resolvedClaimExp
        )
    }

    private fun parseUserGift(snapshot: DataSnapshot): UserGift? {
        val giftId = snapshot.child("gift_id").toStringSafe()?.trim()?.ifEmpty { snapshot.key.orEmpty() }
            ?: snapshot.key.orEmpty()
        val quotaMb = roundMbTo4Decimals(snapshot.child("quota_mb").toDoubleSafe(0.0))
        if (giftId.isBlank() && quotaMb <= 0.0) return null

        val claimMins = snapshot.child("claim_duration_minutes").toLongSafe(60L).coerceAtLeast(1L)
        val usageHours = snapshot.child("usage_duration_hours").toDoubleSafe(24.0).coerceAtLeast(0.01)
        val createdAt = snapshot.child("created_at").toLongSafe(0L)
        val rawClaimExp = snapshot.child("claim_expires_at").toLongSafe(0L)
        val resolvedClaimExp = if (rawClaimExp > 0L) rawClaimExp else (createdAt + claimMins * 60_000L)

        return UserGift(
            giftId = giftId,
            title = snapshot.child("title").toStringSafe()?.trim().orEmpty(),
            occasionMessage = snapshot.child("occasion_message").toStringSafe()?.trim().orEmpty(),
            quotaMb = quotaMb,
            claimDurationMinutes = claimMins,
            usageDurationHours = usageHours,
            createdAt = createdAt,
            claimExpiresAt = resolvedClaimExp,
            claimedAt = snapshot.child("claimed_at").toLongSafe(0L),
            quotaExpiresAt = snapshot.child("quota_expires_at").toLongSafe(0L),
            remainingMb = roundMbTo4Decimals(snapshot.child("remaining_mb").toDoubleSafe(0.0)),
            status = GiftStatus.fromId(snapshot.child("status").toStringSafe())
        )
    }

    private fun DataSnapshot.toPackageListSafe(): List<String> {
        if (!exists() || value == null) return emptyList()
        if (hasChildren()) {
            return children.mapNotNull { child ->
                val v = child.toStringSafe()?.trim()
                if (!v.isNullOrEmpty() && v != "true" && v != "false") {
                    v
                } else if (child.toBooleanSafe(false)) {
                    child.key?.replace("_", ".")?.trim()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
            }.distinct()
        }
        val single = toStringSafe()?.trim().orEmpty()
        if (single.isEmpty()) return emptyList()
        return single.split(",", ";", "\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    private fun DataSnapshot.toTopAppsListSafe(): List<TopAppUsage> {
        if (!exists() || !hasChildren()) return emptyList()
        return children.mapNotNull { child ->
            val pkg = child.child("package_name").toStringSafe()?.trim().orEmpty()
            val name = child.child("app_name").toStringSafe()?.trim().orEmpty()
            val usedMb = roundMbTo2Decimals(child.child("used_mb").toDoubleSafe(0.0))
            if (pkg.isEmpty() || name.isEmpty()) return@mapNotNull null
            TopAppUsage(appName = name, packageName = pkg, usedMb = usedMb)
        }
    }

    private fun DataSnapshot.toAppQuotasListSafe(): List<AppQuotaRule> {
        if (!exists() || !hasChildren()) return emptyList()
        return children.mapNotNull { child ->
            val pkg = child.child("package_name").toStringSafe()?.trim()
                ?.ifEmpty { child.key?.replace("_", ".")?.trim().orEmpty() }
                .orEmpty()
            val name = child.child("app_name").toStringSafe()?.trim()?.ifEmpty { pkg } ?: pkg
            val quotaMb = roundMbTo2Decimals(child.child("quota_mb").toDoubleSafe(0.0))
            val usedMb = roundMbTo2Decimals(child.child("used_mb").toDoubleSafe(0.0))
            if (pkg.isEmpty() || quotaMb <= 0.0) return@mapNotNull null
            AppQuotaRule(
                packageName = pkg,
                appName = name,
                quotaMb = quotaMb,
                usedMb = usedMb
            )
        }
            .distinctBy { it.packageName }
            .sortedBy { it.appName.lowercase() }
    }

    private fun DataSnapshot.toQuotaTransfersListSafe(): List<QuotaTransferRecord> {
        if (!exists() || !hasChildren()) return emptyList()
        return children.mapNotNull { child ->
            val peer = child.child("peer_username").toStringSafe()?.trim().orEmpty()
            val directionRaw = child.child("direction").toStringSafe()?.trim()?.lowercase().orEmpty()
            val amountMb = roundMbTo2Decimals(child.child("amount_mb").toDoubleSafe(0.0))
            val timestamp = child.child("timestamp").toLongSafe(0L)
            if (peer.isEmpty() || amountMb <= 0.0) return@mapNotNull null
            val direction = if (directionRaw == "received") "received" else "sent"
            QuotaTransferRecord(
                id = child.key.orEmpty(),
                timestamp = timestamp,
                direction = direction,
                peerUsername = peer,
                amountMb = amountMb
            )
        }
            .sortedByDescending { it.timestamp }
            .take(30)
    }

    private fun DataSnapshot.toStringSafe(): String? {
        val raw = value ?: return null
        return when (raw) {
            is String -> raw
            is Long -> raw.toString()
            is Int -> raw.toString()
            is Boolean -> raw.toString()
            is Double -> if (raw % 1.0 == 0.0) raw.toLong().toString() else raw.toString()
            is Number -> raw.toString()
            else -> raw.toString()
        }
    }

    private fun DataSnapshot.toBooleanSafe(default: Boolean): Boolean {
        val raw = value ?: return default
        return when (raw) {
            is Boolean -> raw
            is Number -> raw.toLong() != 0L
            is String -> when (raw.trim().lowercase()) {
                "true", "1", "yes" -> true
                "false", "0", "no" -> false
                else -> default
            }
            else -> default
        }
    }

    private fun DataSnapshot.toDoubleSafe(default: Double): Double {
        val raw = value ?: return default
        return when (raw) {
            is Double -> raw
            is Float -> raw.toDouble()
            is Long -> raw.toDouble()
            is Int -> raw.toDouble()
            is Number -> raw.toDouble()
            is String -> raw.toDoubleOrNull() ?: default
            else -> default
        }
    }

    private fun DataSnapshot.toLongSafe(default: Long): Long {
        val raw = value ?: return default
        return when (raw) {
            is Long -> raw
            is Int -> raw.toLong()
            is Double -> raw.toLong()
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull() ?: default
            else -> default
        }
    }

    private fun constantTimeEquals(expected: String, actual: String): Boolean {
        val expectedBytes = expected.toByteArray(Charsets.UTF_8)
        val actualBytes = actual.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(expectedBytes, actualBytes)
    }
}
