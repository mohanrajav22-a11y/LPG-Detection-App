import { corsHeaders, errorResponse, jsonResponse } from "../_shared/cors.ts";
import { AlertType, dispatchFcmNotification } from "../_shared/fcm.ts";
import { authenticateDeviceRequest, createServiceRoleClient } from "../_shared/security.ts";

interface IngestPayload {
  total_weight_kg: number;
  mq6_adc: number;
  leakage_detected: boolean;
  sensor_fault?: boolean;
}

interface AlertSpec {
  type: AlertType;
  severity: "CRITICAL" | "HIGH" | "MEDIUM" | "LOW";
  message: string;
}

const ALERT_SPECS: Record<AlertType, AlertSpec> = {
  LEAKAGE: {
    type: "LEAKAGE",
    severity: "CRITICAL",
    message:
      "Possible LPG leakage detected. Evacuate, shut off the cylinder regulator, and ventilate the area.",
  },
  CRITICAL_GAS: {
    type: "CRITICAL_GAS",
    severity: "HIGH",
    message: "Your remaining LPG level is critically low. Replace or refill the cylinder soon.",
  },
  LOW_GAS: {
    type: "LOW_GAS",
    severity: "MEDIUM",
    message: "Your LPG cylinder is running low.",
  },
  SENSOR_ERROR: {
    type: "SENSOR_ERROR",
    severity: "HIGH",
    message: "Sensor fault detected. Please inspect the load cell, HX711, and MQ-6 connections.",
  },
  DEVICE_OFFLINE: {
    type: "DEVICE_OFFLINE",
    severity: "MEDIUM",
    message: "Your LPG monitoring device has stopped communicating.",
  },
};

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return errorResponse("Method not allowed", 405);
  }

  try {
    const adminClient = createServiceRoleClient();
    const device = await authenticateDeviceRequest(req, adminClient);
    if (!device) {
      return errorResponse("Invalid or missing device credentials.", 401);
    }

    const payload = (await req.json()) as IngestPayload;
    const totalWeightKg = payload.total_weight_kg;
    const mq6Adc = payload.mq6_adc;
    const leakageDetected = Boolean(payload.leakage_detected);
    const sensorFault = Boolean(payload.sensor_fault);

    if (!Number.isFinite(totalWeightKg) || totalWeightKg < 0 || totalWeightKg > 500) {
      return errorResponse("total_weight_kg must be between 0 and 500 kg.", 400);
    }
    if (!Number.isInteger(mq6Adc) || mq6Adc < 0 || mq6Adc > 4095) {
      return errorResponse("mq6_adc must be an integer between 0 and 4095.", 400);
    }

    const { data: settings, error: settingsErr } = await adminClient
      .from("device_settings")
      .select("cylinder_capacity_kg, tare_weight_kg, low_gas_threshold, critical_gas_threshold")
      .eq("device_id", device.id)
      .single();

    if (settingsErr || !settings) {
      return errorResponse("Device settings not configured.", 404);
    }

    const capacityKg = settings.cylinder_capacity_kg;
    const tareWeightKg = settings.tare_weight_kg;
    const lowThreshold = settings.low_gas_threshold;
    const criticalThreshold = settings.critical_gas_threshold;

    // Server-side authoritative gas calculation
    const gasRemainingKg = Math.max(0, totalWeightKg - tareWeightKg);
    const gasPercentage = Math.min(100, Math.max(0, (gasRemainingKg / capacityKg) * 100));
    const isCriticalGas = !sensorFault && gasPercentage <= criticalThreshold;
    const isLowGas = !sensorFault && gasPercentage <= lowThreshold;

    const nowIso = new Date().toISOString();

    // Update device heartbeat & online status
    await adminClient
      .from("devices")
      .update({
        connection_status: "online",
        last_seen: nowIso,
      })
      .eq("id", device.id);

    // Insert validated sensor reading with server timestamp
    const { data: reading, error: insertErr } = await adminClient
      .from("sensor_readings")
      .insert({
        device_id: device.id,
        total_weight_kg: Number(totalWeightKg.toFixed(3)),
        gas_remaining_kg: Number(gasRemainingKg.toFixed(3)),
        gas_percentage: Number(gasPercentage.toFixed(2)),
        mq6_adc: mq6Adc,
        leakage_detected: leakageDetected,
        low_gas: isLowGas,
        sensor_fault: sensorFault,
      })
      .select("*")
      .single();

    if (insertErr || !reading) {
      return errorResponse("Failed to store sensor reading.", 500);
    }

    // Deduplicated alert state transitions
    const { data: prevState } = await adminClient
      .from("device_alert_states")
      .select("*")
      .eq("device_id", device.id)
      .maybeSingle();

    const state = prevState ?? {
      device_id: device.id,
      leakage_active: false,
      low_gas_active: false,
      critical_gas_active: false,
      offline_active: false,
      sensor_error_active: false,
      last_notified_at: {},
    };

    const triggeredTypes: AlertType[] = [];
    if (leakageDetected && !state.leakage_active) {
      triggeredTypes.push("LEAKAGE");
    }
    if (sensorFault && !state.sensor_error_active) {
      triggeredTypes.push("SENSOR_ERROR");
    }
    if (isCriticalGas && !state.critical_gas_active) {
      triggeredTypes.push("CRITICAL_GAS");
    } else if (isLowGas && !isCriticalGas && !state.low_gas_active) {
      triggeredTypes.push("LOW_GAS");
    }

    const updatedLastNotified = { ...(state.last_notified_at ?? {}) } as Record<string, string>;

    for (const alertType of triggeredTypes) {
      const spec = ALERT_SPECS[alertType];
      const { data: alertRow } = await adminClient
        .from("alerts")
        .insert({
          device_id: device.id,
          user_id: device.user_id,
          alert_type: spec.type,
          message: spec.message,
          severity: spec.severity,
          is_read: false,
        })
        .select("id")
        .single();

      if (alertRow) {
        updatedLastNotified[alertType] = nowIso;
        await dispatchFcmNotification({
          adminClient,
          userId: device.user_id,
          deviceId: device.id,
          deviceName: device.device_name,
          alertId: alertRow.id,
          alertType,
        });
      }
    }

    await adminClient.from("device_alert_states").upsert(
      {
        device_id: device.id,
        leakage_active: leakageDetected,
        sensor_error_active: sensorFault,
        critical_gas_active: isCriticalGas,
        low_gas_active: isLowGas,
        offline_active: false,
        last_notified_at: updatedLastNotified,
      },
      { onConflict: "device_id" },
    );

    return jsonResponse(
      {
        reading,
        config: {
          cylinder_capacity_kg: capacityKg,
          tare_weight_kg: tareWeightKg,
          low_gas_threshold: lowThreshold,
          critical_gas_threshold: criticalThreshold,
        },
        alerts_triggered: triggeredTypes,
      },
      201,
    );
  } catch (err) {
    console.error("ingest-sensor-reading error:", err instanceof Error ? err.message : "unknown");
    return errorResponse("Internal server error", 500);
  }
});
