package com.smartlpg.monitor.core.util

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ValidationUtilsTest {

    @Test
    fun validateCylinderConfig_rejectsInvalidAndAcceptsValidInputs() {
        assertNull(
            ValidationUtils.validateCylinderConfig(
                deviceName = "Kitchen Cylinder",
                deviceIdentifier = "ESP32-LPG-001",
                capacityText = "14.2",
                tareWeightText = "15.3",
                lowThresholdText = "20.0",
                criticalThresholdText = "10.0",
            ),
        )

        assertNotNull(
            ValidationUtils.validateCylinderConfig(
                deviceName = "",
                deviceIdentifier = "ESP32-LPG-001",
                capacityText = "14.2",
                tareWeightText = "15.3",
                lowThresholdText = "20.0",
                criticalThresholdText = "10.0",
            ),
        )

        assertNotNull(
            ValidationUtils.validateCylinderConfig(
                deviceName = "Kitchen",
                deviceIdentifier = "ESP32-LPG-001",
                capacityText = "0",
                tareWeightText = "15.3",
                lowThresholdText = "20.0",
                criticalThresholdText = "10.0",
            ),
        )

        assertNotNull(
            ValidationUtils.validateCylinderConfig(
                deviceName = "Kitchen",
                deviceIdentifier = "ESP32-LPG-001",
                capacityText = "14.2",
                tareWeightText = "15.3",
                lowThresholdText = "15.0",
                criticalThresholdText = "25.0",
            ),
        )
    }
}
