-- Journal unique des modifications d'un concept, avec l'ancienne et la nouvelle valeur.
-- Remplace à terme term_historique, non_preferred_term_historique, note_historique
-- et hierarchical_relationship_historique, dont l'historique est repris ci-dessous.

CREATE TABLE IF NOT EXISTS concept_change_log (
    id           bigserial PRIMARY KEY,
    id_thesaurus varchar     NOT NULL,
    id_concept   varchar     NOT NULL,
    element      varchar(30) NOT NULL,   -- label, synonym, note, relation, collection, facet, alignment...
    item_key     varchar,                -- élément précis : id du terme, type de note, concept cible...
    lang         varchar,                -- comme term.lang : zh-Latn-pinyin dépasse 10 caractères
    action       varchar(10) NOT NULL,   -- ADD, UPDATE, DELETE
    old_value    text,
    new_value    text,
    detail       varchar,                -- type de note, rôle de la relation, forme cachée...
    id_user      integer,
    changed_at   timestamp   NOT NULL DEFAULT now(),
    origin       varchar(20) NOT NULL DEFAULT 'ui'
);

CREATE INDEX IF NOT EXISTS idx_concept_change_log_concept
    ON concept_change_log (id_thesaurus, id_concept, changed_at DESC);

-- Reprise de l'existant (l'ancienne valeur est reconstituée plus bas quand c'est possible)

INSERT INTO concept_change_log (id_thesaurus, id_concept, element, item_key, lang, action, new_value, id_user, changed_at, origin)
SELECT th.id_thesaurus, pt.id_concept, 'label', th.id_term, th.lang,
       CASE WHEN LOWER(th.action) IN ('new', 'add') THEN 'ADD'
            WHEN LOWER(th.action) IN ('delete', 'del') THEN 'DELETE'
            ELSE 'UPDATE' END,
       th.lexical_value, th.id_user, COALESCE(th.modified, now()), 'reprise'
FROM term_historique th
JOIN preferred_term pt ON pt.id_term = th.id_term AND pt.id_thesaurus = th.id_thesaurus;

INSERT INTO concept_change_log (id_thesaurus, id_concept, element, item_key, lang, action, new_value, detail, id_user, changed_at, origin)
SELECT h.id_thesaurus, pt.id_concept, 'synonym', h.id_term, h.lang,
       CASE WHEN LOWER(h.action) IN ('new', 'add') THEN 'ADD'
            WHEN LOWER(h.action) IN ('delete', 'del') THEN 'DELETE'
            ELSE 'UPDATE' END,
       h.lexical_value, CASE WHEN h.hiden THEN 'hidden' END, h.id_user, COALESCE(h.modified, now()), 'reprise'
FROM non_preferred_term_historique h
JOIN preferred_term pt ON pt.id_term = h.id_term AND pt.id_thesaurus = h.id_thesaurus;

INSERT INTO concept_change_log (id_thesaurus, id_concept, element, item_key, lang, action, new_value, detail, id_user, changed_at, origin)
SELECT n.id_thesaurus, COALESCE(NULLIF(n.id_concept, ''), pt.id_concept), 'note', n.notetypecode, n.lang,
       CASE WHEN LOWER(n.action_performed) IN ('new', 'add', 'insert') THEN 'ADD'
            WHEN LOWER(n.action_performed) IN ('delete', 'del') THEN 'DELETE'
            ELSE 'UPDATE' END,
       n.lexicalvalue, n.notetypecode, n.id_user, COALESCE(n.modified, now()), 'reprise'
FROM note_historique n
LEFT JOIN preferred_term pt ON pt.id_term = n.id_term AND pt.id_thesaurus = n.id_thesaurus
WHERE COALESCE(NULLIF(n.id_concept, ''), pt.id_concept) IS NOT NULL;

INSERT INTO concept_change_log (id_thesaurus, id_concept, element, item_key, action, new_value, detail, id_user, changed_at, origin)
SELECT r.id_thesaurus, r.id_concept1, 'relation', r.id_concept2,
       CASE WHEN LOWER(r.action) IN ('new', 'add') THEN 'ADD'
            WHEN LOWER(r.action) IN ('delete', 'del') THEN 'DELETE'
            ELSE 'UPDATE' END,
       r.id_concept2, r.role, r.id_user, COALESCE(r.modified, now()), 'reprise'
FROM hierarchical_relationship_historique r
WHERE r.id_concept1 IS NOT NULL;

-- Ancienne valeur des modifications reprises : valeur précédente du même libellé ou de la même note
UPDATE concept_change_log l
SET old_value = p.previous
FROM (
    SELECT id, LAG(new_value) OVER (
        PARTITION BY id_thesaurus, id_concept, element, item_key, lang ORDER BY changed_at, id
    ) AS previous
    FROM concept_change_log
    WHERE element IN ('label', 'note')
) p
WHERE l.id = p.id AND l.action = 'UPDATE' AND l.old_value IS NULL AND p.previous IS NOT NULL;
