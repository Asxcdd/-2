package com.example.data

import java.util.Locale
import kotlin.math.roundToLong

fun roundMbTo4Decimals(mb: Double): Double {
    val safe = mb.coerceAtLeast(0.0)
    return (safe * 10_000.0).roundToLong() / 10_000.0
}

enum class GiftStatus(val id: String, val labelAr: String) {
    UNCLAIMED("unclaimed", "متاحة للاستلام"),
    CLAIMED("claimed", "نشطة ومفعّلة"),
    EXPIRED("expired", "انتهت مهلة الاستلام"),
    QUOTA_EXPIRED("quota_expired", "انتهت صلاحية الرصيد"),
    CONSUMED("consumed", "تم استهلاكها بالكامل");

    companion object {
        fun fromId(id: String?): GiftStatus {
            val normalized = id?.trim()?.lowercase(Locale.US)
            return entries.firstOrNull { it.id == normalized } ?: UNCLAIMED
        }
    }
}

data class GiftDefinition(
    val id: String = "",
    val title: String = "",
    val occasionMessage: String = "",
    val quotaMb: Double = 0.0,
    val targetType: String = "user",
    val targetUser: String = "",
    val claimDurationMinutes: Long = 60L,
    val usageDurationHours: Double = 24.0,
    val createdAt: Long = 0L,
    val claimExpiresAt: Long = 0L
) {
    fun appliesToUser(username: String): Boolean {
        val cleanUser = username.trim()
        if (cleanUser.isEmpty()) return false
        return if (targetType.equals("all", ignoreCase = true)) {
            true
        } else {
            targetUser.trim() == cleanUser
        }
    }
}

data class UserGift(
    val giftId: String = "",
    val title: String = "",
    val occasionMessage: String = "",
    val quotaMb: Double = 0.0,
    val claimDurationMinutes: Long = 60L,
    val usageDurationHours: Double = 24.0,
    val createdAt: Long = 0L,
    val claimExpiresAt: Long = 0L,
    val claimedAt: Long = 0L,
    val quotaExpiresAt: Long = 0L,
    val remainingMb: Double = 0.0,
    val status: GiftStatus = GiftStatus.UNCLAIMED
) {
    val safeQuotaMb: Double
        get() = roundMbTo4Decimals(quotaMb)

    val safeRemainingMb: Double
        get() = roundMbTo4Decimals(remainingMb.coerceAtMost(safeQuotaMb))

    val consumedMb: Double
        get() = if (status == GiftStatus.UNCLAIMED || status == GiftStatus.EXPIRED) {
            0.0
        } else {
            roundMbTo4Decimals((safeQuotaMb - safeRemainingMb).coerceAtLeast(0.0))
        }

    val remainingFraction: Float
        get() = if (safeQuotaMb <= 0.0) 0f else (safeRemainingMb / safeQuotaMb).toFloat().coerceIn(0f, 1f)

    fun isClaimable(nowMs: Long): Boolean {
        return status == GiftStatus.UNCLAIMED &&
            safeQuotaMb > 0.0 &&
            claimExpiresAt > 0L &&
            nowMs <= claimExpiresAt
    }

    fun isActiveQuota(nowMs: Long): Boolean {
        return status == GiftStatus.CLAIMED &&
            safeRemainingMb > 0.0 &&
            quotaExpiresAt > 0L &&
            nowMs < quotaExpiresAt
    }

    fun remainingMillisToClaim(nowMs: Long): Long =
        (claimExpiresAt - nowMs).coerceAtLeast(0L)

    fun remainingMillisToQuotaExpiry(nowMs: Long): Long =
        (quotaExpiresAt - nowMs).coerceAtLeast(0L)

    fun toFirebaseMap(): Map<String, Any> = mapOf(
        "gift_id" to giftId,
        "title" to title,
        "occasion_message" to occasionMessage,
        "quota_mb" to roundMbTo2Decimals(safeQuotaMb),
        "claim_duration_minutes" to claimDurationMinutes.coerceAtLeast(1L),
        "usage_duration_hours" to roundMbTo2Decimals(usageDurationHours.coerceAtLeast(0.01)),
        "created_at" to createdAt,
        "claim_expires_at" to claimExpiresAt,
        "claimed_at" to claimedAt,
        "quota_expires_at" to quotaExpiresAt,
        "remaining_mb" to safeRemainingMb,
        "status" to status.id
    )
}

data class GiftExpirationEvaluation(
    val gifts: List<UserGift>,
    val newlyExpiredGifts: List<UserGift>
)

data class GiftUsageDeductionResult(
    val updatedGifts: List<UserGift>,
    val absorbedMb: Double,
    val overflowMb: Double,
    val modifiedGifts: List<UserGift>
)

object GiftQuotaEngine {

