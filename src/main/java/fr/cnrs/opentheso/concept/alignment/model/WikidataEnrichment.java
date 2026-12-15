package fr.cnrs.opentheso.concept.alignment.model;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** Propositions d'enrichissement Wikidata pour un concept, comparées à l'existant. */
@Data
public class WikidataEnrichment implements Serializable {

    private String entityId;
    private String entityUri;
    private String remoteLabel;
    private List<WikidataEnrichItem> labels = new ArrayList<>();
    private List<WikidataEnrichItem> definitions = new ArrayList<>();
    private List<WikidataEnrichItem> images = new ArrayList<>();
    private List<WikidataEnrichItem> gps = new ArrayList<>();
    /** Formes alternatives (alias Wikidata), proposées comme synonymes ; vide sauf demande explicite. */
    private List<WikidataEnrichItem> aliases = new ArrayList<>();
    /** Valeurs identiques à l'existant, non proposées. */
    private int identicalCount;

    public boolean isEmpty() {
        return labels.isEmpty() && definitions.isEmpty() && images.isEmpty() && gps.isEmpty()
                && aliases.isEmpty();
    }

    public List<WikidataEnrichItem> getAll() {
        List<WikidataEnrichItem> all = new ArrayList<>(labels);
        all.addAll(definitions);
        all.addAll(images);
        all.addAll(gps);
        all.addAll(aliases);
        return all;
    }

    /** Suffixe de source ajouté aux définitions : {@code (Wikidata, Q178401)}. */
    public String getSourceSuffix() {
        return "(Wikidata, " + entityId + ")";
    }
}
