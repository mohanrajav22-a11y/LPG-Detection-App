import { corsHeaders, errorResponse, jsonResponse } from "../_shared/cors.ts";
import { createServiceRoleClient, getAuthenticatedUserId } from "../_shared/security.ts";

interface UpdateDeviceConfigPayload {
  device_id: string;
  device_name: string;
  device_identifier: string;
  cylinder_capacity_kg: number;
  tare_weight_kg: number;
  low_gas_threshold?: number;
  critical_gas_threshold?: number;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST" && req.method !== "PUT") {
    return errorResponse("Method not allowed", 405);
  }

  try {
    const userId = await getAuthenticatedUserId(req);
    if (!userId) {
      return errorResponse("Unauthorized", 401);
    }

    const body = (await req.json()) as UpdateDeviceConfigPayload;
    const deviceId = body.device_id?.trim();
    const deviceName = body.device_name?.trim();
    const deviceIdentifier = body.device_identifier?.trim();
    const capacityKg = body.cylinder_capacity_kg;
    const tareWeightKg = body.tare_weight_kg;
    const lowThreshold = body.low_gas_threshold ?? 20.0;
    const criticalThreshold = body.critical_gas_threshold ?? 10.0;

    if (!deviceId) return errorResponse("device_id is required.", 400);
    if (!deviceName || deviceName.length > 80) {
      return errorResponse("Device name must be between 1 and 80 characters.", 400);
    }
    if (!deviceIdentifier || deviceIdentifier.length < 3 || deviceIdentifier.length > 64) {
      return errorResponse("Device identifier must be between 3 and 64 characters.", 400);
    }
    if (!Number.isFinite(capacityKg) || capacityKg <= 0 || capacityKg > 250) {
      return errorResponse("Cylinder capacity must be between 0.1 and 250 kg.", 400);
    }
    if (!Number.isFinite(tareWeightKg) || tareWeightKg < 0 || tareWeightKg > 150) {
      return errorResponse("Tare weight must be between 0 and 150 kg.", 400);
    }
    if (!Number.isFinite(lowThreshold) || lowThreshold <= 0 || lowThreshold >= 100) {
      return errorResponse("Low gas threshold must be between 1 and 99%.", 400);
    }
    if (
      !Number.isFinite(criticalThreshold) ||
      criticalThreshold <= 0 ||
      criticalThreshold > lowThreshold
    ) {
      return errorResponse(
        "Critical gas threshold must be > 0 and <= low gas threshold.",
        400,
      );
    }

    const adminClient = createServiceRoleClient();
    const { data: existingDevice, error: deviceErr } = await adminClient
      .from("devices")
      .select("id, user_id")
      .eq("id", deviceId)
      .maybeSingle();

    if (deviceErr || !existingDevice) {
      return errorResponse("Device not found.", 404);
    }
    if (existingDevice.user_id !== userId) {
      return errorResponse("Forbidden: you do not own this device.", 403);
    }

    const { data: updatedDevice, error: devUpdateErr } = await adminClient
      .from("devices")
      .update({
        device_name: deviceName,
        device_identifier: deviceIdentifier,
      })
      .eq("id", deviceId)
      .select("id, user_id, device_name, device_identifier, connection_status, last_seen, created_at")
      .single();

    if (devUpdateErr || !updatedDevice) {
      const msg = devUpdateErr?.message?.includes("duplicate")
        ? "That device identifier is already used by another device."
        : (devUpdateErr?.message ?? "Failed to update device.");
      return errorResponse(msg, devUpdateErr?.message?.includes("duplicate") ? 409 : 400);
    }

    const { data: updatedSettings, error: settingsUpdateErr } = await adminClient
      .from("device_settings")
      .upsert(
        {
          device_id: deviceId,
          cylinder_capacity_kg: capacityKg,
          tare_weight_kg: tareWeightKg,
          low_gas_threshold: lowThreshold,
          critical_gas_threshold: criticalThreshold,
        },
        { onConflict: "device_id" },
      )
      .select("*")
      .single();

    if (settingsUpdateErr || !updatedSettings) {
      return errorResponse("Failed to update device settings.", 500);
    }

    // Recalculate latest sensor reading with new cylinder capacity & tare weight
    let recalculatedReading = null;
    const { data: latestReading } = await adminClient
      .from("sensor_readings")
      .select("*")
      .eq("device_id", deviceId)
      .order("created_at", { ascending: false })
      .limit(1)
      .maybeSingle();

    if (latestReading) {
      const remainingKg = Math.max(0, latestReading.total_weight_kg - tareWeightKg);
      const percentage = Math.min(100, Math.max(0, (remainingKg / capacityKg) * 100));
      const isLowGas = percentage <= lowThreshold;

      const { data: updatedReading } = await adminClient
        .from("sensor_readings")
        .update({
          gas_remaining_kg: Number(remainingKg.toFixed(3)),
          gas_percentage: Number(percentage.toFixed(2)),
          low_gas: isLowGas,
        })
        .eq("id", latestReading.id)
        .select("*")
        .single();

      recalculatedReading = updatedReading;
    }

    return jsonResponse({
      device: updatedDevice,
      settings: updatedSettings,
      recalculated_reading: recalculatedReading,
    });
  } catch (err) {
    console.error("update-device-config error:", err instanceof Error ? err.message : "unknown");
    return errorResponse("Internal server error", 500);
  }
});
