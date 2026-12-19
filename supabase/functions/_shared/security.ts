import { createClient, SupabaseClient } from "https://esm.sh/@supabase/supabase-js@2.45.0";

export function createServiceRoleClient(): SupabaseClient {
  const url = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !serviceRoleKey) {
    throw new Error("Missing SUPABASE_URL or SUPABASE_SERVICE_ROLE_KEY environment variables.");
  }
  return createClient(url, serviceRoleKey, {
    auth: {
      autoRefreshToken: false,
      persistSession: false,
    },
  });
}

export async function getAuthenticatedUserId(req: Request): Promise<string | null> {
  const authHeader = req.headers.get("Authorization");
  if (!authHeader || !authHeader.startsWith("Bearer ")) {
    return null;
  }

  const url = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  if (!url || !anonKey) {
    throw new Error("Missing SUPABASE_URL or SUPABASE_ANON_KEY.");
  }

  const userClient = createClient(url, anonKey, {
    global: {
      headers: { Authorization: authHeader },
    },
    auth: {
      autoRefreshToken: false,
      persistSession: false,
    },
  });

  const { data, error } = await userClient.auth.getUser();
  if (error || !data.user) {
    return null;
  }
  return data.user.id;
}

export async function sha256Hex(input: string): Promise<string> {
  const bytes = new TextEncoder().encode(input);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

export function generateSecureDeviceToken(): string {
  const bytes = new Uint8Array(32);
  crypto.getRandomValues(bytes);
  const hex = Array.from(bytes)
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
  return `lpg_${hex}`;
}

export function constantTimeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  }
  return diff === 0;
}

export interface AuthenticatedDevice {
  id: string;
  user_id: string;
  device_name: string;
  device_identifier: string;
  device_token_hash: string;
}

export async function authenticateDeviceRequest(
  req: Request,
  adminClient: SupabaseClient,
): Promise<AuthenticatedDevice | null> {
  const rawToken = req.headers.get("x-device-token")?.trim();
  const deviceIdentifier = req.headers.get("x-device-id")?.trim();

  if (!rawToken || rawToken.length < 16) {
    return null;
  }

  const presentedHash = await sha256Hex(rawToken);

  let query = adminClient
    .from("devices")
    .select("id, user_id, device_name, device_identifier, device_token_hash")
    .eq("device_token_hash", presentedHash);

  if (deviceIdentifier) {
    query = query.eq("device_identifier", deviceIdentifier);
  }

  const { data, error } = await query.maybeSingle();
  if (error || !data) {
    return null;
  }

  if (!constantTimeEqual(data.device_token_hash, presentedHash)) {
    return null;
  }

  return data as AuthenticatedDevice;
}
