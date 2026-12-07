package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.DataFormatter
import com.example.data.GiftStatus
import com.example.data.GiftTimeFormatter
import com.example.data.QuotaStatusSnapshot
import com.example.data.UserGift
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun GiftsTabContent(
    snapshot: QuotaStatusSnapshot,
    giftClaimState: GiftClaimUiState,
    onClaimGift: (UserGift) -> Unit,
    onRefreshExpiredGifts: () -> Unit,
    onClearError: () -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(snapshot.userGifts) {
        nowMs = System.currentTimeMillis()
        while (true) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
            val hasExpiredPending = snapshot.userGifts.any { gift ->
                (gift.status == GiftStatus.UNCLAIMED && gift.claimExpiresAt > 0L && nowMs > gift.claimExpiresAt) ||
                    (gift.status == GiftStatus.CLAIMED && gift.quotaExpiresAt > 0L && nowMs >= gift.quotaExpiresAt)
            }
            if (hasExpiredPending) {
                onRefreshExpiredGifts()
            }
        }
    }

    val claimableGifts = snapshot.unclaimedAvailableGifts(nowMs)
    val activeGifts = snapshot.activeClaimedGifts(nowMs)
    val historyGifts = snapshot.userGifts.filterNot {
        it.isClaimable(nowMs) || it.isActiveQuota(nowMs)
    }
    val activeRemainingTotalMb = activeGifts.sumOf { it.safeRemainingMb }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Overview Header Card
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CardGiftcard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "هدايا الباقة والمناسبات",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "استلم الهدية قبل انتهاء وقت الاستلام وسيتم الخصم منها أولاً قبل باقتك.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "متاحة للاستلام",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${claimableGifts.size} هدية",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (claimableGifts.isNotEmpty()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "رصيد الهدايا النشط",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = DataFormatter.formatMbDouble(activeRemainingTotalMb),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (activeRemainingTotalMb > 0.0) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
            }
        }

        // Error Banner if claiming failed
        AnimatedVisibility(
            visible = !giftClaimState.errorMessage.isNullOrBlank(),
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(140)) + shrinkVertically()
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = giftClaimState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onClearError,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(
                            text = "إغلاق",
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // Empty State when there are no gifts at all
        if (snapshot.userGifts.isEmpty()) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CardGiftcard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Text(
                        text = "لا توجد هدايا حالياً",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "عندما يرسل مدير العائلة هدية جديدة ستظهر هنا مع تنبيه مباشر للاستلام قبل انتهاء المهلة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Section 1: Claimable Unclaimed Gifts
        if (claimableGifts.isNotEmpty()) {
            SectionLabelRow(
                title = "هدايا متاحة للاستلام الآن",
                count = claimableGifts.size,
                accentColor = MaterialTheme.colorScheme.primary
            )
            claimableGifts.forEach { gift ->
                ClaimableGiftCard(
                    gift = gift,
                    nowMs = nowMs,
                    isClaiming = giftClaimState.isClaiming,
                    onClaimClick = { onClaimGift(gift) }
                )
            }
        }

        // Section 2: Active Claimed Gifts
        if (activeGifts.isNotEmpty()) {
            SectionLabelRow(
                title = "الهدايا النشطة (الخصم التلقائي)",
                count = activeGifts.size,
                accentColor = MaterialTheme.colorScheme.secondary
            )
            activeGifts.forEach { gift ->
                ActiveGiftCard(gift = gift, nowMs = nowMs)
            }
        }

        // Section 3: Expired / Consumed History
        if (historyGifts.isNotEmpty()) {
            SectionLabelRow(
                title = "سجل الهدايا السابقة",
                count = historyGifts.size,
                accentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            historyGifts.forEach { gift ->
                HistoryGiftCard(gift = gift)
            }
        }
    }
}

@Composable
private fun SectionLabelRow(
    title: String,
    count: Int,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = accentColor.copy(alpha = 0.14f)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun ClaimableGiftCard(
    gift: UserGift,
    nowMs: Long,
    isClaiming: Boolean,
    onClaimClick: () -> Unit
) {
    val remainingToClaimMs = gift.remainingMillisToClaim(nowMs)
    val countdownLabel = GiftTimeFormatter.formatCountdown(remainingToClaimMs)
    val isUrgent = remainingToClaimMs in 1L..300_000L

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CardGiftcard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = gift.title.ifBlank { "هدية باقة" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "صالحة للاستخدام لمدة ${GiftTimeFormatter.formatHoursAr(gift.usageDurationHours)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
                ) {
                    Text(
                        text = "+${DataFormatter.formatMbDouble(gift.safeQuotaMb)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (gift.occasionMessage.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = gift.occasionMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val timerColor = if (isUrgent) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.tertiary
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HourglassBottom,
                        contentDescription = null,
                        tint = timerColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "تنتهي فرصة الاستلام خلال:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = timerColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = countdownLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = timerColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Button(
                onClick = onClaimClick,
                enabled = !isClaiming && remainingToClaimMs > 0L,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("claim_gift_button_${gift.giftId}")
            ) {
                if (isClaiming) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "جاري الاستلام...",
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "استلام الهدية الآن",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveGiftCard(
    gift: UserGift,
    nowMs: Long
) {
    val remainingFraction by animateFloatAsState(
        targetValue = gift.remainingFraction,
        animationSpec = tween(durationMillis = 280),
        label = "active_gift_progress"
    )
    val expiryCountdown = GiftTimeFormatter.formatCountdown(gift.remainingMillisToQuotaExpiry(nowMs))

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = gift.title.ifBlank { "هدية مفعّلة" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "يتم الخصم من رصيد هذه الهدية أولاً",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "نشطة",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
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

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "المتبقي: ${DataFormatter.formatMbDouble(gift.safeRemainingMb)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "من أصل ${DataFormatter.formatMbDouble(gift.safeQuotaMb)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LinearProgressIndicator(
                    progress = { remainingFraction },
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccessTime,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "تنتهي صلاحية الهدية خلال:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = expiryCountdown,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

@Composable
private fun HistoryGiftCard(gift: UserGift) {
    val (statusIcon, statusColor) = when (gift.status) {
        GiftStatus.CONSUMED -> Icons.Rounded.CheckCircle to MaterialTheme.colorScheme.secondary
        GiftStatus.EXPIRED, GiftStatus.QUOTA_EXPIRED -> Icons.Rounded.TimerOff to MaterialTheme.colorScheme.error
        GiftStatus.CLAIMED -> Icons.Rounded.MarkEmailRead to MaterialTheme.colorScheme.primary
        GiftStatus.UNCLAIMED -> Icons.Rounded.CardGiftcard to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(0.85f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = statusColor.copy(alpha = 0.12f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = gift.title.ifBlank { "هدية باقة" },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${gift.status.labelAr} • ${DataFormatter.formatMbDouble(gift.safeQuotaMb)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor
                )
            }
        }
    }
}

@Composable
fun GiftEnvelopeClaimDialog(
    gift: UserGift,
    onDismiss: () -> Unit
) {
    val flapOpenProgress = remember(gift.giftId) { Animatable(0f) }
    val cardRiseProgress = remember(gift.giftId) { Animatable(0f) }
    val sparkleProgress = remember(gift.giftId) { Animatable(0f) }

    LaunchedEffect(gift.giftId) {
        flapOpenProgress.snapTo(0f)
        cardRiseProgress.snapTo(0f)
        sparkleProgress.snapTo(0f)
        delay(120L)
        flapOpenProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
        )
        launch {
            cardRiseProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            sparkleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
            )
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val cardSurface = MaterialTheme.colorScheme.surface
    val cardOnSurface = MaterialTheme.colorScheme.onSurface

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = cardSurface,
            border = BorderStroke(1.5.dp, primaryColor.copy(alpha = 0.45f)),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("gift_envelope_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Animated Envelope ("ظرف") Graphic
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    // Subtle celebratory radial burst behind open card
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                    ) {
                        val sp = sparkleProgress.value
                        if (sp > 0.05f) {
                            val center = Offset(size.width / 2f, size.height * 0.42f)
                            val maxRadius = size.minDimension * 0.45f * sp
                            val rayCount = 10
                            for (i in 0 until rayCount) {
                                val angle = (i * (360f / rayCount)) * (Math.PI / 180.0)
                                val sx = center.x + (cos(angle) * maxRadius).toFloat()
                                val sy = center.y + (sin(angle) * maxRadius).toFloat()
                                val dotColor = when (i % 3) {
                                    0 -> primaryColor
                                    1 -> secondaryColor
                                    else -> tertiaryColor
                                }
                                drawCircle(
                                    color = dotColor.copy(alpha = (1f - sp * 0.25f).coerceIn(0f, 1f)),
                                    radius = (4.dp.toPx() * (1f - sp * 0.2f)),
                                    center = Offset(sx, sy)
                                )
                            }
                        }
                    }

                    // Rising Celebration Card emerging from inside the envelope
                    val rise = cardRiseProgress.value.coerceIn(0f, 1.15f)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = primaryColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.5.dp, primaryColor.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .offset {
                                IntOffset(
                                    x = 0,
                                    y = (-54.dp.toPx() * rise).roundToInt()
                                )
                            }
                            .scale(0.84f + 0.16f * rise.coerceIn(0f, 1f))
                            .alpha((rise * 1.4f).coerceIn(0f, 1f))
                            .padding(bottom = 18.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "مبروك كسبت 🎉",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = primaryColor
                            )
                            Text(
                                text = DataFormatter.formatMbDouble(gift.safeQuotaMb),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = cardOnSurface
                            )
                            Text(
                                text = gift.title.ifBlank { "هدية باقة" },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Envelope Body & Hinged Opening Flap ("ظرف")
                    Canvas(
                        modifier = Modifier
                            .width(210.dp)
                            .height(114.dp)
                    ) {
                        val w = size.width
                        val h = size.height
                        val flapFrac = flapOpenProgress.value.coerceIn(0f, 1f)

                        // Envelope back shadow/pocket
                        drawRoundRect(
                            color = secondaryColor.copy(alpha = 0.24f),
                            topLeft = Offset(0f, 0f),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                        )

                        // Opened flap (when flipped past mid-point, rises above top edge)
                        val flapPeakY = (h * 0.58f) * (1f - flapFrac * 2f)
                        val flapPath = Path().apply {
                            moveTo(6.dp.toPx(), 4.dp.toPx())
                            lineTo(w / 2f, flapPeakY)
                            lineTo(w - 6.dp.toPx(), 4.dp.toPx())
                            close()
                        }
                        drawPath(
                            path = flapPath,
                            color = primaryColor.copy(alpha = if (flapFrac >= 0.5f) 0.22f else 0.42f)
                        )

                        // Envelope front lower pocket triangles
                        val leftPocket = Path().apply {
                            moveTo(0f, 6.dp.toPx())
                            lineTo(w * 0.52f, h * 0.56f)
                            lineTo(0f, h - 6.dp.toPx())
                            close()
                        }
                        drawPath(leftPocket, color = primaryColor.copy(alpha = 0.28f))

                        val rightPocket = Path().apply {
                            moveTo(w, 6.dp.toPx())
                            lineTo(w * 0.48f, h * 0.56f)
                            lineTo(w, h - 6.dp.toPx())
                            close()
                        }
                        drawPath(rightPocket, color = primaryColor.copy(alpha = 0.28f))

                        val bottomPocket = Path().apply {
                            moveTo(0f, h)
                            lineTo(w / 2f, h * 0.46f)
                            lineTo(w, h)
                            close()
                        }
                        drawPath(bottomPocket, color = primaryColor.copy(alpha = 0.45f))

                        // Crisp border outline
                        drawRoundRect(
                            color = primaryColor.copy(alpha = 0.7f),
                            topLeft = Offset(0f, 0f),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                if (gift.occasionMessage.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = gift.occasionMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cardOnSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                Text(
                    text = "تمت إضافة ${DataFormatter.formatMbDouble(gift.safeQuotaMb)} إلى رصيد الهدايا لمدة ${GiftTimeFormatter.formatHoursAr(gift.usageDurationHours)}، وسيتم استهلاكها تلقائياً قبل باقتك الأساسية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("gift_envelope_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ممتاز، متابعة",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