    fun mergeGiftsForUser(
        username: String,
        definitions: List<GiftDefinition>,
        userGiftStates: Map<String, UserGift>,
        nowMs: Long
    ): List<UserGift> {
        val defById = definitions.associateBy { it.id }
        val merged = linkedMapOf<String, UserGift>()

        // 1. Apply existing per-user gift entries, enriching with any missing definition fields
        userGiftStates.forEach { (key, state) ->
            val giftId = state.giftId.ifBlank { key }
            val def = defById[giftId]
            val combined = if (def != null) {
                state.copy(
                    giftId = giftId,
                    title = state.title.ifBlank { def.title },
                    occasionMessage = state.occasionMessage.ifBlank { def.occasionMessage },
                    quotaMb = if (state.quotaMb > 0.0) state.quotaMb else def.quotaMb,
                    claimDurationMinutes = if (state.claimDurationMinutes > 0L) state.claimDurationMinutes else def.claimDurationMinutes,
                    usageDurationHours = if (state.usageDurationHours > 0.0) state.usageDurationHours else def.usageDurationHours,
                    createdAt = if (state.createdAt > 0L) state.createdAt else def.createdAt,
                    claimExpiresAt = if (state.claimExpiresAt > 0L) state.claimExpiresAt else def.claimExpiresAt
                )
            } else {
                state.copy(giftId = giftId)
            }
            if (combined.giftId.isNotBlank() && combined.safeQuotaMb > 0.0) {
                merged[giftId] = combined
            }
        }

        // 2. Include targeted definitions that haven't been written to user_gifts yet
        definitions.forEach { def ->
            if (def.id.isBlank() || def.quotaMb <= 0.0) return@forEach
            if (!merged.containsKey(def.id) && def.appliesToUser(username)) {
                val initialStatus = if (def.claimExpiresAt > 0L && nowMs > def.claimExpiresAt) {
                    GiftStatus.EXPIRED
                } else {
                    GiftStatus.UNCLAIMED
                }
                merged[def.id] = UserGift(
                    giftId = def.id,
                    title = def.title.ifBlank { "هدية باقة" },
                    occasionMessage = def.occasionMessage,
                    quotaMb = def.quotaMb,
                    claimDurationMinutes = def.claimDurationMinutes.coerceAtLeast(1L),
                    usageDurationHours = def.usageDurationHours.coerceAtLeast(0.01),
                    createdAt = def.createdAt,
                    claimExpiresAt = def.claimExpiresAt,
                    claimedAt = 0L,
                    quotaExpiresAt = 0L,
                    remainingMb = 0.0,
                    status = initialStatus
                )
            }
        }

        return evaluateExpirations(merged.values.toList(), nowMs).gifts
            .sortedWith(
                compareBy<UserGift>(
                    { sortBucket(it, nowMs) },
                    { if (it.status == GiftStatus.CLAIMED) it.quotaExpiresAt else Long.MAX_VALUE },
                    { -it.createdAt }
                )
            )
    }

    private fun sortBucket(gift: UserGift, nowMs: Long): Int = when {
        gift.isClaimable(nowMs) -> 0
        gift.isActiveQuota(nowMs) -> 1
        else -> 2
    }

    fun evaluateExpirations(
        gifts: List<UserGift>,
        nowMs: Long
    ): GiftExpirationEvaluation {
        val newlyExpired = mutableListOf<UserGift>()
        val updated = gifts.map { gift ->
            when {
                gift.status == GiftStatus.UNCLAIMED &&
                    gift.claimExpiresAt > 0L &&
                    nowMs > gift.claimExpiresAt -> {
                    val expired = gift.copy(
                        status = GiftStatus.EXPIRED,
                        remainingMb = 0.0
                    )
                    newlyExpired.add(expired)
                    expired
                }

                gift.status == GiftStatus.CLAIMED &&
                    gift.quotaExpiresAt > 0L &&
                    nowMs >= gift.quotaExpiresAt -> {
                    val expired = gift.copy(
                        status = GiftStatus.QUOTA_EXPIRED,
                        remainingMb = 0.0
                    )
                    newlyExpired.add(expired)
                    expired
                }

                gift.status == GiftStatus.CLAIMED && gift.safeRemainingMb <= 0.0 -> {
                    val consumed = gift.copy(
                        status = GiftStatus.CONSUMED,
                        remainingMb = 0.0
                    )
                    newlyExpired.add(consumed)
                    consumed
                }

                else -> gift
            }
        }
        return GiftExpirationEvaluation(gifts = updated, newlyExpiredGifts = newlyExpired)
    }

    fun claimGift(gift: UserGift, nowMs: Long): Result<UserGift> {
        if (gift.status != GiftStatus.UNCLAIMED) {
            return Result.failure(IllegalStateException("تم التعامل مع هذه الهدية مسبقاً."))
        }
        if (gift.claimExpiresAt > 0L && nowMs > gift.claimExpiresAt) {
            return Result.failure(IllegalStateException("انتهت مهلة استلام هذه الهدية ولم تعد متاحة."))
        }
        val validityMillis = (gift.usageDurationHours.coerceAtLeast(0.01) * 3_600_000.0).roundToLong()
        val claimed = gift.copy(
            status = GiftStatus.CLAIMED,
            claimedAt = nowMs,
            quotaExpiresAt = nowMs + validityMillis,
            remainingMb = roundMbTo4Decimals(gift.safeQuotaMb)
        )
        return Result.success(claimed)
    }

