package fr.cnrs.opentheso.concept.api;

import fr.cnrs.opentheso.concept.search.model.InstanceSearchResponse;
import fr.cnrs.opentheso.concept.search.service.InstanceConceptSearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Recherche de concepts dans tous les thésaurus publics (barre de la page d'accueil). */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class InstanceSearchApiController {

    private final InstanceConceptSearchService instanceConceptSearchService;

    @GetMapping(value = "/instance-search", produces = MediaType.APPLICATION_JSON_VALUE)
    public InstanceSearchResponse search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String lang,
            @RequestParam(required = false) String ui,
            @RequestParam(required = false, defaultValue = "5") int limit
    ) {
        return instanceConceptSearchService.search(q, lang, ui, limit);
    }
}
