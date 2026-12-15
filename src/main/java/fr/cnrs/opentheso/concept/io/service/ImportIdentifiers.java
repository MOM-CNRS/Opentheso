package fr.cnrs.opentheso.concept.io.service;

import fr.cnrs.opentheso.concept.write.persistence.ConceptCreationWriteRepository;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSRelation;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Identifiants des concepts importés (candidats, lot SKOS, liste tabulée) et liens (BT, NT, RT…) du fichier.
 *
 * <p>Un identifiant qui a sa propre ligne dans le fichier est une clé locale ; un identifiant seulement cité dans
 * une relation désigne un concept existant du thésaurus. Les liens vers un identifiant introuvable sont ignorés.</p>
 *
 * <p>En mode « générer », chaque concept du fichier reçoit un nouvel identifiant (règle du thésaurus, comme une
 * saisie à la main) : la table d'équivalence du document fait pointer son URI et sa clé locale vers ce nouvel
 * identifiant, ce qui suffit au moteur d'import pour écrire le concept et ses liens.</p>
 */
@Component
@RequiredArgsConstructor
public class ImportIdentifiers {

    /** Relations hiérarchiques et associatives écrites par l'import. */
    static final Set<Integer> LINK_PROPERTIES = Set.of(
            SKOSProperty.BROADER, SKOSProperty.BROADER_GENERIC, SKOSProperty.BROADER_INSTANTIAL,
            SKOSProperty.BROADER_PARTITIVE, SKOSProperty.NARROWER, SKOSProperty.NARROWER_GENERIC,
            SKOSProperty.NARROWER_INSTANTIAL, SKOSProperty.NARROWER_PARTITIVE, SKOSProperty.RELATED,
            SKOSProperty.RELATED_HAS_PART, SKOSProperty.RELATED_PART_OF);

    private final ConceptCreationWriteRepository conceptCreationWriteRepository;

    /** Ce que l'import fera, sans rien écrire. */
    public Plan plan(SKOSXmlDocument document, String thesaurusId, boolean generateIds) {
        List<SKOSResource> concepts = concepts(document);
        Keys keys = keysOf(document, concepts);
        int alreadyPresent = 0;
        if (!generateIds) {
            for (SKOSResource resource : concepts) {
                if (exists(thesaurusId, keys.localIdOf(resource))) {
                    alreadyPresent++;
                }
            }
        }
        int internal = 0;
        int existing = 0;
        Set<String> missing = new LinkedHashSet<>();
        Map<String, Boolean> existsCache = new HashMap<>();
        for (SKOSResource resource : concepts) {
            for (SKOSRelation relation : links(resource)) {
                switch (classify(relation.getTargetUri(), keys, thesaurusId, existsCache)) {
                    case INTERNAL -> internal++;
                    case EXISTING -> existing++;
                    case MISSING -> missing.add(idFromUri(relation.getTargetUri()));
                }
            }
        }
        return new Plan(concepts.size(), alreadyPresent, internal, existing, List.copyOf(missing));
    }

    /**
     * Prépare le document avant l'import : retire les liens introuvables et, en mode « générer »,
     * attribue un nouvel identifiant à chaque concept du fichier.
     *
     * @return nombre de liens retirés
     */
    public int prepare(SKOSXmlDocument document, String thesaurusId, boolean generateIds) {
        List<SKOSResource> concepts = concepts(document);
        Keys keys = keysOf(document, concepts);
        Map<String, Boolean> existsCache = new HashMap<>();
        int removed = 0;
        for (SKOSResource resource : concepts) {
            List<SKOSRelation> relations = resource.getRelationsList();
            if (relations == null) {
                continue;
            }
            int before = relations.size();
            relations.removeIf(relation -> LINK_PROPERTIES.contains(relation.getProperty())
                    && classify(relation.getTargetUri(), keys, thesaurusId, existsCache) == Target.MISSING);
            removed += before - relations.size();
        }
        if (generateIds) {
            assignNewIds(document, thesaurusId, concepts, keys);
        }
        return removed;
    }

    /** Une ligne d'une liste tabulée : son identifiant et ses listes de liens (modifiées en place). */
    public record LinkedRow(String id, List<List<String>> links) {
    }

