package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AdminUserItem
import com.example.data.NetworkMode
import com.example.ui.theme.GigatakCrimson

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddUserAdminDialog(
    isBusy: Boolean,
    onConfirm: (
        username: String,
        password: String,
        quotaGb: Double,
        speedLimitKbps: Long,
        networkMode: NetworkMode,
        adminPin: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var quotaGbText by remember { mutableStateOf("10") }
    var speedText by remember { mutableStateOf("0") }
    var adminPin by remember { mutableStateOf("") }
    var networkMode by remember { mutableStateOf(NetworkMode.ALL) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("إضافة مستخدم جديد", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; localError = null },
                    label = { Text("اسم المستخدم (إنجليزي)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; localError = null },
                    label = { Text("كلمة المرور") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = quotaGbText,
                        onValueChange = { quotaGbText = it; localError = null },
                        label = { Text("الباقة (GB)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = speedText,
                        onValueChange = { speedText = it },
                        label = { Text("السرعة (Kbps)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = adminPin,
                    onValueChange = { adminPin = it },
                    label = { Text("رمز الحماية PIN (اختياري)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "وضع الشبكة",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetworkMode.entries.forEach { mode ->
                        FilterChip(
                            selected = networkMode == mode,
                            onClick = { networkMode = mode },
                            label = { Text(mode.shortLabel()) }
                        )
                    }
                }
                localError?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GigatakCrimson),
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = {
                    val gb = quotaGbText.trim().toDoubleOrNull()
                    if (username.isBlank() || password.isBlank() || gb == null || gb <= 0.0) {
                        localError = "يرجى إدخال اسم المستخدم وكلمة المرور وحجم باقة صحيح."
                        return@Button
                    }
                    onConfirm(
                        username.trim(),
                        password,
                        gb,
                        speedText.trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                        networkMode,
                        adminPin.trim()
                    )
                }
            ) {
                Text(if (isBusy) "جاري الحفظ..." else "إضافة")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = onDismiss
            ) {
                Text("إلغاء")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditUserAdminDialog(
    user: AdminUserItem,
    isBusy: Boolean,
    onConfirm: (
        password: String,
        quotaLimitMb: Long,
        speedLimitKbps: Long,
        networkMode: NetworkMode,
        adminPin: String,
        selfPaused: Boolean,
        isActive: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember(user.username) { mutableStateOf(user.password) }
    var quotaMbText by remember(user.username) { mutableStateOf(user.quotaLimitMb.toString()) }
    var speedText by remember(user.username) { mutableStateOf(user.speedLimitKbps.toString()) }
    var adminPin by remember(user.username) { mutableStateOf(user.adminPin) }
    var networkMode by remember(user.username) { mutableStateOf(user.networkMode) }
    var selfPaused by remember(user.username) { mutableStateOf(user.selfPaused) }
    var isActive by remember(user.username) { mutableStateOf(user.isActive) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("تعديل ${user.username}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; localError = null },
                    label = { Text("كلمة المرور") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = quotaMbText,
                        onValueChange = { quotaMbText = it; localError = null },
                        label = { Text("الباقة (MB)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = speedText,
                        onValueChange = { speedText = it },
                        label = { Text("السرعة (Kbps)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = adminPin,
                    onValueChange = { adminPin = it },
                    label = { Text("رمز الحماية PIN") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "وضع الشبكة",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetworkMode.entries.forEach { mode ->
                        FilterChip(
                            selected = networkMode == mode,
                            onClick = { networkMode = mode },
                            label = { Text(mode.shortLabel()) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("الحساب مفعّل", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("إيقاف مؤقت للإنترنت", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = selfPaused, onCheckedChange = { selfPaused = it })
                }
                localError?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GigatakCrimson),
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = {
                    val mb = quotaMbText.trim().toLongOrNull()
                    if (password.isBlank() || mb == null || mb < 0L) {
                        localError = "يرجى إدخال كلمة مرور وحجم باقة صحيح."
                        return@Button
                    }
                    onConfirm(
                        password,
                        mb,
                        speedText.trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                        networkMode,
                        adminPin.trim(),
                        selfPaused,
                        isActive
                    )
                }
            ) {
                Text(if (isBusy) "جاري الحفظ..." else "حفظ")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = onDismiss
            ) {
                Text("إلغاء")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SendGiftAdminDialog(
    usernames: List<String>,
    isBusy: Boolean,
    onConfirm: (
        targetType: String,
        targetUser: String,
        title: String,
        occasionMessage: String,
        quotaMb: Double,
        claimMinutes: Long,
        usageHours: Double
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var targetType by remember { mutableStateOf("all") }
    var targetUser by remember { mutableStateOf(usernames.firstOrNull().orEmpty()) }
    var title by remember { mutableStateOf("") }
    var occasion by remember { mutableStateOf("") }
    var quotaMbText by remember { mutableStateOf("500") }
    var claimMinutesText by remember { mutableStateOf("60") }
    var usageHoursText by remember { mutableStateOf("24") }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("إرسال هدية موقوتة", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = targetType == "all",
                        onClick = { targetType = "all" },
                        label = { Text("الكل") }
                    )
                    FilterChip(
                        selected = targetType == "user",
                        onClick = { targetType = "user" },
                        label = { Text("مستخدم محدد") }
                    )
                }
                if (targetType == "user" && usernames.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        usernames.forEach { uname ->
                            FilterChip(
                                selected = targetUser == uname,
                                onClick = { targetUser = uname },
                                label = { Text(uname) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; localError = null },
                    label = { Text("عنوان الهدية") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = occasion,
                    onValueChange = { occasion = it },
                    label = { Text("رسالة المناسبة (اختياري)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = quotaMbText,
                    onValueChange = { quotaMbText = it; localError = null },
                    label = { Text("رصيد الهدية (MB)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = claimMinutesText,
                        onValueChange = { claimMinutesText = it; localError = null },
                        label = { Text("مهلة الاستلام (دقيقة)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = usageHoursText,
                        onValueChange = { usageHoursText = it; localError = null },
                        label = { Text("الصلاحية (ساعة)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                localError?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GigatakCrimson),
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = {
                    val mb = quotaMbText.trim().toDoubleOrNull()
                    val mins = claimMinutesText.trim().toLongOrNull()
                    val hrs = usageHoursText.trim().toDoubleOrNull()
                    if (title.isBlank() || mb == null || mb <= 0.0 || mins == null || mins < 1L || hrs == null || hrs <= 0.0) {
                        localError = "يرجى مراجعة بيانات الهدية والقيم الرقمية."
                        return@Button
                    }
                    onConfirm(targetType, targetUser, title.trim(), occasion.trim(), mb, mins, hrs)
                }
            ) {
                Text(if (isBusy) "جاري الإرسال..." else "إرسال الآن")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = onDismiss
            ) {
                Text("إلغاء")
            }
        }
    )
}

internal fun NetworkMode.shortLabel(): String = when (this) {
    NetworkMode.ALL -> "الكل"
    NetworkMode.WIFI_ONLY -> "واي فاي فقط"
    NetworkMode.MOBILE_ONLY -> "داتا فقط"
}
