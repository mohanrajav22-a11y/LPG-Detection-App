import { corsHeaders, errorResponse, jsonResponse } from "../_shared/cors.ts";
import { authenticateDeviceRequest, createServiceRoleClient } from "../_shared/security.ts";

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "GET" && req.method !== "POST") {
    return errorResponse("Method not allowed", 405);
  }

  try {
    const adminClient = createServiceRoleClient();
    const device = await authenticateDeviceRequest(req, adminClient);
    if (!device) {
      return errorResponse("Invalid or missing device credentials.", 401);
    }

    // Track ESP32 firmware version if provided
    const firmwareVersion = req.headers.get("x-firmware-version")?.trim();
    const firmwareCodeRaw = req.headers.get("x-firmware-code")?.trim();
    const currentFwCode = firmwareCodeRaw ? Number.parseInt(firmwareCodeRaw, 10) : null;

    if (firmwareVersion) {
      await adminClient
        .from("devices")
        .update({ firmware_version: firmwareVersion })
        .eq("id", device.id);
    }

    const { data: settings, error: settingsErr } = await adminClient
      .from("device_settings")
      .select(
        "cylinder_capacity_kg, tare_weight_kg, low_gas_threshold, critical_gas_threshold, updated_at",
      )
      .eq("device_id", device.id)
      .single();

    if (settingsErr || !settings) {
      return errorResponse("Device settings not found.", 404);
    }

    // Check for newer active ESP32 OTA firmware release
    let firmwareUpdate = null;
    if (currentFwCode !== null && Number.isInteger(currentFwCode)) {
      const { data: latestFw } = await adminClient
        .from("firmware_releases")
        .select("version_code, version_name, download_url, sha256_checksum, release_notes")
        .eq("is_active", true)
        .gt("version_code", currentFwCode)
        .order("version_code", { ascending: false })
        .limit(1)
        .maybeSingle();

      if (latestFw) {
        firmwareUpdate = latestFw;
      }
    }

    return jsonResponse({
      device_id: device.id,
      device_identifier: device.device_identifier,
      device_name: device.device_name,
      cylinder_capacity_kg: settings.cylinder_capacity_kg,
      tare_weight_kg: settings.tare_weight_kg,
      low_gas_threshold: settings.low_gas_threshold,
      critical_gas_threshold: settings.critical_gas_threshold,
      updated_at: settings.updated_at,
      firmware_update: firmwareUpdate,
      server_time: new Date().toISOString(),
    });
  } catch (err) {
    console.error("get-device-config error:", err instanceof Error ? err.message : "unknown");
    return errorResponse("Internal server error", 500);
  }
});
