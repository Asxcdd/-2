package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.rounded.AppBlocking
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppThemePreset
import com.example.data.BlockReason
import com.example.data.DataFormatter
import com.example.data.NetworkMode
import com.example.data.QuotaGaugeStyle
import com.example.data.QuotaStatusSnapshot
import com.example.data.UserGift
import com.example.ui.theme.GigatakCrimson
import com.example.ui.theme.GigatakRedTintLight
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DashboardSection(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val testTag: String
) {
    HOME("الرئيسية", "ملخص الباقة والحالة", Icons.Outlined.Home, "drawer_home"),
    GIFTS("الهدايا", "هدايا الباقة والمناسبات", Icons.Outlined.CardGiftcard, "drawer_gifts"),
    SELF_PAUSE("إيقاف النت", "قطع مؤقت للإنترنت", Icons.Outlined.WifiOff, "drawer_self_pause"),
    APP_QUOTAS("حصص التطبيقات", "حدود الاستهلاك لكل تطبيق", Icons.Outlined.GridView, "drawer_app_quotas"),
    QUOTA_TRANSFER("تحويل الجيجات", "إرسال رصيد لحساب عائلي", Icons.Outlined.SwapHoriz, "drawer_quota_transfer"),
    NETWORK_MODE("إعدادات الشبكة", "الواي فاي والبيانات", Icons.Outlined.Router, "drawer_network_mode"),
    TOP_APPS("التطبيقات المستهلكة", "أعلى التطبيقات استهلاكاً", Icons.Outlined.DataUsage, "drawer_top_apps"),
    BLOCKED_APPS("التطبيقات المحظورة", "التطبيقات والمواقع الممنوعة", Icons.Outlined.Block, "drawer_blocked_apps"),
    SETTINGS("الإعدادات", "المظهر والحماية", Icons.Outlined.Settings, "drawer_settings")
}

