package fr.cnrs.opentheso.publicapi.concept.api;

import fr.cnrs.opentheso.concept.search.model.InstanceSearchResponse;
import fr.cnrs.opentheso.concept.search.service.InstanceConceptSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Recherche de concepts dans tous les thésaurus publics de l'instance.
 * Même service que la barre de la page d'accueil ({@code /api/instance-search}).
 */
@RestController
@RequestMapping("/openapi/v2/public/concepts")
@RequiredArgsConstructor
@Tag(name = "Recherche de concepts (public)", description = "Recherche et autocomplétion publiques de concepts (sans authentification)")
public class InstanceSearchPublicController {

    private final InstanceConceptSearchService instanceConceptSearchService;

    @GetMapping(value = "/search", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Recherche de concepts dans tous les thésaurus publics",
            description = "Résultats groupés par thésaurus, du plus fourni au moins fourni. Les thésaurus privés "
                    + "ne sont jamais interrogés. Préfixes acceptés dans q : id:, pref:, alt:, def: (définition ; note: reste accepté). "
                    + "domaine:xxx (ou domaine:\"deux mots\") limite la recherche aux thésaurus dont le domaine contient ce texte ; "
                    + "projet:xxx fait de même avec les projets du thésaurus.")
    public InstanceSearchResponse search(
            @Parameter(description = "Texte cherché (2 caractères au moins)") @RequestParam String q,
            @Parameter(description = "Langue des libellés ; vide = toutes les langues") @RequestParam(required = false) String lang,
            @Parameter(description = "Nombre de concepts renvoyés par thésaurus (1 à 20)") @RequestParam(defaultValue = "5") int limit
    ) {
        return instanceConceptSearchService.search(q, lang, lang, limit);
    }
}
