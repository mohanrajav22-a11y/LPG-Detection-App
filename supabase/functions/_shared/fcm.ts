import { SupabaseClient } from "https://esm.sh/@supabase/supabase-js@2.45.0";

export type AlertType =
  | "LEAKAGE"
  | "LOW_GAS"
  | "CRITICAL_GAS"
  | "DEVICE_OFFLINE"
  | "SENSOR_ERROR";

export interface AlertNotificationContent {
  title: string;
  body: string;
  channelId: string;
  priority: "high" | "normal";
}

export const ALERT_NOTIFICATION_CONTENT: Record<AlertType, AlertNotificationContent> = {
  LEAKAGE: {
    title: "LPG LEAKAGE DETECTED!",
    body: "Possible LPG leakage detected. Follow the recommended emergency safety procedure.",
    channelId: "lpg_alerts_leakage",
    priority: "high",
  },
  LOW_GAS: {
    title: "LPG Level Low",
    body: "Your LPG cylinder is running low.",
    channelId: "lpg_alerts_general",
    priority: "high",
  },
  CRITICAL_GAS: {
    title: "LPG Almost Empty",
    body: "Your remaining LPG level is critically low.",
    channelId: "lpg_alerts_general",
    priority: "high",
  },
  DEVICE_OFFLINE: {
    title: "Device Disconnected",
    body: "Your LPG monitoring device has stopped communicating.",
    channelId: "lpg_alerts_general",
    priority: "high",
  },
  SENSOR_ERROR: {
    title: "Sensor Error",
    body: "Please inspect the monitoring device.",
    channelId: "lpg_alerts_general",
    priority: "high",
  },
};

interface FirebaseServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
}

function base64UrlEncode(input: Uint8Array | string): string {
  const bytes = typeof input === "string" ? new TextEncoder().encode(input) : input;
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function pemToPkcs8(pem: string): ArrayBuffer {
  const cleaned = pem
    .replace("-----BEGIN PRIVATE KEY-----", "")
    .replace("-----END PRIVATE KEY-----", "")
    .replace(/\s+/g, "");
  const binary = atob(cleaned);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

async function getFirebaseAccessToken(sa: FirebaseServiceAccount): Promise<string> {
  const nowSec = Math.floor(Date.now() / 1000);
  const header = base64UrlEncode(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = base64UrlEncode(
    JSON.stringify({
      iss: sa.client_email,
      scope: "https://www.googleapis.com/auth/firebase.messaging",
      aud: "https://oauth2.googleapis.com/token",
      iat: nowSec,
      exp: nowSec + 3600,
    }),
  );

  const signingInput = `${header}.${payload}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToPkcs8(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(signingInput),
  );
  const jwt = `${signingInput}.${base64UrlEncode(new Uint8Array(sig))}`;

  const tokenRes = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt,
    }),
  });

  if (!tokenRes.ok) {
    const errText = await tokenRes.text();
    throw new Error(`OAuth token exchange failed (${tokenRes.status}): ${errText}`);
  }

  const tokenJson = await tokenRes.json();
  return tokenJson.access_token as string;
}

async function isAlertPushEnabled(
  adminClient: SupabaseClient,
  userId: string,
  alertType: AlertType,
): Promise<boolean> {
  // Emergency leakage alerts are always dispatched for safety.
  if (alertType === "LEAKAGE") return true;

  const { data } = await adminClient
    .from("notification_preferences")
    .select("*")
    .eq("user_id", userId)
    .maybeSingle();

  if (!data) return true;

  switch (alertType) {
    case "LOW_GAS":
      return data.low_gas_alerts_enabled ?? true;
    case "CRITICAL_GAS":
      return data.critical_gas_alerts_enabled ?? true;
    case "DEVICE_OFFLINE":
      return data.device_offline_alerts_enabled ?? true;
    case "SENSOR_ERROR":
      return data.sensor_error_alerts_enabled ?? true;
    default:
      return true;
  }
}

export async function dispatchFcmNotification(params: {
  adminClient: SupabaseClient;
  userId: string;
  deviceId: string;
  deviceName: string;
  alertId: string;
  alertType: AlertType;
}): Promise<{ sent: number; skippedReason?: string }> {
  const { adminClient, userId, deviceId, deviceName, alertId, alertType } = params;

  const enabled = await isAlertPushEnabled(adminClient, userId, alertType);
  if (!enabled) {
    return { sent: 0, skippedReason: "disabled_by_user_preference" };
  }

  const saRaw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON");
  if (!saRaw) {
    console.warn("FIREBASE_SERVICE_ACCOUNT_JSON is not configured; skipping FCM push.");
    return { sent: 0, skippedReason: "missing_firebase_service_account" };
  }

  const { data: tokens, error: tokenErr } = await adminClient
    .from("user_fcm_tokens")
    .select("id, fcm_token")
    .eq("user_id", userId);

  if (tokenErr || !tokens || tokens.length === 0) {
    return { sent: 0, skippedReason: "no_registered_fcm_tokens" };
  }

  const sa = JSON.parse(saRaw) as FirebaseServiceAccount;
  const accessToken = await getFirebaseAccessToken(sa);
  const content = ALERT_NOTIFICATION_CONTENT[alertType];
  const endpoint = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;

  let sentCount = 0;

  for (const row of tokens) {
    const fcmPayload = {
      message: {
        token: row.fcm_token,
        notification: {
          title: content.title,
          body: `${content.body} (${deviceName})`,
        },
        data: {
          alert_id: alertId,
          alert_type: alertType,
          device_id: deviceId,
          device_name: deviceName,
          title: content.title,
          body: content.body,
        },
        android: {
          priority: "HIGH",
          notification: {
            channel_id: content.channelId,
            sound: "default",
            default_vibrate_timings: true,
          },
        },
      },
    };

    const res = await fetch(endpoint, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(fcmPayload),
    });

    if (res.ok) {
      sentCount++;
    } else {
      const errBody = await res.text();
      console.error(`FCM send error for token ${row.id}: ${res.status} ${errBody}`);
      if (errBody.includes("UNREGISTERED") || errBody.includes("NotRegistered")) {
        await adminClient.from("user_fcm_tokens").delete().eq("id", row.id);
      }
    }
  }

  return { sent: sentCount };
}
