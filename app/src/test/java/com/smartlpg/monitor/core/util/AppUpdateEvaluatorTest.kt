package com.smartlpg.monitor.core.util

import com.smartlpg.monitor.data.model.AppRelease
import com.smartlpg.monitor.data.model.AppUpdateEvaluator
import com.smartlpg.monitor.data.model.UpdateCheckResult
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateEvaluatorTest {

    @Test
    fun evaluate_returnsUpToDateWhenNoNewerVersion() {
        val current = AppRelease(
            latestVersionCode = 1,
            latestVersionName = "1.0.0",
            minSupportedVersionCode = 1,
            downloadUrl = "https://example.supabase.co/storage/v1/object/public/app-updates/app-1.0.0.apk",
        )
        assertTrue(AppUpdateEvaluator.evaluate(1, null) is UpdateCheckResult.UpToDate)
        assertTrue(AppUpdateEvaluator.evaluate(1, current) is UpdateCheckResult.UpToDate)
    }

    @Test
    fun evaluate_returnsOptionalAndMandatoryCorrectly() {
        val optional = AppRelease(
            latestVersionCode = 2,
            latestVersionName = "1.1.0",
            minSupportedVersionCode = 1,
            isMandatory = false,
            downloadUrl = "https://example.supabase.co/storage/v1/object/public/app-updates/app-1.1.0.apk",
        )
        assertTrue(AppUpdateEvaluator.evaluate(1, optional) is UpdateCheckResult.OptionalUpdate)

        val forcedByFlag = optional.copy(isMandatory = true)
        assertTrue(AppUpdateEvaluator.evaluate(1, forcedByFlag) is UpdateCheckResult.MandatoryUpdate)

        val forcedByMinCode = optional.copy(
            latestVersionCode = 3,
            minSupportedVersionCode = 2,
            isMandatory = false,
        )
        assertTrue(AppUpdateEvaluator.evaluate(1, forcedByMinCode) is UpdateCheckResult.MandatoryUpdate)
    }
}
