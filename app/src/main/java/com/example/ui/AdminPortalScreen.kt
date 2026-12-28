package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AdminAppConfig
import com.example.data.AdminGiftItem
import com.example.data.AdminUserItem
import com.example.ui.theme.GigatakCrimson
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminPortalScreen(
    onClose: () -> Unit,
    viewModel: AdminPortalViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(onBack = onClose)

    if (!state.isAuthenticated) {
        AdminLoginView(
            isSignupMode = state.isSignupMode,
            isBusy = state.isAuthBusy,
            error = state.authError,
            onSubmit = viewModel::submitAuth,
            onToggleMode = viewModel::toggleAuthMode,
            onClearError = viewModel::clearAuthError,
            onClose = onClose
        )
    } else {
        AdminDashboardView(
            state = state,
            onRefresh = viewModel::refreshOverview,
            onLogout = viewModel::logoutAdmin,
            onClose = onClose,
            onClearFeedback = viewModel::clearFeedback,
            onCreateUser = viewModel::createUser,
            onUpdateUser = viewModel::updateUser,
            onToggleUserActive = viewModel::toggleUserActive,
            onResetUserUsage = viewModel::resetUserUsage,
            onDeleteUser = viewModel::deleteUser,
            onSendGift = viewModel::sendGift,
            onDeleteGift = viewModel::deleteGift,
            onSaveAppConfig = viewModel::saveAppConfig
        )
    }
}

