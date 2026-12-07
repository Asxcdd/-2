package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.QuotaStatusSnapshot

@Composable
fun SelfPauseTabContent(
    snapshot: QuotaStatusSnapshot,
    onToggleSelfPause: (pause: Boolean) -> Unit,
    onRequestAdminAction: (description: String, onAllowed: () -> Unit) -> Unit
) {
    val isPaused = snapshot.isSelfPaused
    val accentColor by animateColorAsState(
        targetValue = if (isPaused) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.secondary
        },
        animationSpec = tween(220),
        label = "self_pause_accent"
    )

    val handleAction: (Boolean) -> Unit = { desiredPause ->
        if (desiredPause) {
            onToggleSelfPause(true)
        } else {
            onRequestAdminAction(
                "أدخل رمز الحماية (PIN) لإعادة تشغيل الإنترنت وإلغاء الإيقاف المؤقت."
            ) {
                onToggleSelfPause(false)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("self_pause_card")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accentColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.32f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPaused) {
                                    Icons.Rounded.WifiOff
                                } else {
                                    Icons.Rounded.PauseCircle
                                },
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPaused) "الإنترنت متوقف حالياً" else "وضع إيقاف النت",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isPaused) {
                                "تم تفعيل الإيقاف المؤقت • جميع التطبيقات والمواقع محجوبة محلياً"
                            } else {
                                "الإنترنت يعمل وفق حدود باقتك الحالية"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Switch(
                        checked = isPaused,
                        onCheckedChange = { checked -> handleAction(checked) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onError,
                            checkedTrackColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.testTag("self_pause_switch")
                    )
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                Text(
                    text = if (isPaused) {
                        if (snapshot.adminPin.isNotBlank()) {
                            "لإعادة تشغيل الإنترنت، اضغط على الزر بالأسفل وأدخل رمز الحماية (PIN)."
                        } else {
                            "الإنترنت متوقف الآن. يمكنك إعادة تشغيله عند الرغبة أو تعيين رمز PIN من لوحة الإدارة."
                        }
                    } else {
                        "عند تفعيل هذا الوضع يتم قطع الإنترنت فوراً عبر جدار الحماية المحلي وحفظ الحالة على الحساب، ولن يتم فتح الإنترنت مجدداً إلا برمز الحماية (PIN) إذا كان مفعلاً."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = { handleAction(!isPaused) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPaused) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        contentColor = if (isPaused) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onError
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("self_pause_action_button")
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayCircle else Icons.Rounded.PauseCircle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = if (isPaused) "إعادة تشغيل الإنترنت" else "إيقاف الإنترنت الآن",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatusInfoRow(
                    icon = Icons.Rounded.Lock,
                    title = "حماية إعادة التشغيل برمز PIN",
                    value = if (snapshot.adminPin.isNotBlank()) {
                        "مفعّلة • مطلوب إدخال رمز الحماية لرفع الإيقاف"
                    } else {
                        "غير معيّن • يُنصح بتعيين admin_pin من لوحة الإدارة"
                    },
                    tint = if (snapshot.adminPin.isNotBlank()) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    }
                )
                StatusInfoRow(
                    icon = Icons.Rounded.Shield,
                    title = "المزامنة والحماية",
                    value = if (snapshot.isVpnBlocking) {
                        "جدار الحماية المحلي يحظر جميع الاتصالات الآن"
                    } else {
                        "مراقبة مستمرة • التغييرات تتزامن مع لوحة الإدارة فوراً"
                    },
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