@Composable
fun DashboardScreen(
    snapshot: QuotaStatusSnapshot,
    notificationsGranted: Boolean,
    themePreset: AppThemePreset,
    quotaGaugeStyle: QuotaGaugeStyle,
    transferState: TransferUiState,
    giftClaimState: GiftClaimUiState,
    contentPadding: PaddingValues,
    onSelectThemePreset: (AppThemePreset) -> Unit,
    onSelectQuotaGaugeStyle: (QuotaGaugeStyle) -> Unit,
    onSelectNetworkMode: (NetworkMode) -> Unit,
    onToggleSelfPause: (pause: Boolean) -> Unit,
    onUpsertAppQuota: (packageName: String, appName: String, quotaMb: Double) -> Unit,
    onDeleteAppQuota: (packageName: String) -> Unit,
    onUpdateAdminPin: (String) -> Unit,
    onRequestAdminAction: (description: String, onAllowed: () -> Unit) -> Unit,
    onRefreshTransferTargets: () -> Unit,
    onTransferQuota: (targetUsername: String, amountInput: String) -> Unit,
    onClearTransferFeedback: () -> Unit,
    onClaimGift: (UserGift) -> Unit,
    onRefreshExpiredGifts: () -> Unit,
    onDismissGiftReveal: () -> Unit,
    onClearGiftError: () -> Unit,
    onRequestVpnPermission: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenVpnSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onLogout: () -> Unit,
    onOpenAdminPortal: () -> Unit = {}
) {
    var selectedSection by rememberSaveable { mutableStateOf(DashboardSection.HOME) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(selectedSection) {
        if (selectedSection == DashboardSection.QUOTA_TRANSFER) {
            onRefreshTransferTargets()
        }
    }

    val targetStatusColor = when {
        snapshot.shouldBlockTraffic -> MaterialTheme.colorScheme.error
        snapshot.isBypassedByNetworkMode -> MaterialTheme.colorScheme.secondary
        snapshot.usageFraction >= 0.8f -> MaterialTheme.colorScheme.tertiary
        snapshot.isTrackedNetworkConnected -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    val statusColor by animateColorAsState(
        targetValue = targetStatusColor,
        animationSpec = tween(durationMillis = 250),
        label = "status_color_morph"
    )

    val statusShortText = when {
        snapshot.blockReason == BlockReason.SELF_PAUSED -> "إيقاف ذاتي نشط"
        snapshot.shouldBlockTraffic -> "الإنترنت متوقف"
        snapshot.isBypassedByNetworkMode -> "تجاوز (${snapshot.networkMode.labelAr})"
        else -> "متصل ويعمل"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val usePermanentSidebar = maxWidth >= 840.dp

        BackHandler(
            enabled = (!usePermanentSidebar && drawerState.isOpen) || selectedSection != DashboardSection.HOME
        ) {
            if (!usePermanentSidebar && drawerState.isOpen) {
                coroutineScope.launch { drawerState.close() }
            } else {
                selectedSection = DashboardSection.HOME
            }
        }

        val sidebarContent: @Composable (showCloseButton: Boolean, onClose: () -> Unit) -> Unit =
            { showCloseButton, onClose ->
                GigatakNavigationContent(
                    snapshot = snapshot,
                    selectedSection = selectedSection,
                    showCloseButton = showCloseButton,
                    onCloseDrawer = onClose,
                    onSelectSection = { section ->
                        selectedSection = section
                        onClose()
                    },
                    onLogout = {
                        onClose()
                        onLogout()
                    }
                )
            }

        val mainContent: @Composable (showMenuButton: Boolean) -> Unit = { showMenuButton ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                // Full-bleed Solid Red Top App Bar matching Mockup 1
                Surface(
                    color = GigatakCrimson,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(62.dp)
                            .padding(horizontal = 8.dp)
                    ) {
                        if (showMenuButton) {
                            IconButton(
                                onClick = { coroutineScope.launch { drawerState.open() } },
                                modifier = Modifier
                                    .size(48.dp)
                                    .align(Alignment.CenterStart)
                                    .testTag("drawer_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = "فتح القائمة",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        Text(
                            text = if (selectedSection == DashboardSection.HOME) {
                                "جيجاتك"
                            } else {
                                selectedSection.title
                            },
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.Center)
                        )

                        IconButton(
                            onClick = onSyncNow,
                            modifier = Modifier
                                .size(48.dp)
                                .align(Alignment.CenterEnd)
                                .testTag("topbar_sync_button")
                        ) {
                            GigatakLogoMark(height = 30.dp)
                        }
                    }
                }

                // Scrollable Body on Pure White Canvas
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = if (usePermanentSidebar) 860.dp else 620.dp)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {

                    // Active Section Body
                    AnimatedContent(
                        targetState = selectedSection,
                        transitionSpec = {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        },
                        label = "drawer_section_transition"
                    ) { section ->
                        when (section) {
                            DashboardSection.HOME -> {
                                HomeDashboardTab(
                                    snapshot = snapshot,
                                    notificationsGranted = notificationsGranted,
                                    quotaGaugeStyle = quotaGaugeStyle,
                                    statusColor = statusColor,
                                    onNavigate = { target -> selectedSection = target },
                                    onRequestVpnPermission = onRequestVpnPermission,
                                    onRequestUsageAccess = onRequestUsageAccess,
                                    onRequestNotificationPermission = onRequestNotificationPermission,
                                    onSyncNow = onSyncNow
                                )
                            }

                            DashboardSection.GIFTS -> {
                                GiftsTabContent(
                                    snapshot = snapshot,
                                    giftClaimState = giftClaimState,
                                    onClaimGift = onClaimGift,
                                    onRefreshExpiredGifts = onRefreshExpiredGifts,
                                    onClearError = onClearGiftError
                                )
                            }

                            DashboardSection.SELF_PAUSE -> {
                                SelfPauseTabContent(
                                    snapshot = snapshot,
                                    onToggleSelfPause = onToggleSelfPause,
                                    onRequestAdminAction = onRequestAdminAction
                                )
                            }

                            DashboardSection.APP_QUOTAS -> {
                                AppQuotasTabContent(
                                    snapshot = snapshot,
                                    onUpsertAppQuota = onUpsertAppQuota,
                                    onDeleteAppQuota = onDeleteAppQuota,
                                    onRequestUsageAccess = onRequestUsageAccess,
                                    onRequestAdminAction = onRequestAdminAction
                                )
                            }

                            DashboardSection.QUOTA_TRANSFER -> {
                                QuotaTransferTabContent(
                                    snapshot = snapshot,
                                    transferState = transferState,
                                    onRefreshTargets = onRefreshTransferTargets,
                                    onSubmitTransfer = onTransferQuota,
                                    onClearFeedback = onClearTransferFeedback,
                                    onRequestAdminAction = onRequestAdminAction
                                )
                            }

                            DashboardSection.NETWORK_MODE -> {
                                NetworkModeTabContent(
                                    snapshot = snapshot,
                                    onSelectNetworkMode = onSelectNetworkMode
                                )
                            }

                            DashboardSection.TOP_APPS -> {
                                TopAppsTabContent(
                                    snapshot = snapshot,
                                    onRequestUsageAccess = onRequestUsageAccess,
                                    onSyncNow = onSyncNow
                                )
                            }

                            DashboardSection.BLOCKED_APPS -> {
                                BlockedAppsTabContent(snapshot = snapshot)
                            }

                            DashboardSection.SETTINGS -> {
                                SettingsTabContent(
                                    snapshot = snapshot,
                                    notificationsGranted = notificationsGranted,
                                    selectedTheme = themePreset,
                                    selectedGaugeStyle = quotaGaugeStyle,
                                    onSelectThemePreset = onSelectThemePreset,
                                    onSelectQuotaGaugeStyle = onSelectQuotaGaugeStyle,
                                    onRequestAdminAction = onRequestAdminAction,
                                    onUpdateAdminPin = onUpdateAdminPin,
                                    onRequestUsageAccess = onRequestUsageAccess,
                                    onRequestNotificationPermission = onRequestNotificationPermission,
                                    onOpenBatterySettings = onOpenBatterySettings,
                                    onOpenVpnSettings = onOpenVpnSettings,
                                    onOpenAdminPortal = onOpenAdminPortal
                                )
                            }
                        }
                    }
                    }
                }
            }
        }

        if (usePermanentSidebar) {
            Row(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .width(292.dp)
                        .fillMaxHeight()
                ) {
                    sidebarContent(false) {}
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Box(modifier = Modifier.weight(1f)) {
                    mainContent(false)
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface,
                        drawerContentColor = MaterialTheme.colorScheme.onSurface,
                        windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                        modifier = Modifier.width(304.dp)
                    ) {
                        sidebarContent(true) {
                            coroutineScope.launch { drawerState.close() }
                        }
                    }
                }
            ) {
                mainContent(true)
            }
        }
    }

    giftClaimState.revealedGift?.let { claimedGift ->
        GiftEnvelopeClaimDialog(
            gift = claimedGift,
            onDismiss = onDismissGiftReveal
        )
    }
}

