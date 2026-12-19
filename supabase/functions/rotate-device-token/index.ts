import { corsHeaders, errorResponse, jsonResponse } from "../_shared/cors.ts";
import {
  createServiceRoleClient,
  generateSecureDeviceToken,
  getAuthenticatedUserId,
  sha256Hex,
} from "../_shared/security.ts";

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

    const { device_id } = (await req.json()) as { device_id?: string };
    if (!device_id) {
      return errorResponse("device_id is required.", 400);
    }

    const adminClient = createServiceRoleClient();
    const { data: existing, error: findErr } = await adminClient
      .from("devices")
      .select("id, user_id")
      .eq("id", device_id)
      .maybeSingle();

    if (findErr || !existing) {
      return errorResponse("Device not found.", 404);
    }
    if (existing.user_id !== userId) {
      return errorResponse("Forbidden: you do not own this device.", 403);
    }

    const newToken = generateSecureDeviceToken();
    const newHash = await sha256Hex(newToken);

    const { error: updateErr } = await adminClient
      .from("devices")
      .update({ device_token_hash: newHash })
      .eq("id", device_id)
      .eq("user_id", userId);

    if (updateErr) {
      return errorResponse("Failed to rotate device token.", 500);
    }

    return jsonResponse({
      device_id,
      device_token: newToken,
      rotated_at: new Date().toISOString(),
    });
  } catch (err) {
    console.error("rotate-device-token error:", err instanceof Error ? err.message : "unknown");
    return errorResponse("Internal server error", 500);
  }
});
