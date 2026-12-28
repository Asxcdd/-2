package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DataFormatter
import com.example.data.QuotaGaugeStyle
import com.example.data.QuotaStatusSnapshot
import com.example.ui.theme.GigatakCrimson
import com.example.ui.theme.GigatakRedTintLight
import com.example.ui.theme.QuotaRemainingPillBgLight
import com.example.ui.theme.QuotaRemainingPillTextLight
import com.example.ui.theme.QuotaRingBlue
import com.example.ui.theme.QuotaRingTrackLight
import kotlin.math.roundToInt

@Composable
fun QuotaHeroCard(
    snapshot: QuotaStatusSnapshot,
    gaugeStyle: QuotaGaugeStyle,
    statusColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedUsedFraction by animateFloatAsState(
        targetValue = snapshot.usageFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "quota_hero_used_fraction"
    )
    val animatedRemainingFraction = if (snapshot.shouldBlockTraffic) {
        0f
    } else {
        (1f - animatedUsedFraction).coerceIn(0f, 1f)
    }

    val remainingDisplay = if (snapshot.shouldBlockTraffic) {
        "0 ميجابايت"
    } else {
        DataFormatter.formatBytes(snapshot.totalEffectiveRemainingBytes)
    }
    val usedDisplay = DataFormatter.formatBytes(snapshot.usedBytes)
    val totalDisplay = DataFormatter.formatMb(snapshot.quotaLimitMb)
    val usedPercent = (snapshot.usageFraction * 100f).roundToInt().coerceIn(0, 100)
    val remainingPercent = if (snapshot.shouldBlockTraffic) {
        0
    } else {
        (100 - usedPercent).coerceIn(0, 100)
    }

    val ringColor = when {
        snapshot.shouldBlockTraffic -> GigatakCrimson
        snapshot.usageFraction >= 0.90f -> MaterialTheme.colorScheme.tertiary
        else -> QuotaRingBlue
    }
    val pillBg = if (snapshot.shouldBlockTraffic) GigatakRedTintLight else QuotaRemainingPillBgLight
    val pillText = if (snapshot.shouldBlockTraffic) GigatakCrimson else QuotaRemainingPillTextLight

    // Switchable Quota View: Minimal Circular Ring (matching Mockup 1) OR Remaining Bar
    AnimatedContent(
        targetState = gaugeStyle,
        transitionSpec = {
            fadeIn(tween(200)) togetherWith fadeOut(tween(150))
        },
        label = "quota_display_style_switch",
        modifier = modifier.fillMaxWidth()
    ) { activeStyle ->
        when (activeStyle) {
            QuotaGaugeStyle.DEFAULT -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                DefaultQuotaMeter(
                    usedFraction = animatedUsedFraction,
                    usedLabel = usedDisplay,
                    totalLabel = totalDisplay,
                    ringColor = ringColor
                )

                // Signature soft remaining pill directly below the ring
                Surface(
                    shape = RoundedCornerShape(50),
                    color = pillBg
                ) {
                    Text(
                        text = if (snapshot.shouldBlockTraffic) {
                            when (snapshot.blockReason) {
                                com.example.data.BlockReason.SELF_PAUSED -> "الإنترنت متوقف مؤقتاً"
                                com.example.data.BlockReason.ACCOUNT_DISABLED -> "الحساب موقوف من الإدارة"
                                else -> "متبقي 0 ميجابايت (0%)"
                            }
                        } else {
                            "متبقي $remainingDisplay ($remainingPercent%)"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = pillText,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
                    )
                }

                // Subtle compact status hint only when special state is active
                if (snapshot.activeGiftRemainingBytes > 0L && snapshot.remainingBytes <= 0L) {
                    Text(
                        text = "يعمل برصيد الهدايا النشط: ${DataFormatter.formatMbDouble(snapshot.activeGiftRemainingMb)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (snapshot.speedLimitKbps > 0L) {
                    Text(
                        text = "السرعة محددة حالياً (${snapshot.speedLimitKbps} ك.بت/ث)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            QuotaGaugeStyle.REMAINING_BAR -> Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    RemainingBarQuotaMeter(
                        remainingFraction = animatedRemainingFraction,
                        remainingLabel = remainingDisplay,
                        remainingMb = if (snapshot.shouldBlockTraffic) 0L else snapshot.remainingMb,
                        quotaLimitMb = snapshot.quotaLimitMb,
                        usedLabel = usedDisplay,
                        remainingPercent = remainingPercent,
                        usedPercent = usedPercent,
                        statusColor = statusColor
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeroTelemetryTile(
                            label = "الاستهلاك الحالي",
                            value = usedDisplay,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        HeroTelemetryTile(
                            label = "الحد الأقصى",
                            value = totalDisplay,
                            accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        HeroTelemetryTile(
                            label = "المتبقي",
                            value = remainingDisplay,
                            accentColor = statusColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DefaultQuotaMeter(
    usedFraction: Float,
    usedLabel: String,
    totalLabel: String,
    ringColor: Color
) {
    val trackColor = QuotaRingTrackLight

    Box(
        modifier = Modifier.size(284.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 19.dp.toPx()
            val inset = strokeWidth / 2f + 6.dp.toPx()
            val diameter = size.minDimension - inset * 2f
            val topLeft = Offset(inset, inset)
            val arcSize = Size(diameter, diameter)
            val startDeg = -90f
            val activeSweep = (360f * usedFraction).coerceIn(0f, 360f)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            if (activeSweep > 1f) {
                drawArc(
                    color = ringColor,
                    startAngle = startDeg,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Text(
                text = "المستهلك",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Normal
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = usedLabel,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "من إجمالي $totalLabel",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun RemainingBarQuotaMeter(
    remainingFraction: Float,
    remainingLabel: String,
    remainingMb: Long,
    quotaLimitMb: Long,
    usedLabel: String,
    remainingPercent: Int,
    usedPercent: Int,
    statusColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "المتبقي من الباقة",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = remainingLabel,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "من أصل ${DataFormatter.formatMb(quotaLimitMb)} ($remainingMb / $quotaLimitMb ميجابايت)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = statusColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.30f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "$remainingPercent%",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                    Text(
                        text = "متبقي",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                }
            }
        }

        // Clean Remaining Quota Horizontal Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(8.dp)
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(remainingFraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(statusColor)
            )
        }

        // Aligned Tabular Legend Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = "المتاح: $remainingPercent%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "المستهلك: $usedLabel ($usedPercent%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outline)
                )
            }
        }
    }
}

@Composable
fun MiniQuotaStylePreview(
    style: QuotaGaugeStyle,
    accentColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(44.dp)) {
        when (style) {
            QuotaGaugeStyle.DEFAULT -> {
                val stroke = 4.5.dp.toPx()
                val pad = stroke / 2f + 4.dp.toPx()
                val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                drawArc(
                    color = trackColor,
                    startAngle = 140f,
                    sweepAngle = 260f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = accentColor,
                    startAngle = 140f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }

            QuotaGaugeStyle.REMAINING_BAR -> {
                val padX = 4.dp.toPx()
                val barWidth = size.width - padX * 2f
                val barHeight = 9.dp.toPx()
                val barY = (size.height - barHeight) / 2f
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(padX, barY),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(padX, barY),
                    size = Size(barWidth * 0.68f, barHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun HeroTelemetryTile(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor.takeIf { it != MaterialTheme.colorScheme.onSurfaceVariant }
                    ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    }
}
