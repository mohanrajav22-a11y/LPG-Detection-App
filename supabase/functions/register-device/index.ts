import { corsHeaders, errorResponse, jsonResponse } from "../_shared/cors.ts";
import {
  createServiceRoleClient,
  generateSecureDeviceToken,
  getAuthenticatedUserId,
  sha256Hex,
} from "../_shared/security.ts";

interface RegisterDevicePayload {
  device_name: string;
  device_identifier: string;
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

    const body = (await req.json()) as RegisterDevicePayload;
    const deviceName = body.device_name?.trim();
    const deviceIdentifier = body.device_identifier?.trim();
    const cylinderCapacity = body.cylinder_capacity_kg ?? 14.2;
    const tareWeight = body.tare_weight_kg ?? 15.3;
    const lowThreshold = body.low_gas_threshold ?? 20.0;
    const criticalThreshold = body.critical_gas_threshold ?? 10.0;

    if (!deviceName || deviceName.length < 1 || deviceName.length > 80) {
      return errorResponse("Device name must be between 1 and 80 characters.", 400);
    }
    if (!deviceIdentifier || deviceIdentifier.length < 3 || deviceIdentifier.length > 64) {
      return errorResponse("Device identifier must be between 3 and 64 characters.", 400);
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
    const rawToken = generateSecureDeviceToken();
    const tokenHash = await sha256Hex(rawToken);

    const { data: device, error: deviceErr } = await adminClient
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

    if (deviceErr || !device) {
      const msg = deviceErr?.message?.includes("duplicate")
        ? "A device with this identifier is already registered."
        : (deviceErr?.message ?? "Failed to register device.");
      return errorResponse(msg, deviceErr?.message?.includes("duplicate") ? 409 : 400);
    }

    const { data: settings, error: settingsErr } = await adminClient
      .from("device_settings")
      .insert({
        device_id: device.id,
        cylinder_capacity_kg: cylinderCapacity,
        tare_weight_kg: tareWeight,
        low_gas_threshold: lowThreshold,
        critical_gas_threshold: criticalThreshold,
      })
      .select("*")
      .single();

    if (settingsErr) {
      await adminClient.from("devices").delete().eq("id", device.id);
      return errorResponse("Failed to create device settings.", 500);
    }

    await adminClient.from("device_alert_states").insert({ device_id: device.id });

    // Return plaintext device_token ONCE for flashing to the ESP32.
    return jsonResponse(
      {
        device,
        settings,
        device_token: rawToken,
      },
      201,
    );
  } catch (err) {
    console.error("register-device error:", err instanceof Error ? err.message : "unknown");
    return errorResponse("Internal server error", 500);
  }
});