    /** Ce que l'import d'une liste tabulée fera, sans rien écrire. */
    public Plan planRows(List<LinkedRow> rows, String thesaurusId, boolean generateIds) {
        Keys keys = keysOf(rows);
        Map<String, Boolean> existsCache = new HashMap<>();
        int alreadyPresent = 0;
        if (!generateIds) {
            for (LinkedRow row : rows) {
                if (StringUtils.isNotBlank(row.id()) && exists(thesaurusId, row.id().trim(), existsCache)) {
                    alreadyPresent++;
                }
            }
        }
        int internal = 0;
        int existing = 0;
        Set<String> missing = new LinkedHashSet<>();
        for (LinkedRow row : rows) {
            for (List<String> targets : row.links()) {
                for (String target : targets) {
                    switch (classify(target, keys, thesaurusId, existsCache)) {
                        case INTERNAL -> internal++;
                        case EXISTING -> existing++;
                        case MISSING -> missing.add(StringUtils.trimToEmpty(target));
                    }
                }
            }
        }
        return new Plan(rows.size(), alreadyPresent, internal, existing, List.copyOf(missing));
    }

    /**
     * Prépare une liste tabulée avant l'import : retire les liens introuvables et, en mode « générer »,
     * donne un nouvel identifiant à chaque ligne et réécrit les liens qui la citent.
     *
     * @return les nouveaux identifiants, dans l'ordre des lignes (vide en mode « conserver »)
     */
    public List<String> prepareRows(List<LinkedRow> rows, String thesaurusId, boolean generateIds) {
        Keys keys = keysOf(rows);
        Map<String, Boolean> existsCache = new HashMap<>();
        for (LinkedRow row : rows) {
            for (List<String> targets : row.links()) {
                targets.removeIf(target -> classify(target, keys, thesaurusId, existsCache) == Target.MISSING);
            }
        }
        if (!generateIds) {
            return List.of();
        }
        Map<String, String> newIdByOld = new HashMap<>();
        List<String> newIds = new ArrayList<>();
        Set<String> given = new HashSet<>();
        for (LinkedRow row : rows) {
            String newId = newId(thesaurusId, given);
            newIds.add(newId);
            if (StringUtils.isNotBlank(row.id())) {
                newIdByOld.putIfAbsent(row.id().trim(), newId);
            }
        }
        for (LinkedRow row : rows) {
            for (List<String> targets : row.links()) {
                targets.replaceAll(target -> {
                    String key = StringUtils.trimToEmpty(target);
                    return newIdByOld.getOrDefault(key, newIdByOld.getOrDefault(idFromUri(key), target));
                });
            }
        }
        return newIds;
    }

    /** Vrai si le thésaurus a déjà un concept avec cet identifiant. */
    public boolean exists(String thesaurusId, String conceptId) {
        return StringUtils.isNotBlank(conceptId) && conceptCreationWriteRepository.existsConcept(thesaurusId, conceptId);
    }

    private boolean exists(String thesaurusId, String conceptId, Map<String, Boolean> existsCache) {
        return existsCache.computeIfAbsent(conceptId, id -> exists(thesaurusId, id));
    }

    private String newId(String thesaurusId, Set<String> given) {
        String newId = conceptCreationWriteRepository.generateConceptId(thesaurusId, null);
        while (!given.add(newId)) {
            newId = conceptCreationWriteRepository.generateConceptId(thesaurusId, null);
        }
        return newId;
    }

    private static Keys keysOf(List<LinkedRow> rows) {
        Keys keys = new Keys(new HashSet<>(), new HashSet<>(), new HashMap<>());
        for (LinkedRow row : rows) {
            if (StringUtils.isNotBlank(row.id())) {
                keys.localIds.add(row.id().trim());
            }
        }
        return keys;
    }

    private void assignNewIds(SKOSXmlDocument document, String thesaurusId, List<SKOSResource> concepts, Keys keys) {
        Map<String, String> equivalence = document.getEquivalenceUriArkHandle();
        Set<String> given = new HashSet<>();
        for (SKOSResource resource : concepts) {
            String newId = newId(thesaurusId, given);
            String localId = keys.localIdOf(resource);
            String identifier = StringUtils.trimToNull(resource.getIdentifier());
            equivalence.put(resource.getUri(), newId);
            // Les liens du fichier citent souvent la clé locale (« 003 ») plutôt que l'URI.
            putAlias(equivalence, localId, newId, keys);
            putAlias(equivalence, identifier, newId, keys);
            resource.setIdentifier(newId);
        }
    }

