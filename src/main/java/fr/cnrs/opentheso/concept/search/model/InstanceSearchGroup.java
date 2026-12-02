package fr.cnrs.opentheso.concept.search.model;

import java.util.List;

/** Résultats d'un thésaurus dans la recherche de toute l'instance : premiers concepts et total. */
public record InstanceSearchGroup(
        String thesaurusId,
        String name,
        String domain,
        String projects,
        int total,
        List<ThesaurusBarSearchHit> hits
) {
}
