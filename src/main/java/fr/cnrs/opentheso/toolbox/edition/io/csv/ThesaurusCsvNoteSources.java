package fr.cnrs.opentheso.toolbox.edition.io.csv;

import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import org.apache.commons.lang3.StringUtils;

/**
 * Colonnes CSV des sources de notes : {@code source(skos:definition)@fr} à côté de {@code skos:definition@fr}.
 * Les sources y sont séparées par {@code ##}, dans le même ordre que les notes (vide : note sans source).
 * Le nom ne commence pas par {@code dcterms:} (lu comme métadonnée du concept) et garde la langue après {@code @}.
 */
public final class ThesaurusCsvNoteSources {

    private ThesaurusCsvNoteSources() {
    }

    public static String sourceColumn(int property, String lang) {
        return sourceColumn(noteColumn(property), lang);
    }

    /** {@code skos:definition@fr} → {@code source(skos:definition)@fr} ; sans langue : {@code source(skos:definition)}. */
    public static String sourceColumn(String noteColumn, String lang) {
        String base = "source(" + noteColumn + ")";
        return StringUtils.isBlank(lang) ? base : base + "@" + lang.trim();
    }

    static String noteColumn(int property) {
        return switch (property) {
            case SKOSProperty.DEFINITION -> "skos:definition";
            case SKOSProperty.SCOPE_NOTE -> "skos:scopeNote";
            case SKOSProperty.EXAMPLE -> "skos:example";
            case SKOSProperty.HISTORY_NOTE -> "skos:historyNote";
            case SKOSProperty.EDITORIAL_NOTE -> "skos:editorialNote";
            case SKOSProperty.CHANGE_NOTE -> "skos:changeNote";
            default -> "skos:note";
        };
    }
}
