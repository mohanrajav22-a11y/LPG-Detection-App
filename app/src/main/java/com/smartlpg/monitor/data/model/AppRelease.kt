package com.smartlpg.monitor.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AppRelease(
    val id: String = "",
    val platform: String = "android",
    @SerialName("latest_version_code") val latestVersionCode: Int,
    @SerialName("latest_version_name") val latestVersionName: String,
    @SerialName("min_supported_version_code") val minSupportedVersionCode: Int = 1,
    @SerialName("is_mandatory") val isMandatory: Boolean = false,
    @SerialName("release_notes") val releaseNotes: String = "",
    @SerialName("download_url") val downloadUrl: String,
    @SerialName("sha256_checksum") val sha256Checksum: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class OptionalUpdate(val release: AppRelease) : UpdateCheckResult
    data class MandatoryUpdate(val release: AppRelease) : UpdateCheckResult
}

object AppUpdateEvaluator {
    fun evaluate(
        currentVersionCode: Int,
        latestRelease: AppRelease?,
    ): UpdateCheckResult {
        if (latestRelease == null) return UpdateCheckResult.UpToDate
        if (latestRelease.latestVersionCode <= currentVersionCode) {
            return UpdateCheckResult.UpToDate
        }
        val mustForce = latestRelease.isMandatory ||
            currentVersionCode < latestRelease.minSupportedVersionCode
        return if (mustForce) {
            UpdateCheckResult.MandatoryUpdate(latestRelease)
        } else {
            UpdateCheckResult.OptionalUpdate(latestRelease)
        }
    }
}
