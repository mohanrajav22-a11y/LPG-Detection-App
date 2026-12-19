package com.smartlpg.monitor.core.util

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.util.Locale

object DateTimeUtils {

    fun parseEpochMillis(isoTimestamp: String?): Long? {
        if (isoTimestamp.isNullOrBlank()) return null
        return runCatching { Instant.parse(isoTimestamp).toEpochMilliseconds() }.getOrNull()
    }

    fun formatRelativeTime(
        isoTimestamp: String?,
        nowEpochMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ): String {
        val epoch = parseEpochMillis(isoTimestamp) ?: return "Never"
        val diffSeconds = ((nowEpochMillis - epoch) / 1000L).coerceAtLeast(0L)
        return when {
            diffSeconds < 10L -> "Just now"
            diffSeconds < 60L -> "${diffSeconds}s ago"
            diffSeconds < 3_600L -> "${diffSeconds / 60L}m ago"
            diffSeconds < 86_400L -> "${diffSeconds / 3_600L}h ago"
            else -> "${diffSeconds / 86_400L}d ago"
        }
    }

    fun formatDateTime(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return "--"
        return runCatching {
            val instant = Instant.parse(isoTimestamp)
            val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
            val monthName = local.month.name.take(3).lowercase()
                .replaceFirstChar { it.titlecase(Locale.getDefault()) }
            String.format(
                Locale.getDefault(),
                "%02d %s %04d, %02d:%02d",
                local.dayOfMonth,
                monthName,
                local.year,
                local.hour,
                local.minute,
            )
        }.getOrDefault(isoTimestamp)
    }

    fun formatShortTime(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return "--"
        return runCatching {
            val instant = Instant.parse(isoTimestamp)
            val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
            String.format(Locale.getDefault(), "%02d:%02d", local.hour, local.minute)
        }.getOrDefault("--")
    }

    fun formatShortDate(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return "--"
        return runCatching {
            val instant = Instant.parse(isoTimestamp)
            val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
            String.format(Locale.getDefault(), "%02d/%02d %02d:%02d", local.dayOfMonth, local.monthNumber, local.hour, local.minute)
        }.getOrDefault("--")
    }
}
