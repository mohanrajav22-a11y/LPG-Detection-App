import { corsHeaders, errorResponse, jsonResponse } from "../_shared/cors.ts";
import { dispatchFcmNotification } from "../_shared/fcm.ts";
import { constantTimeEqual, createServiceRoleClient } from "../_shared/security.ts";

const OFFLINE_TIMEOUT_SECONDS = 120;

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST" && req.method !== "GET") {
    return errorResponse("Method not allowed", 405);
  }

  try {
    const cronSecret = Deno.env.get("CRON_SECRET");
    const providedSecret = req.headers.get("x-cron-secret") ?? "";
    if (cronSecret && !constantTimeEqual(cronSecret, providedSecret)) {
      return errorResponse("Unauthorized cron trigger.", 401);
    }

    const adminClient = createServiceRoleClient();
    const cutoffIso = new Date(Date.now() - OFFLINE_TIMEOUT_SECONDS * 1000).toISOString();

    const { data: staleDevices, error: queryErr } = await adminClient
      .from("devices")
      .select("id, user_id, device_name, last_seen, connection_status")
      .eq("connection_status", "online")
      .lt("last_seen", cutoffIso);

    if (queryErr) {
      return errorResponse("Failed to query stale devices.", 500);
    }

    let markedOffline = 0;

    for (const device of staleDevices ?? []) {
      await adminClient
        .from("devices")
        .update({ connection_status: "offline" })
        .eq("id", device.id);

      const { data: alertState } = await adminClient
        .from("device_alert_states")
        .select("offline_active, last_notified_at")
        .eq("device_id", device.id)
        .maybeSingle();

      if (!alertState?.offline_active) {
        const { data: alertRow } = await adminClient
          .from("alerts")
          .insert({
            device_id: device.id,
            user_id: device.user_id,
            alert_type: "DEVICE_OFFLINE",
            message: "Your LPG monitoring device has stopped communicating.",
            severity: "MEDIUM",
            is_read: false,
          })
          .select("id")
          .single();

        const updatedNotified = {
          ...(alertState?.last_notified_at ?? {}),
          DEVICE_OFFLINE: new Date().toISOString(),
        };

        await adminClient.from("device_alert_states").upsert(
          {
            device_id: device.id,
            offline_active: true,
            last_notified_at: updatedNotified,
          },
          { onConflict: "device_id" },
        );

        if (alertRow) {
          await dispatchFcmNotification({
            adminClient,
            userId: device.user_id,
            deviceId: device.id,
            deviceName: device.device_name,
            alertId: alertRow.id,
            alertType: "DEVICE_OFFLINE",
          });
        }
      }

      markedOffline++;
    }

    return jsonResponse({
      checked_at: new Date().toISOString(),
      offline_timeout_seconds: OFFLINE_TIMEOUT_SECONDS,
      marked_offline_count: markedOffline,
    });
  } catch (err) {
    console.error("check-offline-devices error:", err instanceof Error ? err.message : "unknown");
    return errorResponse("Internal server error", 500);
  }
});
