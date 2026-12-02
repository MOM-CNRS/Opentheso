-- Clés API : empreinte indexée (HMAC-SHA256) pour retrouver une clé sans déchiffrer toutes celles de la table.
-- L'empreinte est posée par l'application (elle seule connaît la clé secrète) : à la régénération,
-- ou à la première utilisation d'une clé existante.
ALTER TABLE users ADD COLUMN IF NOT EXISTS apikey_hash varchar(64);
CREATE INDEX IF NOT EXISTS idx_users_apikey_hash ON users (apikey_hash);

-- Garde-fou : toute modification de la clé qui ne pose pas sa nouvelle empreinte efface l'ancienne,
-- pour qu'une empreinte ne désigne jamais une autre clé que celle enregistrée.
CREATE OR REPLACE FUNCTION users_apikey_hash_guard() RETURNS trigger AS $$
BEGIN
    IF NEW.apikey IS DISTINCT FROM OLD.apikey AND NEW.apikey_hash IS NOT DISTINCT FROM OLD.apikey_hash THEN
        NEW.apikey_hash := NULL;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_users_apikey_hash_guard ON users;
CREATE TRIGGER trg_users_apikey_hash_guard
    BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION users_apikey_hash_guard();
