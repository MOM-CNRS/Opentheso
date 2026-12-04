package fr.cnrs.opentheso.publichome.model;

import java.util.List;

/**
 * Résultats de la recherche grand public.
 *
 * @param query         texte cherché (sans filtre)
 * @param total         nombre de concepts trouvés dans les thésaurus retenus
 * @param searchedCount nombre de thésaurus publics interrogés
 * @param hits          résultats classés : libellé identique au texte cherché d'abord, puis nom, synonyme, définition
 * @param thesauri      thésaurus ayant des résultats, avec leur nombre, pour le filtre (avant le filtre de thésaurus)
 * @param truncated     d'autres résultats existent au-delà de la limite demandée
 */
public record PublicSearchResponse(
        String query,
        int total,
        int searchedCount,
        List<PublicSearchHit> hits,
        List<ThesaurusCount> thesauri,
        boolean truncated
) {

    public record ThesaurusCount(String id, String name, int count) {
    }

    public static PublicSearchResponse empty(String query, int searchedCount) {
        return new PublicSearchResponse(query == null ? "" : query, 0, searchedCount, List.of(), List.of(), false);
    }
}
