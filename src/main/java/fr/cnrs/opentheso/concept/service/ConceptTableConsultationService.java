package fr.cnrs.opentheso.concept.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.entites.Preferences;
import fr.cnrs.opentheso.repositories.PreferencesRepository;
import fr.cnrs.opentheso.candidat.model.CandidatStatusCode;
import fr.cnrs.opentheso.concept.model.ConceptTableCollection;
import fr.cnrs.opentheso.concept.model.ConceptTableRow;
import fr.cnrs.opentheso.concept.model.ConceptTableRowsResponse;
import fr.cnrs.opentheso.concept.policy.ConceptStatusPolicy;
import fr.cnrs.opentheso.shared.repository.CollectionTreeQueryRepository;
import fr.cnrs.opentheso.shared.repository.ConceptTableQueryRepository;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import fr.cnrs.opentheso.concept.model.ConceptTreeNodeKinds;

@Service
public class ConceptTableConsultationService {

    /**
     * Garde-fou : le tableau filtre, trie et exporte dans le navigateur, il lui faut donc tout le thésaurus.
     */
    static final int MAX_ROWS = 100_000;
    static final int PATH_DEPTH_CAP = 32;
    static final String ALT_SEPARATOR = " · ";

    private final ConceptTableQueryRepository conceptTableQueryRepository;
    private final CollectionTreeQueryRepository collectionTreeQueryRepository;
    private final AuthenticatedUserSource authenticatedUserSource;
    private final PreferencesRepository preferencesRepository;

    public ConceptTableConsultationService(
            ConceptTableQueryRepository conceptTableQueryRepository,
            CollectionTreeQueryRepository collectionTreeQueryRepository,
            AuthenticatedUserSource authenticatedUserSource,
            PreferencesRepository preferencesRepository
    ) {
        this.conceptTableQueryRepository = conceptTableQueryRepository;
        this.collectionTreeQueryRepository = collectionTreeQueryRepository;
        this.authenticatedUserSource = authenticatedUserSource;
        this.preferencesRepository = preferencesRepository;
    }

    @Transactional(readOnly = true)
    public ConceptTableRowsResponse loadRows(String thesaurusId, String lang) {
        if (StringUtils.isAnyBlank(thesaurusId, lang)) {
            return new ConceptTableRowsResponse(List.of(), false);
        }
        boolean includeCandidates = shouldIncludeCandidates(thesaurusId);
        List<Object[]> raw = conceptTableQueryRepository.findTableConceptRows(
                thesaurusId, lang, includeCandidates, MAX_ROWS + 1);
        boolean truncated = raw.size() > MAX_ROWS;
        if (truncated) {
            raw = new ArrayList<>(raw.subList(0, MAX_ROWS));
        }
        Map<String, String> parentOf = new HashMap<>();
        Map<String, String> parentLabel = new HashMap<>();
        for (Object[] edge : conceptTableQueryRepository.findBroaderEdges(thesaurusId, lang)) {
            String childId = str(edge, 0);
            if (childId.isEmpty() || parentOf.containsKey(childId)) {
                continue;
            }
            String parentId = str(edge, 1);
            parentOf.put(childId, parentId);
            parentLabel.putIfAbsent(parentId, str(edge, 2));
        }
        boolean loggedIn = authenticatedUserSource.isLoggedIn();
        Map<String, String> altLabelsOf = new HashMap<>();
        Map<String, String> hiddenLabelsOf = new HashMap<>();
        collectAltLabels(thesaurusId, lang, loggedIn, altLabelsOf, hiddenLabelsOf);
        Map<String, String> definitionOf = toMap(conceptTableQueryRepository.findDefinitions(thesaurusId, lang));
        Map<String, String> prefLangsOf = toMap(conceptTableQueryRepository.findPrefLabelLangs(thesaurusId));
        Map<String, Integer> alignmentsOf = new HashMap<>();
        for (Object[] a : conceptTableQueryRepository.findAlignmentCounts(thesaurusId)) {
            alignmentsOf.put(str(a, 0), toInt(a, 1));
        }
        List<String> thesaurusLangs = conceptTableQueryRepository.findThesaurusLangs(thesaurusId);
        List<ConceptTableCollection> collections = sortedCollections(thesaurusId, lang, loggedIn);
        Map<String, List<String>> collectionsOf = collectionsByConcept(thesaurusId, collections);
        Set<String> usedCollections = new HashSet<>();
        List<ConceptTableRow> rows = new ArrayList<>(raw.size());
        for (Object[] row : raw) {
            String id = str(row, 0);
            String label = str(row, 1);
            if (label.isEmpty()) {
                label = id;
            }
            String notation = str(row, 2);
            String dbStatus = str(row, 3);
            String typeCode = str(row, 4);
            String typeLabel = typeLabel(str(row, 5), typeCode);
            int candidatStatus = toInt(row, 6);
            String uiStatus = uiStatus(dbStatus, candidatStatus);
            List<String> conceptCollections = collectionsOf.getOrDefault(id, List.of());
            usedCollections.addAll(conceptCollections);
            rows.add(new ConceptTableRow(
                    id,
                    label,
                    uiStatus,
                    statusLabel(uiStatus),
                    typeLabel,
                    notation,
                    pathFor(id, parentOf, parentLabel),
                    str(row, 7),
                    str(row, 8),
                    altLabelsOf.getOrDefault(id, ""),
                    hiddenLabelsOf.getOrDefault(id, ""),
                    str(row, 9),
                    str(row, 10),
                    str(row, 11),
                    str(row, 12),
                    translations(prefLangsOf.get(id), thesaurusLangs),
                    missingLangs(prefLangsOf.get(id), thesaurusLangs),
                    definitionOf.getOrDefault(id, ""),
                    alignmentsOf.getOrDefault(id, 0),
                    conceptCollections
            ));
        }
        return new ConceptTableRowsResponse(List.copyOf(rows), truncated,
                collections.stream().filter(c -> usedCollections.contains(c.id())).toList());
    }

