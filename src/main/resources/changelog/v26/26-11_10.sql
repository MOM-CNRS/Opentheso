-- Interrupteur de l'API V1 (obsolète), indépendant de l'API REST dans son ensemble.

ALTER TABLE instance_feature
    ADD COLUMN IF NOT EXISTS api_v1_enabled boolean NOT NULL DEFAULT true;
