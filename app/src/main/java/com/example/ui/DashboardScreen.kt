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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AppBlocking
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.material3.DrawerDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppThemePreset
import com.example.data.BlockReason
import com.example.data.DataFormatter
import com.example.data.NetworkMode
import com.example.data.QuotaGaugeStyle
import com.example.data.QuotaStatusSnapshot
import com.example.data.UserGift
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
    HOME("الرئيسية", "ملخص الباقة والحالة", Icons.Rounded.Shield, "drawer_home"),
    GIFTS("الهدايا", "هدايا الباقة والمناسبات", Icons.Rounded.CardGiftcard, "drawer_gifts"),
    SELF_PAUSE("إيقاف النت", "قطع مؤقت للإنترنت", Icons.Rounded.PauseCircle, "drawer_self_pause"),
    APP_QUOTAS("حصص التطبيقات", "حدود الاستهلاك لكل تطبيق", Icons.Rounded.AppBlocking, "drawer_app_quotas"),
    QUOTA_TRANSFER("تحويل الجيجات", "إرسال رصيد لحساب عائلي", Icons.Rounded.SwapHoriz, "drawer_quota_transfer"),
    NETWORK_MODE("إعدادات الشبكة", "الواي فاي والبيانات", Icons.Rounded.Wifi, "drawer_network_mode"),
    TOP_APPS("التطبيقات المستهلكة", "أعلى التطبيقات استهلاكاً", Icons.Rounded.DataUsage, "drawer_top_apps"),
    BLOCKED_APPS("التطبيقات المحظورة", "التطبيقات والمواقع الممنوعة", Icons.Rounded.Block, "drawer_blocked_apps"),
    SETTINGS("الإعدادات", "المظهر والحماية", Icons.Rounded.Settings, "drawer_settings")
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
    onLogout: () -> Unit
) {
    var selectedSection by rememberSaveable { mutableStateOf(DashboardSection.HOME) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(selectedSection) {
        if (selectedSection == DashboardSection.QUOTA_TRANSFER) {
            onRefreshTransferTargets()
        }
    }

    BackHandler(enabled = drawerState.isOpen || selectedSection != DashboardSection.HOME) {
        if (drawerState.isOpen) {
            coroutineScope.launch { drawerState.close() }
        } else {
            selectedSection = DashboardSection.HOME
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

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerContentColor = MaterialTheme.colorScheme.onSurface,
                windowInsets = DrawerDefaults.windowInsets,
                modifier = Modifier.width(304.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Drawer Account Summary Header
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = statusColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.32f)),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Security,
                                            contentDescription = null,
                                            tint = statusColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "جيجاتك • ${snapshot.username}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = statusShortText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = statusColor
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                            Text(
                                text = "المتبقي: ${DataFormatter.formatBytes(snapshot.remainingBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (snapshot.activeGiftRemainingMb > 0.0) {
                                Text(
                                    text = "رصيد الهدايا: +${DataFormatter.formatMbDouble(snapshot.activeGiftRemainingMb)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }

                    // All Drawer Sections
                    DashboardSection.entries.forEach { section ->
                        val isSelected = selectedSection == section
                        val badgeLabel = when (section) {
                            DashboardSection.GIFTS -> when {
                                snapshot.unclaimedGiftsCount > 0 -> "${snapshot.unclaimedGiftsCount} جديدة"
                                snapshot.activeGiftRemainingMb > 0.0 -> "نشط"
                                else -> null
                            }
                            DashboardSection.SELF_PAUSE -> if (snapshot.isSelfPaused) "نشط" else null
                            DashboardSection.APP_QUOTAS -> snapshot.appQuotas.size.takeIf { it > 0 }?.toString()
                            DashboardSection.TOP_APPS -> snapshot.topApps.size.takeIf { it > 0 }?.toString()
                            DashboardSection.BLOCKED_APPS -> snapshot.effectiveBlockedPackages.size.takeIf { it > 0 }?.toString()
                            else -> null
                        }
                        val isAlertBadge = section == DashboardSection.SELF_PAUSE ||
                            section == DashboardSection.BLOCKED_APPS ||
                            (section == DashboardSection.GIFTS && snapshot.unclaimedGiftsCount > 0)

                        NavigationDrawerItem(
                            selected = isSelected,
                            onClick = {
                                selectedSection = section
                                coroutineScope.launch { drawerState.close() }
                            },
                            icon = {
                                Icon(
                                    imageVector = section.icon,
                                    contentDescription = null
                                )
                            },
                            label = {
                                Column {
                                    Text(
                                        text = section.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = section.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            badge = if (badgeLabel != null) {
                                {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isAlertBadge) {
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                        }
                                    ) {
                                        Text(
                                            text = badgeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isAlertBadge) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.testTag(section.testTag)
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f, fill = true))

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )

                    NavigationDrawerItem(
                        selected = false,
                        onClick = {
                            coroutineScope.launch { drawerState.close() }
                            onLogout()
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        label = {
                            Text(
                                text = "تسجيل الخروج",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("logout_button")
                    )
                }
            }
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        top = contentPadding.calculateTopPadding() + 12.dp,
                        start = 16.dp,
                        end = 16.dp,
                        bottom = contentPadding.calculateBottomPadding() + 20.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Clean Top Header Bar with 3-Line Menu (☰) Button
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { coroutineScope.launch { drawerState.open() } },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("drawer_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "فتح القائمة",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedSection == DashboardSection.HOME) {
                                    snapshot.username
                                } else {
                                    selectedSection.title
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Text(
                                    text = if (selectedSection == DashboardSection.HOME) {
                                        statusShortText
                                    } else {
                                        "${snapshot.username} • $statusShortText"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = statusColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = statusColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.30f)),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (snapshot.shouldBlockTraffic) {
                                        Icons.Rounded.Block
                                    } else {
                                        Icons.Rounded.Security
                                    },
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Active Drawer Section Content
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
                                onOpenGiftsSection = { selectedSection = DashboardSection.GIFTS },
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
                                onOpenVpnSettings = onOpenVpnSettings
                            )
                        }
                    }
                }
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
private fun HomeDashboardTab(
    snapshot: QuotaStatusSnapshot,
    notificationsGranted: Boolean,
    quotaGaugeStyle: QuotaGaugeStyle,
    statusColor: Color,
    onOpenGiftsSection: () -> Unit,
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

        // Default Circular Meter OR Remaining Quota Bar (remaining_bar)
        QuotaHeroCard(
            snapshot = snapshot,
            gaugeStyle = quotaGaugeStyle,
            statusColor = statusColor
        )

        AnimatedVisibility(
            visible = snapshot.unclaimedGiftsCount > 0 || snapshot.activeGiftRemainingMb > 0.0,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            val hasUnclaimed = snapshot.unclaimedGiftsCount > 0
            Surface(
                onClick = onOpenGiftsSection,
                shape = RoundedCornerShape(18.dp),
                color = if (hasUnclaimed) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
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
                        .padding(horizontal = 14.dp, vertical = 12.dp),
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
                        modifier = Modifier.size(40.dp)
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

        // Compact Live Sync Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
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
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sync_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = "مزامنة الآن",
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
                    icon = Icons.Rounded.CloudDone,
                    title = "حالة المزامنة",
                    value = "${snapshot.syncStatusMessage.ifBlank { "كل 15 ثانية + تحديث فوري" }} ($syncTimeLabel)",
                    tint = MaterialTheme.colorScheme.primary
                )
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
            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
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
                    color = accentColor.copy(alpha = 0.12f),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(17.dp)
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
            color = tint.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.24f)),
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
