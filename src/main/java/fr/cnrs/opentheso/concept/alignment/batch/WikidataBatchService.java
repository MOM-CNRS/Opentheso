package fr.cnrs.opentheso.concept.alignment.batch;

import fr.cnrs.opentheso.candidat.alignment.persistence.CandidatAutoAlignmentPersistence;
import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchModels.ApplyTotals;
import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchModels.ConceptDecision;
import fr.cnrs.opentheso.concept.alignment.model.WikidataEnrichItem;
import fr.cnrs.opentheso.concept.alignment.model.WikidataEnrichment;
import fr.cnrs.opentheso.concept.alignment.service.WikidataClient;
import fr.cnrs.opentheso.concept.alignment.service.WikidataEnrichmentService;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddManualAlignmentCommand;
import fr.cnrs.opentheso.concept.write.service.ConceptAlignmentMutationService;
import fr.cnrs.opentheso.models.alignment.NodeAlignmentSmall;
import fr.cnrs.opentheso.repositories.TermRepository;
import fr.cnrs.opentheso.shared.ui.I18n;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Enrichissement Wikidata d'une sélection de concepts.
 * <p>
 * Règle : une valeur locale n'est jamais remplacée par défaut. Les champs vides sont proposés
 * cochés ; une valeur différente est proposée « à garder », sauf choix explicite de l'utilisateur.
 * Rien n'est écrit avant {@link #apply}, qui n'écrit que les lignes reçues dans la décision.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WikidataBatchService {

    private static final Pattern ENTITY_ID = Pattern.compile("^Q[1-9]\\d*$");
    private static final int ALIGNMENT_TYPE_EXACT = 1;
    private static final int SEARCH_LIMIT = 5;
    private static final String SOURCE_NAME = "wikidata";
    /** Pause entre deux concepts : Wikidata et Commons limitent le débit des clients. */
    private static final long PACE_MS = 250L;

    private final WikidataClient wikidataClient;
    private final WikidataEnrichmentService enrichmentService;
    private final CandidatAutoAlignmentPersistence localData;
    private final TermRepository termRepository;
    private final ConceptAlignmentMutationService alignmentMutationService;

    /* ---------- Analyse ---------- */

    public void analyze(WikidataBatchJob job) {
        List<WikidataBatchEntry> entries = job.entriesSnapshot();
        job.begin(WikidataBatchJob.PHASE_ANALYZE, entries.size());
        try {
            for (WikidataBatchEntry entry : entries) {
                if (job.isCancelRequested()) {
                    break;
                }
                analyzeEntry(job, entry);
                job.advance();
                pace();
            }
            job.finish();
        } catch (RuntimeException e) {
            log.warn("Enrichissement Wikidata par lot : analyse interrompue", e);
            job.fail(I18n.tr("java.wd.batchFailed"));
        }
    }

    private void analyzeEntry(WikidataBatchJob job, WikidataBatchEntry entry) {
        String thesaurusId = job.getThesaurusId();
        String workLang = job.getWorkLang();
        String label = termRepository.getLexicalValueOfConcept(entry.conceptId, thesaurusId, workLang)
                .filter(StringUtils::isNotBlank)
                .orElse(entry.conceptId);
        synchronized (job) {
            entry.label = label;
        }
        job.step(label);

        String entityId = existingWikidataEntity(thesaurusId, entry.conceptId);
        if (entityId != null) {
            synchronized (job) {
                entry.alignedBefore = true;
            }
            prepareEntry(job, entry, entityId, null);
            return;
        }
        // Sans alignement, l'entité est cherchée dans tous les cas : c'est elle qui porte les valeurs
        // (GPS, images…). L'option « alignement » décide seulement si l'exactMatch sera écrit.
        try {
            List<WikidataClient.EntityHit> hits = wikidataClient.searchEntities(label, workLang, SEARCH_LIMIT);
            synchronized (job) {
                entry.candidates = new ArrayList<>(hits);
                entry.state = hits.isEmpty() ? WikidataBatchEntry.NOMATCH : WikidataBatchEntry.CONFIRM;
                entry.message = hits.isEmpty() ? I18n.tr("java.wd.noMatch") : "";
                job.touch(entry);
            }
        } catch (Exception e) {
            log.debug("Recherche Wikidata impossible pour {} : {}", label, e.getMessage());
            update(job, entry, WikidataBatchEntry.ERROR, I18n.tr("java.wd.unavailable"));
        }
    }

    /** Entité Q… d'un alignement Wikidata existant (exactMatch d'abord), sinon {@code null}. */
    private String existingWikidataEntity(String thesaurusId, String conceptId) {
        String fallback = null;
        for (NodeAlignmentSmall alignment : localData.loadAlignmentSmallList(conceptId, thesaurusId)) {
            String id = WikidataClient.entityId(alignment.getUri_target()).orElse(null);
            if (id == null) {
                continue;
            }
            if (alignment.getAlignement_id_type() == ALIGNMENT_TYPE_EXACT) {
                return id;
            }
            if (fallback == null) {
                fallback = id;
            }
        }
        return fallback;
    }

    /** Lit l'entité et compare à l'existant ; aucune écriture. */
    private void prepareEntry(WikidataBatchJob job, WikidataBatchEntry entry, String entityId, String entityLabel) {
        WikidataBatchModels.StartRequest request = job.getRequest();
        try {
            WikidataEnrichment enrichment = enrichmentService.prepare(job.getThesaurusId(), entry.conceptId,
                    job.getWorkLang(), "http://www.wikidata.org/entity/" + entityId,
                    wants(request, WikidataEnrichmentService.KIND_ALIAS));
            filter(enrichment, request);
            applyPolicy(enrichment, request.policy());
            synchronized (job) {
                entry.entityId = enrichment.getEntityId();
                entry.entityLabel = StringUtils.defaultIfBlank(enrichment.getRemoteLabel(),
                        StringUtils.defaultString(entityLabel));
                entry.enrichment = enrichment;
                entry.addAlignment = !entry.alignedBefore && wants(request, WikidataBatchModels.KIND_ALIGNMENT);
                boolean empty = enrichment.isEmpty() && !entry.addAlignment;
                entry.state = empty ? WikidataBatchEntry.NOTHING : WikidataBatchEntry.READY;
                entry.message = empty ? I18n.tr("java.wd.nothing") : "";
                job.touch(entry);
            }
        } catch (Exception e) {
            log.debug("Entité Wikidata {} illisible : {}", entityId, e.getMessage());
            synchronized (job) {
                entry.entityId = entityId;
            }
            update(job, entry, WikidataBatchEntry.ERROR, I18n.tr("java.wd.unavailable"));
        }
    }

    /** Ne garde que les types et les langues demandés. */
    private static void filter(WikidataEnrichment enrichment, WikidataBatchModels.StartRequest request) {
        Set<String> langs = new HashSet<>();
        if (request.languages() != null) {
            request.languages().forEach(l -> langs.add(lower(l)));
        }
        if (!wants(request, WikidataEnrichmentService.KIND_LABEL)) {
            enrichment.getLabels().clear();
        } else {
            enrichment.getLabels().removeIf(i -> !langs.contains(lower(i.getLang())));
        }
        if (!wants(request, WikidataEnrichmentService.KIND_DEFINITION)) {
            enrichment.getDefinitions().clear();
        } else {
            enrichment.getDefinitions().removeIf(i -> !langs.contains(lower(i.getLang())));
        }
        if (!wants(request, WikidataEnrichmentService.KIND_ALIAS)) {
            enrichment.getAliases().clear();
        } else {
            enrichment.getAliases().removeIf(i -> !langs.contains(lower(i.getLang())));
        }
        if (!wants(request, WikidataEnrichmentService.KIND_IMAGE)) {
            enrichment.getImages().clear();
        }
        if (!wants(request, WikidataEnrichmentService.KIND_GPS)) {
            enrichment.getGps().clear();
        }
    }

    /** Action proposée pour une valeur locale différente ; l'utilisateur peut la changer ligne par ligne. */
    private static void applyPolicy(WikidataEnrichment enrichment, String policy) {
        for (WikidataEnrichItem item : enrichment.getAll()) {
            if (!item.isDiff()) {
                continue;
            }
            item.setAction(proposedAction(item.getKind(), policy));
        }
    }

    private static String proposedAction(String kind, String policy) {
        if (WikidataBatchModels.POLICY_REPLACE.equals(policy)) {
            return WikidataEnrichItem.REPLACE;
        }
        if (WikidataBatchModels.POLICY_APPEND.equals(policy)) {
            if (WikidataEnrichmentService.KIND_LABEL.equals(kind)) {
                return WikidataEnrichItem.SYNONYM;
            }
            if (WikidataEnrichmentService.KIND_DEFINITION.equals(kind)) {
                return WikidataEnrichItem.APPEND;
            }
        }
        return WikidataEnrichItem.KEEP;
    }

    /* ---------- Confirmation d'entité ---------- */

    /** Choix d'une entité pour un concept (synchrone : une seule lecture Wikidata). */
    public boolean confirm(WikidataBatchJob job, String conceptId, String entityId) {
        WikidataBatchEntry entry = job.entry(conceptId);
        if (entry == null) {
            return false;
        }
        synchronized (job) {
            if (WikidataBatchEntry.DONE.equals(entry.state) || WikidataBatchEntry.QUEUED.equals(entry.state)) {
                return false;
            }
        }
        String id = StringUtils.trimToEmpty(entityId).toUpperCase(Locale.ROOT);
        if (id.isEmpty()) {
            synchronized (job) {
                entry.entityId = null;
                entry.addAlignment = false;
                entry.enrichment = new WikidataEnrichment();
            }
            update(job, entry, WikidataBatchEntry.NOMATCH, I18n.tr("java.wd.skipped"));
            return true;
        }
        id = WikidataClient.entityId("https://www.wikidata.org/entity/" + id).orElse(id);
        if (!ENTITY_ID.matcher(id).matches()) {
            return false;
        }
        String hitLabel = null;
        synchronized (job) {
            for (WikidataClient.EntityHit hit : entry.candidates) {
                if (hit.id().equals(id)) {
                    hitLabel = hit.label();
                }
            }
        }
        prepareEntry(job, entry, id, hitLabel);
        return true;
    }

    /** Confirmation groupée (tâche de fond). */
    public void confirmAll(WikidataBatchJob job, Map<String, String> choices) {
        job.begin(WikidataBatchJob.PHASE_CONFIRM, choices.size());
        try {
            for (Map.Entry<String, String> choice : choices.entrySet()) {
                if (job.isCancelRequested()) {
                    break;
                }
                WikidataBatchEntry entry = job.entry(choice.getKey());
                job.step(entry == null ? choice.getKey() : entry.label);
                confirm(job, choice.getKey(), choice.getValue());
                job.advance();
                pace();
            }
            job.finish();
        } catch (RuntimeException e) {
            log.warn("Enrichissement Wikidata par lot : confirmation interrompue", e);
            job.fail(I18n.tr("java.wd.batchFailed"));
        }
    }

    /* ---------- Écriture ---------- */

    public void apply(WikidataBatchJob job, Map<String, ConceptDecision> decisions, int userId, String contributor) {
        job.begin(WikidataBatchJob.PHASE_APPLY, decisions.size());
        int concepts = 0;
        int alignments = 0;
        int labels = 0;
        int synonyms = 0;
        int definitions = 0;
        int images = 0;
        int gps = 0;
        List<String> warnings = new ArrayList<>();
        String thesaurusId = job.getThesaurusId();
        try {
            for (Map.Entry<String, ConceptDecision> d : decisions.entrySet()) {
                if (job.isCancelRequested()) {
                    break;
                }
                WikidataBatchEntry entry = job.entry(d.getKey());
                if (entry == null || d.getValue() == null) {
                    job.advance();
                    continue;
                }
                boolean addAlignment;
                WikidataEnrichment enrichment;
                synchronized (job) {
                    if (!WikidataBatchEntry.READY.equals(entry.state)) {
                        job.advance();
                        continue;
                    }
                    addAlignment = d.getValue().alignment() && entry.addAlignment && entry.entityId != null;
                    enrichment = entry.enrichment;
                    mark(enrichment, d.getValue().items());
                }
                job.step(entry.label);
                int written = 0;
                List<String> conceptWarnings = new ArrayList<>();
                if (addAlignment) {
                    MutationResult r = alignmentMutationService.addManualAlignment(new AddManualAlignmentCommand(
                            thesaurusId, entry.conceptId, ALIGNMENT_TYPE_EXACT, entry.entityUri(), SOURCE_NAME,
                            userId, contributor));
                    if (r != null && r.success()) {
                        alignments++;
                        written++;
                    } else if (r != null && StringUtils.isNotBlank(r.message())) {
                        conceptWarnings.add(r.message());
                    }
                }
                WikidataEnrichmentService.ApplyResult result = null;
                if (enrichment.getAll().stream().anyMatch(WikidataEnrichItem::isRequested)) {
                    result = enrichmentService.apply(thesaurusId, entry.conceptId, enrichment, userId, contributor);
                    labels += result.labels();
                    synonyms += result.synonyms();
                    definitions += result.definitions();
                    images += result.images();
                    gps += result.gps();
                    written += result.total();
                    conceptWarnings.addAll(result.warnings());
                }
                if (written > 0) {
                    concepts++;
                }
                conceptWarnings.forEach(w -> warnings.add(entry.label + " — " + w));
                String message = I18n.tr("java.wd.written", written)
                        + (conceptWarnings.isEmpty() ? "" : " · " + String.join(" · ", conceptWarnings));
                synchronized (job) {
                    entry.state = WikidataBatchEntry.DONE;
                    entry.addAlignment = false;
                    entry.alignedBefore = entry.alignedBefore || addAlignment;
                    entry.message = message;
                    job.touch(entry);
                }
                job.advance();
            }
            job.setApplied(new ApplyTotals(concepts, alignments, labels, synonyms, definitions, images, gps), warnings);
            job.finish();
        } catch (RuntimeException e) {
            log.warn("Enrichissement Wikidata par lot : écriture interrompue", e);
            job.setApplied(new ApplyTotals(concepts, alignments, labels, synonyms, definitions, images, gps), warnings);
            job.fail(I18n.tr("java.wd.batchFailed"));
        }
    }

    /**
     * Reporte les choix sur les lignes. Ligne absente : rien n'est écrit, et une valeur locale
     * reste intacte ; un remplacement n'a lieu que sur l'action explicite {@code replace}.
     */
    private static void mark(WikidataEnrichment enrichment, Map<String, String> actions) {
        Map<String, String> chosen = actions == null ? Map.of() : actions;
        markList(enrichment.getLabels(), chosen);
        markList(enrichment.getDefinitions(), chosen);
        markList(enrichment.getImages(), chosen);
        markList(enrichment.getGps(), chosen);
        markList(enrichment.getAliases(), chosen);
    }

    private static void markList(List<WikidataEnrichItem> items, Map<String, String> chosen) {
        for (int i = 0; i < items.size(); i++) {
            WikidataEnrichItem item = items.get(i);
            String action = lower(chosen.get(item.getKind() + ":" + i));
            if (!item.isDiff()) {
                item.setSelected(!action.isEmpty() && !"keep".equals(action));
                continue;
            }
            item.setSelected(false);
            item.setAction(switch (action) {
                case "replace" -> WikidataEnrichItem.REPLACE;
                case "synonym" -> WikidataEnrichmentService.KIND_LABEL.equals(item.getKind())
                        ? WikidataEnrichItem.SYNONYM : WikidataEnrichItem.KEEP;
                case "append" -> WikidataEnrichmentService.KIND_DEFINITION.equals(item.getKind())
                        ? WikidataEnrichItem.APPEND : WikidataEnrichItem.KEEP;
                default -> WikidataEnrichItem.KEEP;
            });
        }
    }

    /* ---------- Outils ---------- */

    private static void pace() {
        try {
            Thread.sleep(PACE_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void update(WikidataBatchJob job, WikidataBatchEntry entry, String state, String message) {
        synchronized (job) {
            entry.state = state;
            entry.message = StringUtils.defaultString(message);
            job.touch(entry);
        }
    }

    static boolean wants(WikidataBatchModels.StartRequest request, String kind) {
        return request != null && request.kinds() != null && request.kinds().contains(kind);
    }

    private static String lower(String value) {
        return StringUtils.defaultString(value).trim().toLowerCase(Locale.ROOT);
    }
}
