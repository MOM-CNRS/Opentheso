package fr.cnrs.opentheso.publicapi.reconciliation.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.model.ConceptNote;
import fr.cnrs.opentheso.concept.service.ConceptReadService;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.similarity.LevenshteinDistance;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ReconciliationPublicService {

    private static final String PROP_PREF_LABEL = "prefLabel";
    private static final String PROP_DESCRIPTION = "description";
    private static final String PROP_ALIASES = "aliases";
    private static final String KEY_SERVICE_URL = "service_url";
    private static final String KEY_SERVICE_PATH = "service_path";
    private static final String KEY_PROPERTIES = "properties";
    private static final String KEY_SCORE = "score";
    private static final String KEY_RESULT = "result";
    private static final String TYPE_CONCEPT = "concept";
    private static final String TYPE_CONCEPT_NAME = "Concept";
    private static final List<String> CANONICAL_PROPERTIES = List.of(PROP_PREF_LABEL, PROP_DESCRIPTION, PROP_ALIASES, "ark", "uri");
    private static final int DEFAULT_LIMIT = 15;

    private final ConceptReadService conceptReadService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final LevenshteinDistance levenshtein = new LevenshteinDistance();

    public ReconciliationPublicService(ConceptReadService conceptReadService) {
        this.conceptReadService = conceptReadService;
    }

    public Map<String, Object> metadata(String baseUrl, String thesaurusId, String lang) {
        String servicePrefix = baseUrl + "/openapi/v2/public/reconciliation";
        return Map.of(
                "name", "Opentheso Reconciliation Service",
                "versions", List.of("0.2"),
                "identifierSpace", baseUrl + "/",
                "schemaSpace", baseUrl + "/schema/",
                "view", Map.of("url", baseUrl + "/?idc={{id}}&idt=" + thesaurusId),
                "suggest", Map.of(
                        "entity", Map.of(
                                KEY_SERVICE_URL, servicePrefix + "/" + thesaurusId + "/" + lang,
                                KEY_SERVICE_PATH, "/suggest/entity"
                        ),
                        "property", Map.of(
                                KEY_SERVICE_URL, servicePrefix,
                                KEY_SERVICE_PATH, "/suggest/properties"
                        )
                ),
                "extend", Map.of(
                        "propose_properties", Map.of(
                                KEY_SERVICE_URL, servicePrefix,
                                KEY_SERVICE_PATH, "/propose-properties"
                        )
                ),
                "preview", Map.of(
                        "url", servicePrefix + "/preview/" + thesaurusId + "/{{id}}?lang=" + lang,
                        "height", 120,
                        "width", 400
                ),
                "defaultTypes", List.of(Map.of("id", TYPE_CONCEPT, "name", TYPE_CONCEPT_NAME)),
                KEY_PROPERTIES, List.of(
                        Map.of("id", "thesaurus", "name", "Thesaurus"),
                        Map.of("id", "lang", "name", "Language")
                )
        );
    }

    public Map<String, Object> reconcile(String baseUrl, String thesaurusId, String lang, String queriesJson) throws JsonProcessingException {
        JsonNode root = objectMapper.readTree(queriesJson);
        Map<String, Object> response = new LinkedHashMap<>();

        var fieldNames = root.fieldNames();
        while (fieldNames.hasNext()) {
            String key = fieldNames.next();
            JsonNode q = root.get(key);
            String query = q.path("query").asText("");
            int limit = q.path("limit").asInt(DEFAULT_LIMIT);
            if (limit <= 0) {
                limit = DEFAULT_LIMIT;
            }
            var candidates = search(thesaurusId, lang, query, Math.max(limit, DEFAULT_LIMIT));
            response.put(key, buildResult(candidates, query, baseUrl, thesaurusId, limit));
        }
        return response;
    }

    public Map<String, Object> extend(String baseUrl, String thesaurusId, String lang, String extendJson) throws JsonProcessingException {
        JsonNode json = objectMapper.readTree(extendJson);

        List<String> ids = new ArrayList<>();
        JsonNode idsNode = json.get("ids");
        if (idsNode != null && idsNode.isArray()) {
            idsNode.forEach(n -> ids.add(n.asText()));
        }

        List<String> requestedProps = new ArrayList<>();
        JsonNode propsNode = json.get(KEY_PROPERTIES);
        if (propsNode != null && propsNode.isArray()) {
            propsNode.forEach(p -> {
                JsonNode idNode = p.get("id");
                if (idNode != null) {
                    requestedProps.add(idNode.asText());
                }
            });
        }
        List<String> props = CANONICAL_PROPERTIES.stream().filter(requestedProps::contains).toList();

        Map<String, Object> rows = new LinkedHashMap<>();
        for (String id : ids) {
            var detail = conceptReadService.loadDetail(thesaurusId, id, lang).orElse(null);
            Map<String, Object> row = new LinkedHashMap<>();
            for (String prop : props) {
                row.put(prop, buildExtendValues(prop, id, baseUrl, thesaurusId, detail));
            }
            for (String prop : CANONICAL_PROPERTIES) {
                row.putIfAbsent(prop, List.of(Map.of("str", "")));
            }
            rows.put(id, row);
        }

        List<Map<String, Object>> meta = List.of(
                Map.of("id", PROP_PREF_LABEL, "name", "Preferred label"),
                Map.of("id", PROP_DESCRIPTION, "name", "Definition"),
                Map.of("id", PROP_ALIASES, "name", "Alternative labels"),
                Map.of("id", "ark", "name", "ARK Identifier"),
                Map.of("id", "uri", "name", "URI")
        );
        return Map.of("meta", meta, "rows", rows);
    }

    public Map<String, Object> suggestEntity(String baseUrl, String thesaurusId, String lang, String prefix) {
        var candidates = search(thesaurusId, lang, prefix, DEFAULT_LIMIT);
        List<Map<String, Object>> result = candidates.stream()
                .map(candidate -> buildConcept(candidate, prefix, baseUrl, thesaurusId, true))
                .sorted((a, b) -> Integer.compare((int) b.get(KEY_SCORE), (int) a.get(KEY_SCORE)))
                .toList();
        return Map.of(KEY_RESULT, result);
    }

    public Map<String, Object> suggestProperties() {
        return Map.of(KEY_RESULT, propertyDescriptors());
    }

    public Map<String, Object> proposeProperties() {
        return Map.of(
                "type", Map.of("id", TYPE_CONCEPT, "name", TYPE_CONCEPT_NAME),
                KEY_PROPERTIES, propertyDescriptors()
        );
    }

    public String preview(String thesaurusId, String conceptId, String lang) {
        String previewLang = StringUtils.isBlank(lang) ? "fr" : lang;
        var detail = conceptReadService.loadDetail(thesaurusId, conceptId, previewLang).orElse(null);
        String label = detail != null ? detail.summary().preferredLabel() : conceptId;
        String description = detail != null ? firstDefinition(detail) : "";
        return "<!DOCTYPE html><html><head><meta charset='UTF-8'>"
                + "<style>body { font-family: Arial; font-size: 12px; margin: 6px; }"
                + "h4 { font-size: 13px; margin: 0 0 4px 0; }"
                + "p { font-size: 12px; margin: 2px 0; color: #444; }"
                + "hr { margin: 6px 0; border: none; border-top: 1px solid #ddd; }"
                + "small { font-size: 11px; color: #666; }</style></head><body>"
                + "<h4>" + HtmlUtils.htmlEscape(safe(label)) + "</h4>"
                + "<p>" + HtmlUtils.htmlEscape(safe(description)) + "</p>"
                + "<hr/><small>ID: " + HtmlUtils.htmlEscape(safe(conceptId)) + "</small>"
                + "</body></html>";
    }

    private record Candidate(String conceptId, String label, String arkId, String description, List<String> aliases) {
    }

    private List<Candidate> search(String thesaurusId, String lang, String query, int limit) {
        return conceptReadService.searchByLabel(thesaurusId, lang, query, limit).stream()
                .map(node -> {
                    var detail = conceptReadService.loadDetail(thesaurusId, node.getNodeId(), lang).orElse(null);
                    if (detail == null) {
                        return new Candidate(node.getNodeId(), node.getLabel(), null, "", List.of());
                    }
                    return new Candidate(
                            node.getNodeId(),
                            node.getLabel(),
                            detail.summary().arkId(),
                            firstDefinition(detail),
                            detail.synonyms()
                    );
                })
                .toList();
    }

    private String firstDefinition(ConceptDetail detail) {
        return detail.notesOfType("definition").stream()
                .findFirst()
                .map(ConceptNote::value)
                .orElse("");
    }

    private List<Object> buildExtendValues(String prop, String conceptId, String baseUrl, String thesaurusId, ConceptDetail detail) {
        List<Object> values = new ArrayList<>();
        switch (prop) {
            case PROP_PREF_LABEL -> values.add(Map.of("str", detail != null ? StringUtils.defaultString(detail.summary().preferredLabel()) : ""));
            case PROP_DESCRIPTION -> values.add(Map.of("str", detail != null ? firstDefinition(detail) : ""));
            case PROP_ALIASES -> {
                if (detail != null) {
                    detail.synonyms().stream().filter(StringUtils::isNotBlank).forEach(alias -> values.add(Map.of("str", alias)));
                }
                if (values.isEmpty()) {
                    values.add(Map.of("str", ""));
                }
            }
            case "ark" -> values.add(Map.of("str", detail != null ? StringUtils.defaultString(detail.summary().arkId()) : ""));
            case "uri" -> values.add(Map.of("str", conceptUri(baseUrl, thesaurusId, conceptId,
                    detail != null ? detail.summary().arkId() : null)));
            default -> values.add(Map.of("str", ""));
        }
        return values;
    }

    private Map<String, Object> buildResult(List<Candidate> candidates, String query, String baseUrl, String thesaurusId, int limit) {
        List<Map<String, Object>> results = new ArrayList<>(candidates.stream()
                .map(candidate -> buildConcept(candidate, query, baseUrl, thesaurusId, false))
                .sorted((a, b) -> Integer.compare((int) b.get(KEY_SCORE), (int) a.get(KEY_SCORE)))
                .toList());
        if (limit > 0 && results.size() > limit) {
            results = new ArrayList<>(results.subList(0, limit));
        }
        markBestMatch(results);
        return Map.of(KEY_RESULT, results);
    }

    /**
     * {@code match: true} seulement si un seul candidat dépasse 95, ou si le premier devance le second
     * d'au moins 10 points (évite l'appariement automatique entre homonymes proches) — comme l'API V1.
     */
    private static void markBestMatch(List<Map<String, Object>> results) {
        results.forEach(r -> r.put("match", false));
        if (results.isEmpty()) {
            return;
        }
        int top = (int) results.get(0).get(KEY_SCORE);
        if (top < 95) {
            return;
        }
        if (results.size() == 1 || top - (int) results.get(1).get(KEY_SCORE) >= 10) {
            results.get(0).put("match", true);
        }
    }

    /** URI stable : l'ARK si présent, sinon l'adresse de consultation du concept. */
    private static String conceptUri(String baseUrl, String thesaurusId, String conceptId, String arkId) {
        if (StringUtils.isNotBlank(arkId)) {
            return arkId;
        }
        return baseUrl + "/?idc=" + conceptId + "&idt=" + thesaurusId;
    }

    private Map<String, Object> buildConcept(Candidate candidate, String query, String baseUrl, String thesaurusId, boolean suggestMode) {
        int score = computeScore(candidate.label(), query, suggestMode);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", candidate.conceptId());
        m.put("name", candidate.label());
        m.put(KEY_SCORE, score);
        m.put("match", score >= 95);
        m.put("type", List.of(Map.of("id", TYPE_CONCEPT, "name", TYPE_CONCEPT_NAME)));
        m.put("uri", conceptUri(baseUrl, thesaurusId, candidate.conceptId(), candidate.arkId()));
        if (StringUtils.isNotBlank(candidate.arkId())) {
            m.put("persistentIdentifier", candidate.arkId());
        }
        if (StringUtils.isNotBlank(candidate.description())) {
            m.put(PROP_DESCRIPTION, candidate.description());
        }
        if (!candidate.aliases().isEmpty()) {
            m.put(PROP_ALIASES, candidate.aliases());
        }
        m.put("preview", Map.of(
                "url", baseUrl + "/openapi/v2/public/reconciliation/preview/" + thesaurusId + "/" + candidate.conceptId(),
                "height", 120,
                "width", 400
        ));
        return m;
    }

    private List<Map<String, Object>> propertyDescriptors() {
        return List.of(
                Map.of("id", PROP_PREF_LABEL, "name", "Preferred label"),
                Map.of("id", PROP_DESCRIPTION, "name", "Description"),
                Map.of("id", PROP_ALIASES, "name", "Alternative labels"),
                Map.of("id", "ark", "name", "ARK Identifier"),
                Map.of("id", "uri", "name", "URI")
        );
    }

    private int computeScore(String label, String query, boolean suggestMode) {
        String l = normalize(label);
        String q = normalize(query);
        if (l.isEmpty() || q.isEmpty()) {
            return 0;
        }
        if (l.equals(q)) {
            return 100;
        }
        if (!suggestMode) {
            int max = Math.max(l.length(), q.length());
            int dist = levenshtein.apply(l, q);
            double sim = 1.0 - ((double) dist / max);
            return (int) (sim * 100);
        }

        int score;
        if (l.startsWith(q)) {
            score = 90;
        } else if (l.contains(q)) {
            score = 60;
        } else {
            score = 25;
        }
        if (l.startsWith(q) && l.length() == q.length()) {
            score += 5;
        }
        if (l.equals(q + "s")) {
            score -= 8;
        }
        if (l.matches(q + "\\d+")) {
            score -= 12;
        }
        int dist = levenshtein.apply(l, q);
        score -= Math.min(dist, 10);
        return Math.max(0, Math.min(score, 100));
    }

    private String normalize(String s) {
        return s == null ? "" : s.toLowerCase().trim().replaceAll("[_\\-]", " ").replaceAll("\\s+", " ");
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }
}