    fun deductUsageMb(
        gifts: List<UserGift>,
        deltaMb: Double,
        nowMs: Long
    ): GiftUsageDeductionResult {
        val eval = evaluateExpirations(gifts, nowMs)
        val working = eval.gifts.toMutableList()
        val modifiedById = eval.newlyExpiredGifts.associateBy { it.giftId }.toMutableMap()

        var remainingToDeduct = roundMbTo4Decimals(deltaMb.coerceAtLeast(0.0))
        if (remainingToDeduct <= 0.0) {
            return GiftUsageDeductionResult(
                updatedGifts = working,
                absorbedMb = 0.0,
                overflowMb = 0.0,
                modifiedGifts = modifiedById.values.toList()
            )
        }

        // Consume active claimed gifts sorted by earliest quotaExpiresAt first
        val activeIndices = working.indices
            .filter { idx -> working[idx].isActiveQuota(nowMs) }
            .sortedBy { idx -> working[idx].quotaExpiresAt }

        var absorbedTotal = 0.0
        for (idx in activeIndices) {
            if (remainingToDeduct <= 0.0) break
            val gift = working[idx]
            val available = gift.safeRemainingMb
            if (available <= 0.0) continue

            val taken = minOf(available, remainingToDeduct)
            val newRemaining = roundMbTo4Decimals((available - taken).coerceAtLeast(0.0))
            val newStatus = if (newRemaining <= 0.0) GiftStatus.CONSUMED else GiftStatus.CLAIMED

            val updatedGift = gift.copy(
                remainingMb = newRemaining,
                status = newStatus
            )
            working[idx] = updatedGift
            modifiedById[updatedGift.giftId] = updatedGift
            absorbedTotal = roundMbTo4Decimals(absorbedTotal + taken)
            remainingToDeduct = roundMbTo4Decimals((remainingToDeduct - taken).coerceAtLeast(0.0))
        }

        return GiftUsageDeductionResult(
            updatedGifts = working,
            absorbedMb = absorbedTotal,
            overflowMb = remainingToDeduct,
            modifiedGifts = modifiedById.values.toList()
        )
    }
}

object UserGiftsCodec {
    fun encode(items: List<UserGift>): String {
        if (items.isEmpty()) return ""
        return items.joinToString("\n") { item ->
            val safeId = item.giftId.replace("|", "").replace("\n", "").trim()
            val safeTitle = item.title.replace("|", " ").replace("\n", " ").trim()
            val safeMsg = item.occasionMessage.replace("|", " ").replace("\n", " ").trim()
            listOf(
                safeId,
                safeTitle,
                safeMsg,
                item.safeQuotaMb.toString(),
                item.claimDurationMinutes.toString(),
                item.usageDurationHours.toString(),
                item.createdAt.toString(),
                item.claimExpiresAt.toString(),
                item.claimedAt.toString(),
                item.quotaExpiresAt.toString(),
                item.safeRemainingMb.toString(),
                item.status.id
            ).joinToString("|")
        }
    }

    fun decode(raw: String?): List<UserGift> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size < 12) return@mapNotNull null
                val giftId = parts[0].trim()
                val title = parts[1].trim()
                val msg = parts[2].trim()
                val quotaMb = parts[3].trim().toDoubleOrNull() ?: return@mapNotNull null
                val claimMins = parts[4].trim().toLongOrNull() ?: 60L
                val usageHours = parts[5].trim().toDoubleOrNull() ?: 24.0
                val createdAt = parts[6].trim().toLongOrNull() ?: 0L
                val claimExpiresAt = parts[7].trim().toLongOrNull() ?: 0L
                val claimedAt = parts[8].trim().toLongOrNull() ?: 0L
                val quotaExpiresAt = parts[9].trim().toLongOrNull() ?: 0L
                val remainingMb = parts[10].trim().toDoubleOrNull() ?: 0.0
                val status = GiftStatus.fromId(parts[11].trim())
                if (giftId.isEmpty() || quotaMb <= 0.0) return@mapNotNull null
                UserGift(
                    giftId = giftId,
                    title = title,
                    occasionMessage = msg,
                    quotaMb = roundMbTo4Decimals(quotaMb),
                    claimDurationMinutes = claimMins.coerceAtLeast(1L),
                    usageDurationHours = usageHours.coerceAtLeast(0.01),
                    createdAt = createdAt,
                    claimExpiresAt = claimExpiresAt,
                    claimedAt = claimedAt,
                    quotaExpiresAt = quotaExpiresAt,
                    remainingMb = roundMbTo4Decimals(remainingMb),
                    status = status
                )
            }
            .toList()
    }
}

object GiftTimeFormatter {
    fun formatCountdown(millisRemaining: Long): String {
        val totalSeconds = (millisRemaining.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatHoursAr(hours: Double): String {
        val rounded = roundMbTo2Decimals(hours)
        return if (rounded % 1.0 == 0.0) {
            val h = rounded.toLong()
            when (h) {
                1L -> "ساعة واحدة"
                2L -> "ساعتان"
                in 3L..10L -> "$h ساعات"
                else -> "$h ساعة"
            }
        } else {
            "$rounded ساعة"
        }
    }
}