@Composable
private fun GigatakNavigationContent(
    snapshot: QuotaStatusSnapshot,
    selectedSection: DashboardSection,
    showCloseButton: Boolean,
    onCloseDrawer: () -> Unit,
    onSelectSection: (DashboardSection) -> Unit,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Full-bleed Solid #CD2022 Red Drawer Header matching Mockup 2
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(GigatakCrimson)
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    GigatakLogoMark(height = 56.dp)
                    if (showCloseButton) {
                        IconButton(
                            onClick = onCloseDrawer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "إغلاق القائمة",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                // Account Profile Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.94f),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = Color(0xFFD0D5DD),
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = snapshot.username.ifBlank { "مستخدم جيجاتك" },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "يوزر الحساب: @${snapshot.username}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "باقة ${DataFormatter.formatMb(snapshot.quotaLimitMb)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Clean Pure-White Navigation List matching Mockup 2
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            DashboardSection.entries.forEach { section ->
                val isSelected = selectedSection == section
                val badgeLabel = when (section) {
                    DashboardSection.GIFTS -> when {
                        snapshot.unclaimedGiftsCount > 0 -> "${snapshot.unclaimedGiftsCount}"
                        snapshot.activeGiftRemainingMb > 0.0 -> "نشط"
                        else -> null
                    }
                    DashboardSection.SELF_PAUSE -> if (snapshot.isSelfPaused) "نشط" else null
                    DashboardSection.APP_QUOTAS -> snapshot.appQuotas.size.takeIf { it > 0 }?.toString()
                    DashboardSection.TOP_APPS -> snapshot.topApps.size.takeIf { it > 0 }?.toString()
                    DashboardSection.BLOCKED_APPS -> snapshot.effectiveBlockedPackages.size.takeIf { it > 0 }?.toString()
                    else -> null
                }

                NavigationDrawerItem(
                    selected = isSelected,
                    onClick = { onSelectSection(section) },
                    icon = {
                        Icon(
                            imageVector = section.icon,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    badge = if (badgeLabel != null) {
                        {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = GigatakRedTintLight
                            ) {
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = GigatakCrimson,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = GigatakRedTintLight,
                        selectedIconColor = GigatakCrimson,
                        selectedTextColor = GigatakCrimson,
                        unselectedContainerColor = Color.Transparent,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurface,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(section.testTag)
                )
            }
        }

        // Bottom Logout pinned cleanly
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            HorizontalDivider(
                modifier = Modifier.padding(bottom = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            )
            NavigationDrawerItem(
                selected = false,
                onClick = onLogout,
                icon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = GigatakCrimson,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = {
                    Text(
                        text = "تسجيل الخروج",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = GigatakCrimson
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("logout_button")
            )
        }
    }
}

@Composable
private fun HomeDashboardTab(
    snapshot: QuotaStatusSnapshot,
    notificationsGranted: Boolean,
    quotaGaugeStyle: QuotaGaugeStyle,
    statusColor: Color,
    onNavigate: (DashboardSection) -> Unit,
    onRequestVpnPermission: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSyncNow: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AnimatedVisibility(
            visible = !snapshot.vpnPermissionGranted,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            PermissionActionCard(
                icon = Icons.Rounded.VpnKey,
                title = "مطلوب موافقة الـ VPN",
                description = "اسمح بتشغيل اتصال VPN المحلي ليتمكن التطبيق من تمرير الإنترنت بالسرعة الكاملة أثناء الباقة أو حظره فور انتهائها.",
                buttonLabel = "منح موافقة الـ VPN",
                isErrorContainer = true,
                buttonTestTag = "grant_vpn_button",
                onClick = onRequestVpnPermission
            )
        }

        AnimatedVisibility(
            visible = !snapshot.hasUsageAccessPermission,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            PermissionActionCard(
                icon = Icons.Rounded.DataUsage,
                title = "صلاحية الوصول لبيانات الاستخدام",
                description = "افتح الإعدادات واختر \"جيجاتك\" ثم فعّل \"السماح بالوصول إلى بيانات الاستخدام\" لاحتساب استهلاك الواي فاي بدقة.",
                buttonLabel = "تفعيل صلاحية بيانات الاستخدام",
                isErrorContainer = false,
                buttonTestTag = "grant_usage_access_button",
                onClick = onRequestUsageAccess
            )
        }

        AnimatedVisibility(
            visible = !notificationsGranted,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            PermissionActionCard(
                icon = Icons.Rounded.NotificationsActive,
                title = "تفعيل إشعار الحالة المستمر",
                description = "اسمح بالإشعارات لعرض الرصيد المتبقي من الباقة وتنبيهات الاقتراب من الحد في شريط الإشعارات.",
                buttonLabel = "السماح بالإشعارات",
                isErrorContainer = false,
                buttonTestTag = "enable_notifications_button",
                onClick = onRequestNotificationPermission
            )
        }

        // Main Quota Hero Card
        QuotaHeroCard(
            snapshot = snapshot,
            gaugeStyle = quotaGaugeStyle,
            statusColor = statusColor
        )

        // Quick Gifts Banner
        AnimatedVisibility(
            visible = snapshot.unclaimedGiftsCount > 0 || snapshot.activeGiftRemainingMb > 0.0,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            val hasUnclaimed = snapshot.unclaimedGiftsCount > 0
            Surface(
                onClick = { onNavigate(DashboardSection.GIFTS) },
                shape = RoundedCornerShape(18.dp),
                color = if (hasUnclaimed) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.50f)
                },
                border = BorderStroke(
                    1.dp,
                    if (hasUnclaimed) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_gifts_quick_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasUnclaimed) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CardGiftcard,
                                contentDescription = null,
                                tint = if (hasUnclaimed) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.secondary
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasUnclaimed) {
                                "لديك ${snapshot.unclaimedGiftsCount} هدية متاحة للاستلام!"
                            } else {
                                "رصيد الهدايا النشط: ${DataFormatter.formatMbDouble(snapshot.activeGiftRemainingMb)}"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (hasUnclaimed) {
                                "اضغط لفتح قسم الهدايا واستلامها قبل انتهاء المهلة"
                            } else {
                                "يتم الخصم من الهدايا أولاً • اضغط للتفاصيل والعد التنازلي"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Quick Actions Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionTile(
                icon = Icons.Rounded.CardGiftcard,
                label = "الهدايا",
                badge = snapshot.unclaimedGiftsCount.takeIf { it > 0 }?.toString(),
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = { onNavigate(DashboardSection.GIFTS) },
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                icon = Icons.Rounded.PauseCircle,
                label = "إيقاف النت",
                badge = if (snapshot.isSelfPaused) "!" else null,
                accentColor = if (snapshot.isSelfPaused) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.tertiary
                },
                onClick = { onNavigate(DashboardSection.SELF_PAUSE) },
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                icon = Icons.Rounded.SwapHoriz,
                label = "تحويل",
                badge = null,
                accentColor = MaterialTheme.colorScheme.secondary,
                onClick = { onNavigate(DashboardSection.QUOTA_TRANSFER) },
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                icon = Icons.Rounded.AppBlocking,
                label = "الحصص",
                badge = snapshot.appQuotas.size.takeIf { it > 0 }?.toString(),
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = { onNavigate(DashboardSection.APP_QUOTAS) },
                modifier = Modifier.weight(1f)
            )
        }

        // Clean 2-Column Network Mode & Protection Summary
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val isNetworkUp = snapshot.isWifiConnected || snapshot.isMobileConnected
            val networkAccent = when {
                snapshot.isBypassedByNetworkMode -> MaterialTheme.colorScheme.secondary
                snapshot.isTrackedNetworkConnected -> MaterialTheme.colorScheme.secondary
                isNetworkUp -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.tertiary
            }
            val networkStatusTitle = when {
                snapshot.isWifiConnected && snapshot.isMobileConnected -> "واي فاي + بيانات"
                snapshot.isWifiConnected -> "واي فاي متصل"
                snapshot.isMobileConnected -> "بيانات الموبايل"
                else -> "غير متصل"
            }
            val networkStatusDetail = if (snapshot.isBypassedByNetworkMode) {
                "مسموح • ${snapshot.networkMode.labelAr}"
            } else {
                "الوضع: ${snapshot.networkMode.labelAr}"
            }
            BentoMiniStatusCard(
                icon = if (isNetworkUp) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                title = "الشبكة والوضع",
                status = networkStatusTitle,
                detail = networkStatusDetail,
                accentColor = networkAccent,
                modifier = Modifier.weight(1f)
            )

            val shieldAccent = when {
                snapshot.isVpnBlocking -> MaterialTheme.colorScheme.error
                snapshot.effectiveSpeedLimitKbps > 0L || snapshot.effectiveBlockedPackages.isNotEmpty() ->
                    MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.primary
            }
            BentoMiniStatusCard(
                icon = if (snapshot.isVpnBlocking) Icons.Rounded.Lock else Icons.Rounded.Shield,
                title = "حالة الحماية",
                status = when {
                    snapshot.isSelfPaused -> "إيقاف ذاتي"
                    snapshot.isVpnBlocking -> "حظر كامل نشط"
                    snapshot.isBypassedByNetworkMode -> "تجاوز وضع الشبكة"
                    snapshot.effectiveBlockedPackages.isNotEmpty() -> "حظر ${snapshot.effectiveBlockedPackages.size} تطبيق"
                    snapshot.effectiveSpeedLimitKbps > 0L -> "${snapshot.effectiveSpeedLimitKbps} ك.بت/ث"
                    else -> "حماية نشطة"
                },
                detail = when {
                    snapshot.isSelfPaused -> "الإنترنت متوقف بأمرك"
                    snapshot.isVpnBlocking -> "تم إيقاف الإنترنت"
                    snapshot.isBypassedByNetworkMode -> "الشبكة الحالية غير خاضعة"
                    snapshot.effectiveSpeedLimitKbps > 0L -> "تحديد السرعة مفعّل"
                    snapshot.effectiveBlockedPackages.isNotEmpty() -> "مع منع المواقع المرتبطة"
                    else -> "السرعة الكاملة متاحة"
                },
                accentColor = shieldAccent,
                modifier = Modifier.weight(1f)
            )
        }

        // Live Sync Card with clear error state highlighting
        val hasSyncIssue = snapshot.syncStatusMessage.contains("تعذر") ||
            snapshot.syncStatusMessage.contains("تحذير") ||
            snapshot.syncStatusMessage.contains("Permission", ignoreCase = true)
        val syncTint = if (hasSyncIssue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                1.dp,
                if (hasSyncIssue) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "المزامنة اللحظية",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "تحديث مستمر مع الخادم في الخلفية",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    OutlinedButton(
                        onClick = onSyncNow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            syncTint.copy(alpha = 0.45f)
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sync_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            tint = syncTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = "مزامنة الآن",
                            color = syncTint,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                val syncTimeLabel = if (snapshot.lastSyncEpochMs > 0L) {
                    SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                        .format(Date(snapshot.lastSyncEpochMs))
                } else {
                    "قيد الانتظار"
                }

                StatusInfoRow(
                    icon = if (hasSyncIssue) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                    title = if (hasSyncIssue) "تنبيه في المزامنة" else "حالة المزامنة",
                    value = "${snapshot.syncStatusMessage.ifBlank { "كل 15 ثانية + تحديث فوري" }} ($syncTimeLabel)",
                    tint = syncTint
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    badge: String?,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
        modifier = modifier.heightIn(min = 78.dp)
    ) {
        Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor.copy(alpha = 0.13f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!badge.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BentoMiniStatusCard(
    icon: ImageVector,
    title: String,
    status: String,
    detail: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.13f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PermissionActionCard(
    icon: ImageVector,
    title: String,
    description: String,
    buttonLabel: String,
    isErrorContainer: Boolean,
    buttonTestTag: String,
    onClick: () -> Unit
) {
    val containerColor = if (isErrorContainer) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = if (isErrorContainer) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }
    val buttonColor = if (isErrorContainer) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.tertiary
    }
    val buttonContentColor = if (isErrorContainer) {
        MaterialTheme.colorScheme.onError
    } else {
        MaterialTheme.colorScheme.onTertiary
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, buttonColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = buttonColor.copy(alpha = 0.16f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor
            )
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = buttonColor,
                    contentColor = buttonContentColor
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(buttonTestTag)
            ) {
                Text(
                    text = buttonLabel,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun StatusInfoRow(
    icon: ImageVector,
    title: String,
    value: String,
    tint: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = tint.copy(alpha = 0.13f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.25f)),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
