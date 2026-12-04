package fr.cnrs.opentheso.publichome.api;

import fr.cnrs.opentheso.publichome.model.PublicSearchResponse;
import fr.cnrs.opentheso.publichome.service.PublicHomeSearchService;
import fr.cnrs.opentheso.suggestion.service.InstanceFeatureService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

/** Recherche de l'accueil grand public (thésaurus publics seulement). */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PublicHomeSearchController {

    /** Au-delà, « Afficher plus » ne lit plus de nouveaux résultats. */
    static final int MAX_PER_THESAURUS = 20;

    private final PublicHomeSearchService publicHomeSearchService;
    private final InstanceFeatureService instanceFeatureService;

    @GetMapping(value = "/public-search", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PublicSearchResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "all") String scope,
            @RequestParam(required = false) String lang,
            @RequestParam(required = false) String ui,
            @RequestParam(required = false) String thesauri,
            @RequestParam(required = false) String domain,
            @RequestParam(required = false, defaultValue = "10") int limit
    ) {
        if (!instanceFeatureService.current().publicHomeEnabled()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        List<String> ids = thesauri == null || thesauri.isBlank() ? List.of()
                : Arrays.stream(thesauri.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        int size = Math.max(1, Math.min(limit, MAX_PER_THESAURUS));
        return ResponseEntity.ok(publicHomeSearchService.search(q, scope, lang, ui, ids, domain, size));
    }
}