    /** Collections visibles du thésaurus, triées par libellé ; les privées seulement pour un utilisateur connecté. */
    private List<ConceptTableCollection> sortedCollections(String thesaurusId, String lang, boolean includePrivate) {
        Collator collator = Collator.getInstance(Locale.forLanguageTag(lang));
        return collectionTreeQueryRepository.findAllGroups(thesaurusId, lang, includePrivate).stream()
                .map(g -> new ConceptTableCollection(str(g, 0), StringUtils.firstNonBlank(str(g, 1), str(g, 0))))
                .sorted(Comparator.comparing(ConceptTableCollection::label, collator)
                        .thenComparing(ConceptTableCollection::id))
                .toList();
    }

    /**
     * Identifiants des collections de chaque concept, dans l'ordre des libellés et sans doublon.
     * La casse des identifiants diffère parfois entre {@code concept_group} et {@code concept_group_concept}.
     */
    private Map<String, List<String>> collectionsByConcept(String thesaurusId,
                                                           List<ConceptTableCollection> collections) {
        if (collections.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> rankOf = new HashMap<>();
        for (int i = 0; i < collections.size(); i++) {
            rankOf.putIfAbsent(collections.get(i).id().toLowerCase(Locale.ROOT), i);
        }
        Map<String, Set<Integer>> ranks = new HashMap<>();
        for (Object[] link : conceptTableQueryRepository.findConceptCollections(thesaurusId)) {
            Integer rank = rankOf.get(str(link, 1).toLowerCase(Locale.ROOT));
            if (rank != null) {
                ranks.computeIfAbsent(str(link, 0), k -> new TreeSet<>()).add(rank);
            }
        }
        Map<String, List<String>> out = new HashMap<>();
        ranks.forEach((conceptId, set) -> out.put(conceptId, set.stream().map(i -> collections.get(i).id()).toList()));
        return out;
    }

    /**
     * Synonymes par concept, joints par {@value #ALT_SEPARATOR} ; les cachés à part,
     * et seulement pour un utilisateur connecté.
     */
    private void collectAltLabels(String thesaurusId, String lang, boolean loggedIn,
                                  Map<String, String> altOut, Map<String, String> hiddenOut) {
        for (Object[] alt : conceptTableQueryRepository.findAltLabels(thesaurusId, lang, loggedIn)) {
            String conceptId = str(alt, 0);
            String value = str(alt, 1).trim();
            if (conceptId.isEmpty() || value.isEmpty()) {
                continue;
            }
            Map<String, String> target = Boolean.parseBoolean(str(alt, 2)) ? hiddenOut : altOut;
            target.merge(conceptId, value, (a, b) -> a + ALT_SEPARATOR + b);
        }
    }

    /** {@code n/N} : langues du thésaurus ayant un libellé préférentiel sur le nombre de langues du thésaurus. */
    static String translations(String prefLangs, List<String> thesaurusLangs) {
        if (thesaurusLangs == null || thesaurusLangs.isEmpty()) {
            return "";
        }
        Set<String> have = langSet(prefLangs);
        long n = thesaurusLangs.stream().filter(have::contains).count();
        return n + "/" + thesaurusLangs.size();
    }

    /** Langues du thésaurus sans libellé préférentiel pour ce concept, ex. {@code de, it}. */
    static String missingLangs(String prefLangs, List<String> thesaurusLangs) {
        if (thesaurusLangs == null || thesaurusLangs.isEmpty()) {
            return "";
        }
        Set<String> have = langSet(prefLangs);
        return String.join(", ", thesaurusLangs.stream().filter(l -> !have.contains(l)).toList());
    }

    private static Set<String> langSet(String csv) {
        Set<String> out = new HashSet<>();
        if (StringUtils.isNotBlank(csv)) {
            for (String l : csv.split(",")) {
                if (!l.isBlank()) {
                    out.add(l.trim());
                }
            }
        }
        return out;
    }

    private static Map<String, String> toMap(List<Object[]> rows) {
        Map<String, String> out = new HashMap<>();
        if (rows != null) {
            for (Object[] r : rows) {
                String k = str(r, 0);
                if (!k.isEmpty()) {
                    out.putIfAbsent(k, str(r, 1));
                }
            }
        }
        return out;
    }

    static String uiStatus(String dbStatus, int candidatStatus) {
        if (candidatStatus == CandidatStatusCode.REJECTED) {
            return "rejete";
        }
        if (candidatStatus == CandidatStatusCode.ACCEPTED) {
            return ConceptStatusPolicy.isDeprecated(dbStatus) ? ConceptTreeNodeKinds.DEPRECIE : "insere";
        }
        if ("CA".equalsIgnoreCase(StringUtils.trimToEmpty(dbStatus))) {
            return "candidat";
        }
        if (ConceptStatusPolicy.isDeprecated(dbStatus)) {
            return ConceptTreeNodeKinds.DEPRECIE;
        }
        return "valide";
    }

    static String statusLabel(String uiStatus) {
        return switch (uiStatus) {
            case "candidat" -> "Candidat";
            case "insere" -> I18n.tr("java.svc.insere");
            case "rejete" -> I18n.tr("java.svc.rejete");
            case ConceptTreeNodeKinds.DEPRECIE -> "Déprécié";
            default -> "Normal";
        };
    }

    static String pathFor(String conceptId, Map<String, String> parentOf, Map<String, String> parentLabel) {
        if (StringUtils.isBlank(conceptId)) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String current = parentOf.get(conceptId);
        int depth = 0;
        while (StringUtils.isNotBlank(current) && depth++ < PATH_DEPTH_CAP && seen.add(current)) {
            String label = parentLabel.get(current);
            parts.add(StringUtils.isBlank(label) ? current : label);
            current = parentOf.get(current);
        }
        if (parts.isEmpty()) {
            return "";
        }
        StringBuilder path = new StringBuilder(parts.get(parts.size() - 1));
        for (int i = parts.size() - 2; i >= 0; i--) {
            path.append(" › ").append(parts.get(i));
        }
        return path.toString();
    }

    private static String typeLabel(String dbLabel, String typeCode) {
        if (StringUtils.isNotBlank(dbLabel)) {
            return dbLabel;
        }
        if (StringUtils.isBlank(typeCode) || "concept".equalsIgnoreCase(typeCode)) {
            return "Concept";
        }
        return typeCode;
    }

    private boolean shouldIncludeCandidates(String thesaurusId) {
        if (authenticatedUserSource.isLoggedIn()) {
            return true;
        }
        return preferencesRepository.findByIdThesaurus(thesaurusId)
                .map(Preferences::isShowCandidatesToGuests)
                .orElse(false);
    }

    private static String str(Object[] row, int index) {
        if (row == null || index >= row.length || row[index] == null) {
            return "";
        }
        return row[index].toString();
    }

    private static int toInt(Object[] row, int index) {
        if (row == null || index >= row.length || row[index] == null) {
            return 0;
        }
        if (row[index] instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(row[index].toString());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }
}
