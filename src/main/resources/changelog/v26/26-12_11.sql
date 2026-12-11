-- =====================================================================
-- 26.12.11 : forme unique des adresses de base des thésaurus
-- =====================================================================
-- chemin_site  (URL du site local)   : toujours un seul « / » final.
-- original_uri (URI d'exportation)   : jamais de « / » final.
-- Les fonctions SQL et l'application ajoutent « ?idc=… » à la première et
-- « /?idc=… » ou « /ark… » à la seconde : http://hote et http://hote/
-- donnaient des liens différents, parfois avec un double « / ».
-- Même règle que la classe Java BaseUrls. Les valeurs vides ne changent pas.
-- =====================================================================

UPDATE preferences
SET chemin_site = regexp_replace(btrim(chemin_site, E' \t\r\n'), '/+$', '') || '/'
WHERE btrim(chemin_site, E' \t\r\n/') <> ''
  AND chemin_site <> regexp_replace(btrim(chemin_site, E' \t\r\n'), '/+$', '') || '/';

UPDATE preferences
SET original_uri = regexp_replace(btrim(original_uri, E' \t\r\n'), '/+$', '')
WHERE btrim(original_uri, E' \t\r\n/') <> ''
  AND original_uri <> regexp_replace(btrim(original_uri, E' \t\r\n'), '/+$', '');
