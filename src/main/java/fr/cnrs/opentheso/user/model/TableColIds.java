package fr.cnrs.opentheso.user.model;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class TableColIds {

    public static final String STATUS = "status";
    public static final String TYPE = "type";
    public static final String NOTATION = "notation";
    public static final String PATH = "path";
    public static final String ALT_LABELS = "altlabels";
    public static final String ID = "id";
    public static final String COLLECTION = "collection";
    public static final String MODIFIED = "modified";
    public static final String TRANSLATIONS = "translations";
    public static final String DEFINITION = "definition";
    public static final String ALIGNMENTS = "alignments";
    public static final String CREATED = "created";
    public static final String ARK = "ark";

    /** Ordre d'affichage des colonnes (après « Concept », toujours visible). */
    public static final List<String> ALL = List.of(
            STATUS, ID, COLLECTION, MODIFIED, TRANSLATIONS, ALT_LABELS, DEFINITION, ALIGNMENTS,
            PATH, NOTATION, TYPE, CREATED, ARK);

    /** Colonnes utiles au suivi du thésaurus ; les autres restent disponibles dans les options. */
    public static final Set<String> DEFAULT_SELECTED = Set.of(STATUS, ID, MODIFIED, TRANSLATIONS);

    private TableColIds() {
    }

    public static Set<String> normalizeSelected(Iterable<String> selected) {
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        if (selected != null) {
            for (String id : selected) {
                if (id != null && ALL.contains(id)) {
                    normalized.add(id);
                }
            }
        }
        return Set.copyOf(normalized);
    }
}
