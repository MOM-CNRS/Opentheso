package fr.cnrs.opentheso.concept.alignment.batch;

import fr.cnrs.opentheso.concept.alignment.model.WikidataEnrichment;
import fr.cnrs.opentheso.concept.alignment.service.WikidataClient;

import java.util.ArrayList;
import java.util.List;

/** Un concept du lot : son entité Wikidata et les propositions comparées à l'existant. */
final class WikidataBatchEntry {

    static final String QUEUED = "queued";
    /** Entité connue, au moins une chose à écrire. */
    static final String READY = "ready";
    /** Plusieurs entités possibles : l'utilisateur choisit. */
    static final String CONFIRM = "confirm";
    /** Entité connue, tout est déjà en local. */
    static final String NOTHING = "nothing";
    static final String NOMATCH = "nomatch";
    /** Pas d'alignement Wikidata et recherche d'alignement non demandée. */
    static final String UNALIGNED = "unaligned";
    static final String ERROR = "error";
    static final String DONE = "done";

    final String conceptId;
    String label;
    String state = QUEUED;
    String entityId;
    String entityLabel;
    boolean alignedBefore;
    boolean addAlignment;
    List<WikidataClient.EntityHit> candidates = new ArrayList<>();
    WikidataEnrichment enrichment = new WikidataEnrichment();
    String message = "";
    long rev;

    WikidataBatchEntry(String conceptId) {
        this.conceptId = conceptId;
        this.label = conceptId;
    }

    String entityUri() {
        return entityId == null ? null : "http://www.wikidata.org/entity/" + entityId;
    }
}