@Composable
private fun AdminLoginView(
    isSignupMode: Boolean,
    isBusy: Boolean,
    error: String?,
    onSubmit: (email: String, password: String) -> Unit,
    onToggleMode: () -> Unit,
    onClearError: () -> Unit,
    onClose: () -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        Surface(
            color = GigatakCrimson,
            contentColor = Color.White,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("admin_login_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "العودة للتطبيق",
                        tint = Color.White
                    )
                }
                Text(
                    text = "بوابة الإدارة",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.size(48.dp))
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = GigatakCrimson.copy(alpha = 0.1f),
                    modifier = Modifier.size(76.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = null,
                            tint = GigatakCrimson,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                Text(
                    text = if (isSignupMode) "إنشاء حساب إدارة" else "تسجيل دخول الأدمن",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (isSignupMode) {
                        "أنشئ حساب الإدارة الدائم في Firebase Auth (مرة واحدة فقط)"
                    } else {
                        "سجّل الدخول بحساب الإدارة المرتبط بلوحة الويب لإدارة المستخدمين والهدايا والتحديثات"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; if (error != null) onClearError() },
                    label = { Text("البريد الإلكتروني للإدارة") },
                    leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_email_input")
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; if (error != null) onClearError() },
                    label = { Text("كلمة المرور") },
                    leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = if (passwordVisible) "إخفاء كلمة المرور" else "إظهار كلمة المرور"
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_password_input")
                )

                if (!error.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = { onSubmit(email, password) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GigatakCrimson,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("admin_login_submit_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Text(
                            text = if (isSignupMode) "إنشاء حساب الإدارة والدخول" else "فتح لوحة الإدارة",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                TextButton(
                    onClick = onToggleMode,
                    enabled = !isBusy,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_toggle_mode_button")
                ) {
                    Text(
                        text = if (isSignupMode) {
                            "لديك حساب بالفعل؟ تسجيل الدخول"
                        } else {
                            "إنشاء حساب أدمن لأول مرة"
                        },
                        color = GigatakCrimson
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminDashboardView(
    state: AdminPortalUiState,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    onClose: () -> Unit,
    onClearFeedback: () -> Unit,
    onCreateUser: (String, String, Double, Long, com.example.data.NetworkMode, String, () -> Unit) -> Unit,
    onUpdateUser: (String, String, Long, Long, com.example.data.NetworkMode, String, Boolean, Boolean, () -> Unit) -> Unit,
    onToggleUserActive: (AdminUserItem) -> Unit,
    onResetUserUsage: (AdminUserItem) -> Unit,
    onDeleteUser: (String, () -> Unit) -> Unit,
    onSendGift: (String, String, String, String, Double, Long, Double, () -> Unit) -> Unit,
    onDeleteGift: (AdminGiftItem) -> Unit,
    onSaveAppConfig: (AdminAppConfig) -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showAddUserDialog by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<AdminUserItem?>(null) }
    var deletingUser by remember { mutableStateOf<AdminUserItem?>(null) }
    var showSendGiftDialog by remember { mutableStateOf(false) }

    val filteredUsers = remember(state.users, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) state.users else state.users.filter { it.username.lowercase(Locale.ROOT).contains(q) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = { showAddUserDialog = true },
                    containerColor = GigatakCrimson,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("admin_add_user_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "إضافة مستخدم")
                }
            } else if (selectedTab == 1) {
                FloatingActionButton(
                    onClick = { showSendGiftDialog = true },
                    containerColor = GigatakCrimson,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("admin_send_gift_fab")
                ) {
                    Icon(Icons.Rounded.CardGiftcard, contentDescription = "إرسال هدية")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            Surface(color = GigatakCrimson, contentColor = Color.White) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.testTag("admin_close_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "العودة للتطبيق",
                                tint = Color.White
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "لوحة الإدارة",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            if (state.adminEmail.isNotBlank()) {
                                Text(
                                    text = state.adminEmail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.82f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = onRefresh, modifier = Modifier.testTag("admin_refresh_button")) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "تحديث", tint = Color.White)
                        }
                        IconButton(onClick = onLogout, modifier = Modifier.testTag("admin_logout_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "تسجيل خروج الإدارة",
                                tint = Color.White
                            )
                        }
                    }

                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = GigatakCrimson,
                        contentColor = Color.White,
                        indicator = { positions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(positions[selectedTab]),
                                color = Color.White
                            )
                        }
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("المستخدمون (${state.users.size})", fontWeight = FontWeight.Bold) }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("الهدايا (${state.gifts.size})", fontWeight = FontWeight.Bold) }
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text("التحديث", fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }

            if (state.isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = GigatakCrimson
                )
            }

            state.feedbackMessage?.let { msg ->
                Surface(
                    color = if (state.feedbackIsError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        Color(0xFFE7F6EC)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            color = if (state.feedbackIsError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                Color(0xFF14532D)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearFeedback) {
                            Text("إغلاق")
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> AdminUsersTabContent(
                    users = filteredUsers,
                    allUsers = state.users,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    isBusy = state.isActionBusy,
                    onEdit = { editingUser = it },
                    onToggleActive = onToggleUserActive,
                    onResetUsage = onResetUserUsage,
                    onDelete = { deletingUser = it }
                )

                1 -> AdminGiftsTabContent(
                    gifts = state.gifts,
                    isBusy = state.isActionBusy,
                    onDelete = onDeleteGift
                )

                else -> AdminAppConfigTabContent(
                    config = state.appConfig,
                    usernames = state.users.map { it.username },
                    isBusy = state.isActionBusy,
                    onSave = onSaveAppConfig
                )
            }
        }
    }

    if (showAddUserDialog) {
        AddUserAdminDialog(
            isBusy = state.isActionBusy,
            onConfirm = { username, password, quotaGb, speed, mode, pin ->
                onCreateUser(username, password, quotaGb, speed, mode, pin) {
                    showAddUserDialog = false
                }
            },
            onDismiss = { showAddUserDialog = false }
        )
    }

    editingUser?.let { target ->
        EditUserAdminDialog(
            user = target,
            isBusy = state.isActionBusy,
            onConfirm = { password, quotaMb, speed, mode, pin, paused, active ->
                onUpdateUser(target.username, password, quotaMb, speed, mode, pin, paused, active) {
                    editingUser = null
                }
            },
            onDismiss = { editingUser = null }
        )
    }

    deletingUser?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!state.isActionBusy) deletingUser = null },
            title = { Text("حذف المستخدم", fontWeight = FontWeight.Bold) },
            text = { Text("هل أنت متأكد من حذف الحساب «${target.username}» نهائياً؟") },
            confirmButton = {
                Button(
                    enabled = !state.isActionBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        onDeleteUser(target.username) { deletingUser = null }
                    }
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !state.isActionBusy,
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { deletingUser = null }
                ) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showSendGiftDialog) {
        SendGiftAdminDialog(
            usernames = state.users.map { it.username },
            isBusy = state.isActionBusy,
            onConfirm = { targetType, targetUser, title, occasion, quotaMb, claimMins, usageHrs ->
                onSendGift(targetType, targetUser, title, occasion, quotaMb, claimMins, usageHrs) {
                    showSendGiftDialog = false
                }
            },
            onDismiss = { showSendGiftDialog = false }
        )
    }
}

