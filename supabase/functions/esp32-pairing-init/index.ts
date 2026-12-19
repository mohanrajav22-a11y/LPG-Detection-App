import { corsHeaders, errorResponse, jsonResponse } from "../_shared/cors.ts";
import { createServiceRoleClient, sha256Hex } from "../_shared/security.ts";

interface PairingInitPayload {
  device_identifier: string;
  claim_secret: string;
}

const PAIRING_TTL_MINUTES = 15;

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return errorResponse("Method not allowed", 405);
  }

  try {
    const body = (await req.json()) as PairingInitPayload;
    const deviceIdentifier = body.device_identifier?.trim();
    const claimSecret = body.claim_secret?.trim();

    if (!deviceIdentifier || deviceIdentifier.length < 3 || deviceIdentifier.length > 64) {
      return errorResponse("Valid device_identifier is required.", 400);
    }
    if (!claimSecret || claimSecret.length < 16) {
      return errorResponse("Valid claim_secret (min 16 chars) is required.", 400);
    }

    const adminClient = createServiceRoleClient();
    const claimSecretHash = await sha256Hex(claimSecret);
    const expiresAt = new Date(Date.now() + PAIRING_TTL_MINUTES * 60 * 1000).toISOString();

    const { error } = await adminClient
      .from("device_pairing_requests")
      .upsert(
        {
          device_identifier: deviceIdentifier,
          claim_secret_hash: claimSecretHash,
          status: "pending",
          paired_user_id: null,
          pending_device_token: null,
          expires_at: expiresAt,
        },
        { onConflict: "device_identifier" },
      );

    if (error) {
      return errorResponse("Failed to initialize pairing session.", 500);
    }

    return jsonResponse({
      device_identifier: deviceIdentifier,
      status: "pending",
      expires_at: expiresAt,
    });
  } catch (err) {
    console.error("esp32-pairing-init error:", err instanceof Error ? err.message : "unknown");
    return errorResponse("Internal server error", 500);
  }
});
