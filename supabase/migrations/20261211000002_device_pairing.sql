-- Smart LPG Monitor - LCD Device ID Pairing Support

CREATE TABLE IF NOT EXISTS public.device_pairing_requests (
    device_identifier TEXT PRIMARY KEY CHECK (char_length(trim(device_identifier)) >= 3 AND char_length(device_identifier) <= 64),
    claim_secret_hash TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'paired', 'completed')),
    paired_user_id UUID REFERENCES public.profiles(id) ON DELETE CASCADE,
    pending_device_token TEXT,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc', now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc', now())
);

CREATE INDEX IF NOT EXISTS idx_device_pairing_requests_status_expires
    ON public.device_pairing_requests (status, expires_at);

DROP TRIGGER IF EXISTS trg_device_pairing_requests_updated_at ON public.device_pairing_requests;
CREATE TRIGGER trg_device_pairing_requests_updated_at
    BEFORE UPDATE ON public.device_pairing_requests
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

-- Strict RLS: only service_role inside Edge Functions can read/write pairing requests
ALTER TABLE public.device_pairing_requests ENABLE ROW LEVEL SECURITY;