@Composable
private fun AdminUsersTabContent(
    users: List<AdminUserItem>,
    allUsers: List<AdminUserItem>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    isBusy: Boolean,
    onEdit: (AdminUserItem) -> Unit,
    onToggleActive: (AdminUserItem) -> Unit,
    onResetUsage: (AdminUserItem) -> Unit,
    onDelete: (AdminUserItem) -> Unit
) {
    val activeCount = allUsers.count { it.isActive && !it.selfPaused && !it.isExhausted }
    val pausedOrExhausted = allUsers.count { !it.isActive || it.selfPaused || it.isExhausted }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatChipCard("الإجمالي", allUsers.size.toString(), GigatakCrimson, Modifier.weight(1f))
                StatChipCard("نشط", activeCount.toString(), Color(0xFF15803D), Modifier.weight(1f))
                StatChipCard("متوقف/منتهي", pausedOrExhausted.toString(), Color(0xFFB45309), Modifier.weight(1f))
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("ابحث باسم المستخدم...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (users.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (allUsers.isEmpty()) "لا يوجد مستخدمون بعد." else "لا توجد نتائج مطابقة.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(users, key = { it.username }) { user ->
                AdminUserCard(
                    user = user,
                    isBusy = isBusy,
                    onEdit = { onEdit(user) },
                    onToggleActive = { onToggleActive(user) },
                    onResetUsage = { onResetUsage(user) },
                    onDelete = { onDelete(user) }
                )
            }
        }
    }
}

