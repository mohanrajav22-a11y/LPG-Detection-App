-- Smart LPG Monitor - App & ESP32 OTA Update Support via Supabase

-- 1. Track ESP32 firmware version on each registered device
ALTER TABLE public.devices
    ADD COLUMN IF NOT EXISTS firmware_version TEXT;

-- 2. Android Application Releases (for in-app update checks & forced security updates)
CREATE TABLE IF NOT EXISTS public.app_releases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    platform TEXT NOT NULL DEFAULT 'android' CHECK (platform IN ('android')),
    latest_version_code INTEGER NOT NULL CHECK (latest_version_code >= 1),
    latest_version_name TEXT NOT NULL CHECK (char_length(trim(latest_version_name)) >= 1),
    min_supported_version_code INTEGER NOT NULL DEFAULT 1 CHECK (min_supported_version_code >= 1 AND min_supported_version_code <= latest_version_code),
    is_mandatory BOOLEAN NOT NULL DEFAULT false,
    release_notes TEXT NOT NULL DEFAULT '',
    download_url TEXT NOT NULL CHECK (download_url LIKE 'https://%'),
    sha256_checksum TEXT,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc', now())
);

CREATE INDEX IF NOT EXISTS idx_app_releases_platform_active
    ON public.app_releases (platform, is_active, latest_version_code DESC);

-- 3. ESP32 Firmware Releases (for Over-The-Air updates via Supabase Storage)
CREATE TABLE IF NOT EXISTS public.firmware_releases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    version_code INTEGER NOT NULL UNIQUE CHECK (version_code >= 1),
    version_name TEXT NOT NULL CHECK (char_length(trim(version_name)) >= 1),
    download_url TEXT NOT NULL CHECK (download_url LIKE 'https://%'),
    sha256_checksum TEXT,
    release_notes TEXT NOT NULL DEFAULT '',
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc', now())
);

CREATE INDEX IF NOT EXISTS idx_firmware_releases_active_version
    ON public.firmware_releases (is_active, version_code DESC);

-- 4. Row Level Security (clients can only READ active releases; publishing requires service_role/admin)
ALTER TABLE public.app_releases ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.firmware_releases ENABLE ROW LEVEL SECURITY;

CREATE POLICY "app_releases_select_active"
    ON public.app_releases FOR SELECT
    TO anon, authenticated
    USING (is_active = true);

CREATE POLICY "firmware_releases_select_active"
    ON public.firmware_releases FOR SELECT
    TO authenticated
    USING (is_active = true);

-- 5. Storage Buckets for hosting APK updates and ESP32 .bin firmware images
INSERT INTO storage.buckets (id, name, public)
VALUES
    ('app-updates', 'app-updates', true),
    ('firmware-updates', 'firmware-updates', true)
ON CONFLICT (id) DO NOTHING;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'storage' AND tablename = 'objects' AND policyname = 'Public read app and firmware updates'
    ) THEN
        CREATE POLICY "Public read app and firmware updates"
            ON storage.objects FOR SELECT
            TO anon, authenticated
            USING (bucket_id IN ('app-updates', 'firmware-updates'));
    END IF;
END;
$$;
