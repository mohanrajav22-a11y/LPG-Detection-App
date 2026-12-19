import { corsHeaders, errorResponse, jsonResponse } from "../_shared/cors.ts";
import {
  createServiceRoleClient,
  generateSecureDeviceToken,
  getAuthenticatedUserId,
  sha256Hex,
} from "../_shared/security.ts";

interface PairDevicePayload {
  device_identifier: string;
  device_name: string;
  cylinder_capacity_kg?: number;
  tare_weight_kg?: number;
  low_gas_threshold?: number;
  critical_gas_threshold?: number;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return errorResponse("Method not allowed", 405);
  }

  try {
    const userId = await getAuthenticatedUserId(req);
    if (!userId) {
      return errorResponse("Unauthorized", 401);
    }

    const body = (await req.json()) as PairDevicePayload;
    const deviceIdentifier = body.device_identifier?.trim();
    const deviceName = body.device_name?.trim();
    const cylinderCapacity = body.cylinder_capacity_kg ?? 14.2;
    const tareWeight = body.tare_weight_kg ?? 15.3;
    const lowThreshold = body.low_gas_threshold ?? 20.0;
    const criticalThreshold = body.critical_gas_threshold ?? 10.0;

    if (!deviceIdentifier || deviceIdentifier.length < 3 || deviceIdentifier.length > 64) {
      return errorResponse("Enter the valid Device ID shown on the ESP32 LCD.", 400);
    }
    if (!deviceName || deviceName.length < 1 || deviceName.length > 80) {
      return errorResponse("Device name must be between 1 and 80 characters.", 400);
    }
    if (!Number.isFinite(cylinderCapacity) || cylinderCapacity <= 0 || cylinderCapacity > 250) {
      return errorResponse("Cylinder capacity must be between 0.1 and 250 kg.", 400);
    }
    if (!Number.isFinite(tareWeight) || tareWeight < 0 || tareWeight > 150) {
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

    // 1. Verify ESP32 is actively waiting in LCD pairing mode
    const { data: pairingReq, error: pairErr } = await adminClient
      .from("device_pairing_requests")
      .select("*")
      .eq("device_identifier", deviceIdentifier)
      .maybeSingle();

    if (pairErr || !pairingReq) {
      return errorResponse(
        `No active pairing request found for "${deviceIdentifier}". Power on the ESP32, connect it to Wi-Fi, and verify the ID shown on its LCD.`,
        404,
      );
    }
    if (pairingReq.status !== "pending") {
      return errorResponse(
        `Device "${deviceIdentifier}" is not awaiting pairing. Hold the ESP32 BOOT button for 3 seconds to restart pairing mode.`,
        409,
      );
    }
    if (new Date(pairingReq.expires_at).getTime() < Date.now()) {
      return errorResponse(
        "Pairing window expired. Wait a few seconds for the ESP32 to refresh its pairing session and try again.",
        410,
      );
    }

    // 2. Check existing ownership if this ESP32 was previously registered
    const { data: existingDevice } = await adminClient
      .from("devices")
      .select("id, user_id")
      .eq("device_identifier", deviceIdentifier)
      .maybeSingle();

    if (existingDevice && existingDevice.user_id !== userId) {
      return errorResponse(
        "This Device ID is currently linked to another account. Remove it from the previous account before pairing.",
        409,
      );
    }

    const rawToken = generateSecureDeviceToken();
    const tokenHash = await sha256Hex(rawToken);

    let deviceRow;
    if (existingDevice) {
      // Re-pairing an existing device owned by the same user
      const { data: updated, error: updateErr } = await adminClient
        .from("devices")
        .update({
          device_name: deviceName,
          device_token_hash: tokenHash,
          connection_status: "offline",
        })
        .eq("id", existingDevice.id)
        .select("id, user_id, device_name, device_identifier, connection_status, last_seen, created_at")
        .single();

      if (updateErr || !updated) {
        return errorResponse("Failed to re-pair device.", 500);
      }
      deviceRow = updated;
    } else {
      const { data: inserted, error: insertErr } = await adminClient
        .from("devices")
        .insert({
          user_id: userId,
          device_name: deviceName,
          device_identifier: deviceIdentifier,
          device_token_hash: tokenHash,
          connection_status: "offline",
        })
        .select("id, user_id, device_name, device_identifier, connection_status, last_seen, created_at")
        .single();

      if (insertErr || !inserted) {
        return errorResponse("Failed to create paired device record.", 500);
      }
      deviceRow = inserted;
    }

    const { data: settingsRow, error: settingsErr } = await adminClient
      .from("device_settings")
      .upsert(
        {
          device_id: deviceRow.id,
          cylinder_capacity_kg: cylinderCapacity,
          tare_weight_kg: tareWeight,
          low_gas_threshold: lowThreshold,
          critical_gas_threshold: criticalThreshold,
        },
        { onConflict: "device_id" },
      )
      .select("*")
      .single();

    if (settingsErr || !settingsRow) {
      return errorResponse("Failed to save device cylinder settings.", 500);
    }

    await adminClient
      .from("device_alert_states")
      .upsert({ device_id: deviceRow.id }, { onConflict: "device_id" });

    // 3. Stage the token for single-time delivery on ESP32's next poll
    const { error: handoffErr } = await adminClient
      .from("device_pairing_requests")
      .update({
        status: "paired",
        paired_user_id: userId,
        pending_device_token: rawToken,
        expires_at: new Date(Date.now() + 5 * 60 * 1000).toISOString(),
      })
      .eq("device_identifier", deviceIdentifier);

    if (handoffErr) {
      return errorResponse("Failed to stage device pairing handoff.", 500);
    }

    return jsonResponse(
      {
        device: deviceRow,
        settings: settingsRow,
      },
      201,
    );
  } catch (err) {
    console.error("pair-device error:", err instanceof Error ? err.message : "unknown");
    return errorResponse("Internal server error", 500);
  }
});