    private static void putAlias(Map<String, String> equivalence, String alias, String newId, Keys keys) {
        if (StringUtils.isNotBlank(alias) && !keys.uris.contains(alias)) {
            equivalence.put(alias, newId);
        }
    }

    private Target classify(String targetUri, Keys keys, String thesaurusId, Map<String, Boolean> existsCache) {
        if (StringUtils.isBlank(targetUri)) {
            return Target.MISSING;
        }
        String target = targetUri.trim();
        String targetId = idFromUri(target);
        if (keys.uris.contains(target) || keys.localIds.contains(target) || keys.localIds.contains(targetId)) {
            return Target.INTERNAL;
        }
        return exists(thesaurusId, targetId, existsCache) ? Target.EXISTING : Target.MISSING;
    }

    private static List<SKOSRelation> links(SKOSResource resource) {
        if (resource.getRelationsList() == null) {
            return List.of();
        }
        return resource.getRelationsList().stream()
                .filter(relation -> LINK_PROPERTIES.contains(relation.getProperty()))
                .toList();
    }

    private static List<SKOSResource> concepts(SKOSXmlDocument document) {
        return document == null || document.getConceptList() == null ? List.of() : document.getConceptList();
    }

    private static Keys keysOf(SKOSXmlDocument document, List<SKOSResource> concepts) {
        Map<String, String> equivalence = document == null || document.getEquivalenceUriArkHandle() == null
                ? Map.of() : document.getEquivalenceUriArkHandle();
        Keys keys = new Keys(new HashSet<>(), new HashSet<>(), new HashMap<>());
        for (SKOSResource resource : concepts) {
            String uri = StringUtils.trimToEmpty(resource.getUri());
            String localId = StringUtils.defaultIfBlank(equivalence.get(uri), idFromUri(uri));
            keys.uris.add(uri);
            keys.localIds.add(localId);
            if (StringUtils.isNotBlank(resource.getIdentifier())) {
                keys.localIds.add(resource.getIdentifier().trim());
            }
            keys.localIdByUri.put(uri, localId);
        }
        return keys;
    }

    /** Même lecture d'une URI que le moteur d'import (idc=, idg=, idf=, fragment ou dernier segment). */
    public static String idFromUri(String uri) {
        if (uri == null) {
            return "";
        }
        String value = uri.trim();
        for (String param : List.of("idc=", "idg=", "idf=")) {
            int at = value.indexOf(param);
            if (at >= 0) {
                String rest = value.substring(at + param.length());
                int amp = rest.indexOf('&');
                return fr.cnrs.opentheso.utils.StringUtils.normalizeStringForIdentifier(amp >= 0 ? rest.substring(0, amp) : rest);
            }
        }
        value = value.contains("#") ? value.substring(value.indexOf('#') + 1) : value.substring(value.lastIndexOf('/') + 1);
        return fr.cnrs.opentheso.utils.StringUtils.normalizeStringForIdentifier(value);
    }

    private enum Target { INTERNAL, EXISTING, MISSING }

    private record Keys(Set<String> uris, Set<String> localIds, Map<String, String> localIdByUri) {
        String localIdOf(SKOSResource resource) {
            return localIdByUri.getOrDefault(StringUtils.trimToEmpty(resource.getUri()), "");
        }
    }

    /**
     * @param concepts       concepts du fichier
     * @param alreadyPresent en mode « conserver » : identifiants déjà dans le thésaurus (non importés)
     * @param internalLinks  liens entre lignes du fichier
     * @param existingLinks  liens vers des concepts existants du thésaurus
     * @param missingIds     identifiants cités introuvables (liens ignorés)
     */
    public record Plan(int concepts, int alreadyPresent, int internalLinks, int existingLinks, List<String> missingIds)
            implements java.io.Serializable {
        public static Plan empty() {
            return new Plan(0, 0, 0, 0, new ArrayList<>());
        }
    }
}
