-- =====================================================================
-- 26.12.08 : retrait de l'ancien serveur Ark distant
-- =====================================================================
-- Le serveur Ark distant (client ArkHelper2 / ArkClientRest) est remplacé
-- par OpenArk : ses réglages ne sont plus lus ni modifiables.
-- uri_ark est aussi supprimée : les URI Ark exportées (concepts, collections)
-- sont désormais toutes construites à partir de original_uri.
-- id_naan est conservée : l'import SKOS la renseigne et elle sert à l'URI du
-- thésaurus en mode Ark.
-- =====================================================================

ALTER TABLE preferences DROP COLUMN IF EXISTS use_ark;
ALTER TABLE preferences DROP COLUMN IF EXISTS server_ark;
ALTER TABLE preferences DROP COLUMN IF EXISTS user_ark;
ALTER TABLE preferences DROP COLUMN IF EXISTS pass_ark;
ALTER TABLE preferences DROP COLUMN IF EXISTS prefix_ark;
ALTER TABLE preferences DROP COLUMN IF EXISTS uri_ark;
