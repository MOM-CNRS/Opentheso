package fr.cnrs.opentheso.concept.alignment.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import com.fasterxml.jackson.databind.JsonNode;
import fr.cnrs.opentheso.candidat.alignment.persistence.CandidatAutoAlignmentPersistence;
import fr.cnrs.opentheso.concept.alignment.model.WikidataEnrichItem;
import fr.cnrs.opentheso.concept.alignment.model.WikidataEnrichment;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddConceptImageCommand;
import fr.cnrs.opentheso.concept.write.model.command.AddSynonymCommand;
import fr.cnrs.opentheso.concept.write.model.command.AddTranslationCommand;
import fr.cnrs.opentheso.concept.write.model.command.ReplaceGpsCoordinatesCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateTranslationCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpsertNoteCommand;
import fr.cnrs.opentheso.concept.write.service.ConceptLexicalMutationService;
import fr.cnrs.opentheso.concept.write.service.ConceptMediaMutationService;
import fr.cnrs.opentheso.concept.write.service.ConceptNoteMutationService;
import fr.cnrs.opentheso.entites.Gps;
import fr.cnrs.opentheso.models.nodes.NodeImage;
import fr.cnrs.opentheso.models.notes.NodeNote;
import fr.cnrs.opentheso.models.terms.NodeTermTraduction;
import fr.cnrs.opentheso.repositories.GpsRepository;
import fr.cnrs.opentheso.repositories.NonPreferredTermRepository;
import fr.cnrs.opentheso.repositories.TermRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Enrichissement d'un concept depuis son alignement Wikidata : traductions, définitions, images, GPS.
 * <p>
 * {@link #prepare} lit Wikidata et compare à l'existant sans rien écrire ; {@link #apply} n'écrit que
 * les lignes explicitement demandées (une valeur locale n'est jamais remplacée sans choix).
 */
@Service
@RequiredArgsConstructor
public class WikidataEnrichmentService {

    public static final String KIND_LABEL = "label";
    public static final String KIND_DEFINITION = "definition";
    public static final String KIND_IMAGE = "image";
    public static final String KIND_GPS = "gps";
    public static final String KIND_ALIAS = "alias";

    private static final int MAX_IMAGES = 6;
    private static final int MAX_ALIASES_PER_LANG = 10;
    private static final String WIKIDATA_GLOBE_EARTH = "http://www.wikidata.org/entity/Q2";
    private static final double GPS_EPSILON = 1e-4;

    private final WikidataClient wikidataClient;
    private final CandidatAutoAlignmentPersistence localData;
    private final GpsRepository gpsRepository;
    private final ConceptLexicalMutationService lexicalMutationService;
    private final ConceptNoteMutationService noteMutationService;
    private final ConceptMediaMutationService mediaMutationService;
    private final NonPreferredTermRepository nonPreferredTermRepository;
    private final TermRepository termRepository;

    /** Bilan d'application. */
    public record ApplyResult(int labels, int synonyms, int definitions, int images, int gps, List<String> warnings) {
        public int total() {
            return labels + synonyms + definitions + images + gps;
        }
    }

    public WikidataEnrichment prepare(String thesaurusId, String conceptId, String workLang, String alignmentUri)
            throws IOException {
        return prepare(thesaurusId, conceptId, workLang, alignmentUri, false);
    }

    /** @param withAliases proposer aussi les alias Wikidata comme synonymes (formes alternatives). */
    public WikidataEnrichment prepare(String thesaurusId, String conceptId, String workLang, String alignmentUri,
                                      boolean withAliases) throws IOException {
        String entityId = WikidataClient.entityId(alignmentUri)
                .orElseThrow(() -> new IOException(I18n.tr("java.svc.uriWikidataNonReconnue", alignmentUri)));
        JsonNode entity = wikidataClient.fetchEntity(entityId);

        WikidataEnrichment result = new WikidataEnrichment();
        result.setEntityId(entity.path("id").asText(entityId));
        result.setEntityUri("http://www.wikidata.org/entity/" + result.getEntityId());

        Map<String, String> languages = new LinkedHashMap<>();
        lexicalMutationService.listUsedLanguages(thesaurusId, workLang)
                .forEach(lang -> languages.putIfAbsent(lower(lang.getCode()), lang.getValue()));
        languages.putIfAbsent(lower(workLang), workLang);

        result.setRemoteLabel(entity.path("labels").path(lower(workLang)).path("value").asText(""));
        compareLabels(result, entity.path("labels"), languages, workLang,
                localData.loadTranslations(thesaurusId, conceptId));
        compareDefinitions(result, entity.path("descriptions"), languages,
                localData.loadNotes(conceptId, thesaurusId));
        compareImages(result, entity.path("claims").path("P18"), localData.loadImages(conceptId, thesaurusId));
        compareGps(result, entity.path("claims").path("P625"),
                gpsRepository.findByIdConceptAndIdThesoOrderByPosition(conceptId, thesaurusId));
        if (withAliases) {
            compareAliases(result, entity.path("aliases"), languages, thesaurusId, conceptId, workLang);
        }
        return result;
    }

    public ApplyResult apply(String thesaurusId, String conceptId, WikidataEnrichment enrichment,
                             int userId, String contributor) {
        int labels = 0;
        int synonyms = 0;
        int definitions = 0;
        int images = 0;
        int gps = 0;
        List<String> warnings = new ArrayList<>();
        String user = StringUtils.defaultString(contributor);

        for (WikidataEnrichItem item : enrichment.getLabels()) {
            if (!item.isRequested()) {
                continue;
            }
            MutationResult r;
            if (item.isDiff() && WikidataEnrichItem.SYNONYM.equals(item.getAction())) {
                r = lexicalMutationService.addSynonym(new AddSynonymCommand(thesaurusId, conceptId, item.getLang(),
                        item.getRemoteValue(), false, userId, user, false));
                if (r.success()) {
                    synonyms++;
                }
            } else if (item.isDiff()) {
                r = lexicalMutationService.updateTranslation(new UpdateTranslationCommand(thesaurusId, conceptId,
                        item.getLang(), item.getRemoteValue(), userId, user));
                if (r.success()) {
                    labels++;
                }
            } else {
                r = lexicalMutationService.addTranslation(new AddTranslationCommand(thesaurusId, conceptId,
                        item.getLang(), item.getRemoteValue(), userId, user));
                if (r.success()) {
                    labels++;
                }
            }
            collectWarning(warnings, item, r);
        }

        for (WikidataEnrichItem item : enrichment.getDefinitions()) {
            if (!item.isRequested()) {
                continue;
            }
            String sourced = item.getRemoteValue().trim() + " " + enrichment.getSourceSuffix();
            String value = item.isDiff() && WikidataEnrichItem.APPEND.equals(item.getAction())
                    ? StringUtils.defaultString(item.getLocalValue()).trim() + "\n" + sourced
                    : sourced;
            MutationResult r = noteMutationService.upsertNote(new UpsertNoteCommand(thesaurusId, conceptId,
                    item.getLang(), KIND_DEFINITION, value, enrichment.getEntityUri(), userId, user));
            if (r.success()) {
                definitions++;
            }
            collectWarning(warnings, item, r);
        }

        for (WikidataEnrichItem item : enrichment.getImages()) {
            if (!item.isRequested()) {
                continue;
            }
            MutationResult r = mediaMutationService.addImage(new AddConceptImageCommand(thesaurusId, conceptId,
                    userId, user, item.getRemoteValue(), item.getFileName(),
                    StringUtils.defaultString(item.getCreator()), item.getCopyright()));
            if (r.success()) {
                images++;
            }
            collectWarning(warnings, item, r);
        }

        for (WikidataEnrichItem item : enrichment.getAliases()) {
            if (!item.isRequested()) {
                continue;
            }
            MutationResult r = lexicalMutationService.addSynonym(new AddSynonymCommand(thesaurusId, conceptId,
                    item.getLang(), item.getRemoteValue(), false, userId, user, false));
            if (r.success()) {
                synonyms++;
            }
            collectWarning(warnings, item, r);
        }

        for (WikidataEnrichItem item : enrichment.getGps()) {
            if (!item.isRequested() || item.getLatitude() == null || item.getLongitude() == null) {
                continue;
            }
            String text = "points(" + item.getLatitude() + " " + item.getLongitude() + ")";
            MutationResult r = mediaMutationService.replaceGpsCoordinates(
                    new ReplaceGpsCoordinatesCommand(thesaurusId, conceptId, userId, user, text));
            if (r.success()) {
                gps++;
            }
            collectWarning(warnings, item, r);
        }
        return new ApplyResult(labels, synonyms, definitions, images, gps, List.copyOf(warnings));
    }

    private void compareLabels(WikidataEnrichment result, JsonNode remote, Map<String, String> languages,
                               String workLang, List<NodeTermTraduction> local) {
        languages.forEach((lang, label) -> {
            if (lang.equals(lower(workLang))) {
                return;
            }
            String value = remote.path(lang).path("value").asText("").trim();
            if (value.isEmpty()) {
                return;
            }
            String existing = local.stream()
                    .filter(t -> lang.equalsIgnoreCase(t.getLang()))
                    .map(NodeTermTraduction::getLexicalValue)
                    .filter(StringUtils::isNotBlank)
                    .findFirst().orElse(null);
            if (existing != null && Strings.CI.equals(existing.trim(), value)) {
                result.setIdenticalCount(result.getIdenticalCount() + 1);
                return;
            }
            result.getLabels().add(item(KIND_LABEL, lang, label, existing, value));
        });
    }

    private void compareDefinitions(WikidataEnrichment result, JsonNode remote, Map<String, String> languages,
                                    List<NodeNote> notes) {
        languages.forEach((lang, label) -> {
            String value = remote.path(lang).path("value").asText("").trim();
            if (value.isEmpty()) {
                return;
            }
            String existing = notes.stream()
                    .filter(n -> KIND_DEFINITION.equalsIgnoreCase(n.getNoteTypeCode()))
                    .filter(n -> lang.equalsIgnoreCase(n.getLang()))
                    .map(NodeNote::getLexicalValue)
                    .filter(StringUtils::isNotBlank)
                    .findFirst().orElse(null);
            if (existing != null && StringUtils.containsIgnoreCase(existing, value)) {
                result.setIdenticalCount(result.getIdenticalCount() + 1);
                return;
            }
            result.getDefinitions().add(item(KIND_DEFINITION, lang, label, existing, value));
        });
    }

    private void compareImages(WikidataEnrichment result, JsonNode claims, List<NodeImage> local) {
        List<String> files = new ArrayList<>();
        for (JsonNode claim : claims) {
            String file = claim.path("mainsnak").path("datavalue").path("value").asText("").trim();
            if (!file.isEmpty() && files.size() < MAX_IMAGES) {
                files.add(file);
            }
        }
        if (files.isEmpty()) {
            return;
        }
        var info = wikidataClient.fetchCommonsInfo(files);
        for (String file : files) {
            String normalized = WikidataClient.normalizeFileName(file);
            boolean exists = local.stream()
                    .anyMatch(image -> WikidataClient.normalizeFileName(image.getUri()).equals(normalized));
            if (exists) {
                result.setIdenticalCount(result.getIdenticalCount() + 1);
                continue;
            }
            WikidataEnrichItem item = item(KIND_IMAGE, null, null, null,
                    WikidataClient.COMMONS_FILE_PATH + file.replace(' ', '_'));
            item.setFileName(file);
            var meta = info.get(file);
            if (meta != null) {
                item.setThumbUrl(meta.thumbUrl());
                item.setPageUrl(meta.pageUrl());
                item.setCreator(meta.artist());
                item.setLicense(meta.license());
                item.setLicenseUrl(meta.licenseUrl());
            }
            // Sans licence lisible : proposée mais décochée.
            item.setSelected(StringUtils.isNotBlank(item.getLicense()));
            result.getImages().add(item);
        }
    }

    /**
     * Alias Wikidata absents en local : ni synonyme existant, ni libellé préféré, dans la même langue.
     * Toujours des ajouts (une forme alternative ne remplace rien).
     */
    private void compareAliases(WikidataEnrichment result, JsonNode remote, Map<String, String> languages,
                                String thesaurusId, String conceptId, String workLang) {
        Map<String, java.util.Set<String>> known = new java.util.HashMap<>();
        nonPreferredTermRepository.findAllNodeEMByConcept(conceptId, thesaurusId)
                .forEach(em -> known.computeIfAbsent(lower(em.getLang()), k -> new java.util.HashSet<>())
                        .add(lower(em.getLexicalValue())));
        localData.loadTranslations(thesaurusId, conceptId)
                .forEach(t -> known.computeIfAbsent(lower(t.getLang()), k -> new java.util.HashSet<>())
                        .add(lower(t.getLexicalValue())));
        termRepository.getLexicalValueOfConcept(conceptId, thesaurusId, workLang)
                .ifPresent(v -> known.computeIfAbsent(lower(workLang), k -> new java.util.HashSet<>()).add(lower(v)));
        languages.forEach((lang, label) -> {
            java.util.Set<String> local = known.getOrDefault(lang, java.util.Set.of());
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (JsonNode alias : remote.path(lang)) {
                String value = alias.path("value").asText("").trim();
                String key = lower(value);
                if (value.isEmpty() || !seen.add(key)) {
                    continue;
                }
                if (local.contains(key)) {
                    result.setIdenticalCount(result.getIdenticalCount() + 1);
                    continue;
                }
                if (seen.size() > MAX_ALIASES_PER_LANG) {
                    break;
                }
                result.getAliases().add(item(KIND_ALIAS, lang, label, null, value));
            }
        });
    }

    private void compareGps(WikidataEnrichment result, JsonNode claims, List<Gps> local) {
        for (JsonNode claim : claims) {
            JsonNode value = claim.path("mainsnak").path("datavalue").path("value");
            String globe = value.path("globe").asText(WIKIDATA_GLOBE_EARTH);
            if (!value.has("latitude") || !value.has("longitude") || !globe.endsWith("/Q2")) {
                continue;
            }
            double lat = value.path("latitude").asDouble();
            double lng = value.path("longitude").asDouble();
            String remote = formatPoint(lat, lng);
            String existing = null;
            if (local != null && !local.isEmpty()) {
                Gps first = local.get(0);
                if (local.size() == 1 && first.getLatitude() != null && first.getLongitude() != null
                        && Math.abs(first.getLatitude() - lat) < GPS_EPSILON
                        && Math.abs(first.getLongitude() - lng) < GPS_EPSILON) {
                    result.setIdenticalCount(result.getIdenticalCount() + 1);
                    return;
                }
                existing = first.getLatitude() == null ? "" : formatPoint(first.getLatitude(), first.getLongitude());
                if (local.size() > 1) {
                    existing += " (+" + (local.size() - 1) + ")";
                }
            }
            WikidataEnrichItem item = item(KIND_GPS, null, null, existing, remote);
            item.setLatitude(lat);
            item.setLongitude(lng);
            result.getGps().add(item);
            return;
        }
    }

    private static WikidataEnrichItem item(String kind, String lang, String langLabel, String local, String remote) {
        WikidataEnrichItem item = new WikidataEnrichItem();
        item.setKind(kind);
        item.setLang(lang);
        item.setLangLabel(StringUtils.defaultIfBlank(langLabel, lang));
        item.setLocalValue(local);
        item.setRemoteValue(remote);
        if (StringUtils.isNotBlank(local)) {
            item.setStatus(WikidataEnrichItem.DIFF);
            item.setSelected(false);
            item.setAction(WikidataEnrichItem.KEEP);
        } else {
            item.setStatus(WikidataEnrichItem.NEW);
            item.setSelected(true);
        }
        return item;
    }

    private static void collectWarning(List<String> warnings, WikidataEnrichItem item, MutationResult r) {
        if (r == null || r.success()) {
            return;
        }
        String where = StringUtils.isNotBlank(item.getLang()) ? item.getKind() + " " + item.getLang() : item.getKind();
        warnings.add(where + " : " + StringUtils.defaultIfBlank(r.message(), I18n.tr("java.svc.echec")));
    }

    private static String formatPoint(double lat, double lng) {
        return String.format(Locale.ROOT, "%.5f, %.5f", lat, lng);
    }

    private static String lower(String value) {
        return StringUtils.defaultString(value).trim().toLowerCase(Locale.ROOT);
    }
}
