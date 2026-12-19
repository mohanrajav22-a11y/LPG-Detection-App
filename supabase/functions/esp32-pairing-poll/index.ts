import { corsHeaders, errorResponse, jsonResponse } from "../_shared/cors.ts";
import { constantTimeEqual, createServiceRoleClient, sha256Hex } from "../_shared/security.ts";

interface PairingPollPayload {
  device_identifier: string;
  claim_secret: string;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return errorResponse("Method not allowed", 405);
  }

  try {
    const body = (await req.json()) as PairingPollPayload;
    const deviceIdentifier = body.device_identifier?.trim();
    const claimSecret = body.claim_secret?.trim();

    if (!deviceIdentifier || !claimSecret) {
      return errorResponse("device_identifier and claim_secret are required.", 400);
    }

    const adminClient = createServiceRoleClient();
    const { data: row, error } = await adminClient
      .from("device_pairing_requests")
      .select("*")
      .eq("device_identifier", deviceIdentifier)
      .maybeSingle();

    if (error || !row) {
      return errorResponse("Pairing session not found.", 404);
    }

    const presentedHash = await sha256Hex(claimSecret);
    if (!constantTimeEqual(row.claim_secret_hash, presentedHash)) {
      return errorResponse("Invalid pairing claim secret.", 401);
    }

    if (new Date(row.expires_at).getTime() < Date.now()) {
      return errorResponse("Pairing session expired. Re-initializing.", 410);
    }

    if (row.status === "paired" && row.pending_device_token) {
      const issuedToken = row.pending_device_token as string;

      // Clear token immediately after single delivery to ESP32
      await adminClient
        .from("device_pairing_requests")
        .update({
          status: "completed",
          pending_device_token: null,
        })
        .eq("device_identifier", deviceIdentifier);

      return jsonResponse({
        status: "paired",
        device_token: issuedToken,
      });
    }

    return jsonResponse({
      status: row.status,
    });
  } catch (err) {
    console.error("esp32-pairing-poll error:", err instanceof Error ? err.message : "unknown");
    return errorResponse("Internal server error", 500);
  }
});
