package com.smartlpg.monitor.core.util

object ValidationUtils {

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun validateEmail(email: String): String? {
        val trimmed = email.trim()
        return when {
            trimmed.isEmpty() -> "Email address is required."
            !EMAIL_REGEX.matches(trimmed) -> "Please enter a valid email address."
            else -> null
        }
    }

    fun validatePassword(password: String): String? {
        return when {
            password.isEmpty() -> "Password is required."
            password.length < 6 -> "Password must be at least 6 characters."
            else -> null
        }
    }

    fun validateFullName(name: String): String? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> "Full name is required."
            trimmed.length < 2 -> "Full name must be at least 2 characters."
            trimmed.length > 80 -> "Full name must be 80 characters or fewer."
            else -> null
        }
    }

    fun validateCylinderConfig(
        deviceName: String,
        deviceIdentifier: String,
        capacityText: String,
        tareWeightText: String,
        lowThresholdText: String,
        criticalThresholdText: String,
    ): String? {
        if (deviceName.trim().isEmpty() || deviceName.trim().length > 80) {
            return "Device name must be between 1 and 80 characters."
        }
        val trimmedId = deviceIdentifier.trim()
        if (trimmedId.length < 3 || trimmedId.length > 64) {
            return "Device identifier must be between 3 and 64 characters."
        }

        val capacity = capacityText.toDoubleOrNull()
            ?: return "Cylinder capacity must be a valid number."
        if (capacity <= 0.0 || capacity > 250.0) {
            return "Cylinder capacity must be between 0.1 and 250 kg."
        }

        val tare = tareWeightText.toDoubleOrNull()
            ?: return "Empty cylinder tare weight must be a valid number."
        if (tare < 0.0 || tare > 150.0) {
            return "Empty cylinder tare weight must be between 0 and 150 kg."
        }

        val low = lowThresholdText.toDoubleOrNull()
            ?: return "Low gas threshold must be a valid percentage."
        if (low <= 0.0 || low >= 100.0) {
            return "Low gas threshold must be between 1% and 99%."
        }

        val critical = criticalThresholdText.toDoubleOrNull()
            ?: return "Critical gas threshold must be a valid percentage."
        if (critical <= 0.0 || critical > low) {
            return "Critical threshold must be greater than 0% and not exceed the low gas threshold."
        }

        return null
    }
}
