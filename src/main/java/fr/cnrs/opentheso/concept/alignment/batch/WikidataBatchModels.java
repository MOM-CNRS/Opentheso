package fr.cnrs.opentheso.concept.alignment.batch;

import java.util.List;
import java.util.Map;

/**
 * Échanges JSON de l'enrichissement Wikidata par lot ({@code /api/wikidata-enrich}).
 */
public final class WikidataBatchModels {

    public static final String KIND_ALIGNMENT = "alignment";

    /** Valeur locale existante : on la garde (défaut), on complète, ou on la remplace (choix explicite). */
    public static final String POLICY_KEEP = "keep";
    public static final String POLICY_APPEND = "append";
    public static final String POLICY_REPLACE = "replace";

    private WikidataBatchModels() {
    }

    /** Lancement de l'analyse. {@code kinds} : alignment, label, definition, image, gps. */
    public record StartRequest(
            String thesaurusId,
            List<String> conceptIds,
            List<String> kinds,
            List<String> languages,
            String policy
    ) {
    }

    /** Choix d'une entité pour un concept non aligné ; {@code entityId} vide = ne pas aligner. */
    public record ConfirmRequest(String conceptId, String entityId) {
    }

    /** Confirmation groupée : concept → entité (Q…). */
    public record ConfirmAllRequest(Map<String, String> choices) {
    }

    /**
     * Écriture. Par concept : {@code alignment} = ajouter l'exactMatch proposé ;
     * {@code items} = clé de ligne → action (add, synonym, append, replace). Une ligne absente n'est pas écrite.
     */
    public record ApplyRequest(Map<String, ConceptDecision> decisions) {
    }

    public record ConceptDecision(boolean alignment, Map<String, String> items) {
    }

    public record LanguageOption(String code, String label) {
    }

    public record OptionsResponse(String workLanguage, List<LanguageOption> languages, boolean canWrite) {
    }

    public record Candidate(String id, String label, String description) {
    }

    public record Item(
            String key,
            String kind,
            String lang,
            String langLabel,
            String local,
            String remote,
            boolean diff,
            boolean selected,
            String action,
            String thumb,
            String fileName,
            String creator,
            String license,
            String pageUrl
    ) {
    }

    public record Entry(
            String id,
            String label,
            String state,
            String entityId,
            String entityUri,
            String entityLabel,
            boolean alignedBefore,
            boolean addAlignment,
            List<Candidate> candidates,
            List<Item> items,
            int identical,
            String message,
            long rev
    ) {
    }

    public record Counts(
            int queued,
            int ready,
            int confirm,
            int nothing,
            int nomatch,
            int unaligned,
            int error,
            int done
    ) {
    }

    public record ApplyTotals(
            int concepts,
            int alignments,
            int labels,
            int synonyms,
            int definitions,
            int images,
            int gps
    ) {
        public int total() {
            return alignments + labels + synonyms + definitions + images + gps;
        }
    }

    public record Status(
            String jobId,
            String status,
            String phase,
            String thesaurusId,
            int total,
            int processed,
            String current,
            String error,
            long rev,
            Counts counts,
            List<Entry> entries,
            ApplyTotals applied,
            List<String> warnings
    ) {
    }
}