@Composable
private fun StatChipCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AdminUserCard(
    user: AdminUserItem,
    isBusy: Boolean,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onResetUsage: () -> Unit,
    onDelete: () -> Unit
) {
    val ratio = if (user.quotaLimitMb > 0L) {
        (user.usedMb / user.quotaLimitMb.toDouble()).toFloat().coerceIn(0f, 1f)
    } else 0f
    val statusText: String
    val statusColor: Color
    when {
        !user.isActive -> {
            statusText = "حساب موقوف"
            statusColor = MaterialTheme.colorScheme.error
        }
        user.selfPaused -> {
            statusText = "إيقاف مؤقت"
            statusColor = Color(0xFFB45309)
        }
        user.isExhausted -> {
            statusText = "نفدت الباقة"
            statusColor = MaterialTheme.colorScheme.error
        }
        else -> {
            statusText = "نشط"
            statusColor = Color(0xFF15803D)
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${user.networkMode.shortLabel()} • ${
                            if (user.speedLimitKbps > 0) "${user.speedLimitKbps} Kbps" else "سرعة مفتوحة"
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "المستهلك: ${formatMbSummary(user.usedMb)}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = "الإجمالي: ${formatMbSummary(user.quotaLimitMb.toDouble())}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { ratio },
                    color = if (ratio >= 0.9f) MaterialTheme.colorScheme.error else Color(0xFF2760EA),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(enabled = !isBusy, onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("تعديل")
                }
                TextButton(enabled = !isBusy, onClick = onResetUsage, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("تصفير")
                }
                IconButton(enabled = !isBusy, onClick = onToggleActive) {
                    Icon(
                        imageVector = if (user.isActive) Icons.Rounded.PauseCircle else Icons.Rounded.PlayCircle,
                        contentDescription = if (user.isActive) "إيقاف الحساب" else "تفعيل الحساب",
                        tint = if (user.isActive) Color(0xFFB45309) else Color(0xFF15803D)
                    )
                }
                IconButton(enabled = !isBusy, onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "حذف المستخدم",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminGiftsTabContent(
    gifts: List<AdminGiftItem>,
    isBusy: Boolean,
    onDelete: (AdminGiftItem) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (gifts.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "لا توجد هدايا مرسلة حالياً. اضغط على زر الهدية لإرسال هدية جديدة.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(gifts, key = { it.id }) { gift ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = gift.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (gift.targetType == "all") {
                                        "للجميع (${gift.recipientUsernames.size})"
                                    } else {
                                        "للمستخدم @${gift.targetUser}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = GigatakCrimson.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = formatMbSummary(gift.quotaMb),
                                    color = GigatakCrimson,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (gift.occasionMessage.isNotBlank()) {
                            Text(
                                text = gift.occasionMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "استلام: ${gift.claimDurationMinutes} د • صلاحية: ${gift.usageDurationHours} س",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                enabled = !isBusy,
                                onClick = { onDelete(gift) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(4.dp))
                                Text("حذف", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminAppConfigTabContent(
    config: AdminAppConfig,
    usernames: List<String>,
    isBusy: Boolean,
    onSave: (AdminAppConfig) -> Unit
) {
    var versionCode by remember(config) { mutableStateOf(config.latestVersionCode.toString()) }
    var versionName by remember(config) { mutableStateOf(config.latestVersionName) }
    var apkUrl by remember(config) { mutableStateOf(config.apkUrl) }
    var apkSizeMb by remember(config) { mutableStateOf(config.apkSizeMb.toString()) }
    var forceUpdate by remember(config) { mutableStateOf(config.forceUpdate) }
    var notes by remember(config) { mutableStateOf(config.updateNotes) }
    var targetType by remember(config) { mutableStateOf(if (config.targetType == "user") "user" else "all") }
    var targetUser by remember(config) {
        mutableStateOf(config.targetUser.ifBlank { usernames.firstOrNull().orEmpty() })
    }
    var hideAfterHoursText by remember(config) {
        mutableStateOf(
            if (config.hideAfterHours > 0.0) {
                if (config.hideAfterHours % 1.0 == 0.0) config.hideAfterHours.toInt().toString()
                else config.hideAfterHours.toString()
            } else "0"
        )
    }

    LaunchedEffect(config) {
        versionCode = config.latestVersionCode.toString()
        versionName = config.latestVersionName
        apkUrl = config.apkUrl
        apkSizeMb = config.apkSizeMb.toString()
        forceUpdate = config.forceUpdate
        notes = config.updateNotes
        targetType = if (config.targetType == "user") "user" else "all"
        targetUser = config.targetUser.ifBlank { usernames.firstOrNull().orEmpty() }
        hideAfterHoursText = if (config.hideAfterHours > 0.0) {
            if (config.hideAfterHours % 1.0 == 0.0) config.hideAfterHours.toInt().toString()
            else config.hideAfterHours.toString()
        } else "0"
    }

    val presetHours = remember {
        listOf(
            0 to "بدون انتهاء",
            1 to "ساعة",
            6 to "6 ساعات",
            12 to "12 ساعة",
            24 to "يوم",
            72 to "3 أيام",
            168 to "أسبوع"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = GigatakCrimson)
                    Text(
                        text = "إعدادات التحديث التلقائي (app_config)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = versionCode,
                        onValueChange = { versionCode = it },
                        label = { Text("رقم الإصدار") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = versionName,
                        onValueChange = { versionName = it },
                        label = { Text("اسم الإصدار") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = apkUrl,
                    onValueChange = { apkUrl = it },
                    label = { Text("رابط APK (https://...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = apkSizeMb,
                    onValueChange = { apkSizeMb = it },
                    label = { Text("حجم الملف (MB)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات التحديث") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Target Audience Selector (All vs Specific User)
                Text(
                    text = "الفئة المستهدفة بالتحديث",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = targetType == "all",
                        onClick = { targetType = "all" },
                        label = { Text("جميع المستخدمين") },
                        modifier = Modifier.testTag("cfg_target_all_chip")
                    )
                    FilterChip(
                        selected = targetType == "user",
                        onClick = { targetType = "user" },
                        label = { Text("مستخدم محدد") },
                        modifier = Modifier.testTag("cfg_target_user_chip")
                    )
                }

                if (targetType == "user") {
                    if (usernames.isEmpty()) {
                        Text(
                            text = "لا يوجد مستخدمون مسجّلون حالياً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            usernames.forEach { uname ->
                                FilterChip(
                                    selected = targetUser == uname,
                                    onClick = { targetUser = uname },
                                    label = { Text("@$uname") }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Auto-Hide Deadline Selector
                Text(
                    text = "إخفاء إشعار التحديث تلقائياً بعد (ساعات)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "لو المستخدم لم يحدّث خلال المدة المحددة، سيختفي الإشعار تلقائياً (0 = لا يختفي أبداً).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val currentHours = hideAfterHoursText.trim().toDoubleOrNull() ?: 0.0
                    presetHours.forEach { (hrs, label) ->
                        FilterChip(
                            selected = currentHours == hrs.toDouble(),
                            onClick = { hideAfterHoursText = hrs.toString() },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = hideAfterHoursText,
                    onValueChange = { hideAfterHoursText = it },
                    label = { Text("مدة مخصصة بالساعات (0 = بدون انتهاء)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cfg_hide_after_hours_input")
                )

                if (config.expiresAt > 0L) {
                    val formattedExpiry = remember(config.expiresAt) {
                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                            .format(Date(config.expiresAt))
                    }
                    val expiredNow = System.currentTimeMillis() >= config.expiresAt
                    Text(
                        text = if (expiredNow) {
                            "الحالة الحالية: انتهت مدة الإشعار ($formattedExpiry) ومخفي عن المستخدمين."
                        } else {
                            "الحالة الحالية: سيختفي الإشعار تلقائياً في $formattedExpiry"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (expiredNow) Color(0xFFB45309) else Color(0xFF15803D)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("تحديث إجباري", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = forceUpdate, onCheckedChange = { forceUpdate = it })
                }

                OutlinedButton(
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("cfg_save_button"),
                    onClick = {
                        val hours = hideAfterHoursText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        val resolvedExpiresAt = if (hours > 0.0) {
                            System.currentTimeMillis() + (hours * 3_600_000.0).toLong()
                        } else {
                            0L
                        }
                        onSave(
                            AdminAppConfig(
                                latestVersionCode = versionCode.trim().toIntOrNull() ?: 0,
                                latestVersionName = versionName.trim(),
                                apkUrl = apkUrl.trim(),
                                apkSizeMb = apkSizeMb.trim().toDoubleOrNull() ?: 0.0,
                                forceUpdate = forceUpdate,
                                updateNotes = notes.trim(),
                                targetType = targetType,
                                targetUser = if (targetType == "user") targetUser.trim() else "",
                                expiresAt = resolvedExpiresAt,
                                hideAfterHours = hours
                            )
                        )
                    }
                ) {
                    Text(
                        text = if (isBusy) "جاري النشر..." else "نشر إعدادات التحديث",
                        fontWeight = FontWeight.Bold,
                        color = GigatakCrimson
                    )
                }
            }
        }
    }
}

private fun formatMbSummary(mb: Double): String {
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.0f MB", mb)
    }
}
