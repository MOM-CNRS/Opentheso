package fr.cnrs.opentheso.concept.search.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Résultat de la barre de recherche.
 *
 * @param group libellé en doublon que ce concept partage avec d'autres (recherche des doublons), sinon {@code null}
 * @param match pour un doublon : {@code pref} si c'est le libellé préférentiel du concept, {@code alt} si c'est un synonyme
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ThesaurusBarSearchHit(
        String id,
        String label,
        String kind,
        String via,
        boolean deprecated,
        String path,
        String group,
        String match
) {

    public ThesaurusBarSearchHit(String id, String label, String kind, String via, boolean deprecated, String path) {
        this(id, label, kind, via, deprecated, path, null, null);
    }
}
