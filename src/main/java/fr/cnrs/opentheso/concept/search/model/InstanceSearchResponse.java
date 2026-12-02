package fr.cnrs.opentheso.concept.search.model;

import java.util.List;

/**
 * Recherche de concepts dans tous les thésaurus publics.
 *
 * @param query          texte cherché, sans le filtre {@code domaine:}
 * @param domain         filtre {@code domaine:} appliqué aux thésaurus (vide si aucun)
 * @param project        filtre {@code projet:} appliqué aux thésaurus (vide si aucun)
 * @param total          nombre de concepts trouvés, tous thésaurus confondus
 * @param searchedCount  nombre de thésaurus publics interrogés (après le filtre de domaine)
 * @param groups         un groupe par thésaurus ayant au moins un résultat, du plus fourni au moins fourni
 */
public record InstanceSearchResponse(
        String query,
        String domain,
        String project,
        int total,
        int searchedCount,
        List<InstanceSearchGroup> groups
) {

    public static InstanceSearchResponse empty(String query, String domain, String project, int searchedCount) {
        return new InstanceSearchResponse(query == null ? "" : query, domain == null ? "" : domain,
                project == null ? "" : project, 0, searchedCount, List.of());
    }
}
