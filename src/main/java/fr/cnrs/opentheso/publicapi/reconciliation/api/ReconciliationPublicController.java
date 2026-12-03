package fr.cnrs.opentheso.publicapi.reconciliation.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import fr.cnrs.opentheso.publicapi.reconciliation.service.ReconciliationPublicService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController("publicReconciliationController")
@RequestMapping("/openapi/v2/public/reconciliation")
@RequiredArgsConstructor
@Tag(name = "Réconciliation OpenRefine (public)", description = "Service de réconciliation OpenRefine (sans authentification)")
public class ReconciliationPublicController {

    private final ReconciliationPublicService reconciliationPublicService;

    @GetMapping(value = "/{thesaurusId}/{lang}/manifest", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Manifeste du service de réconciliation OpenRefine")
    public Map<String, Object> manifest(
            @PathVariable String thesaurusId,
            @PathVariable String lang,
            HttpServletRequest request
    ) {
        return reconciliationPublicService.metadata(baseUrl(request), thesaurusId, lang);
    }

    /**
     * URL de service OpenRefine : sans paramètre, renvoie le manifeste (ajout du service) ;
     * avec {@code queries}, réconcilie (certains clients interrogent en GET).
     */
    @GetMapping(value = "/{thesaurusId}/{lang}/reconcile", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "URL de service OpenRefine : manifeste (sans paramètre) ou réconciliation (queries)")
    public Map<String, Object> reconcileGet(
            @PathVariable String thesaurusId,
            @PathVariable String lang,
            @RequestParam(required = false) String queries,
            HttpServletRequest request
    ) throws JsonProcessingException {
        if (queries == null || queries.isBlank()) {
            return reconciliationPublicService.metadata(baseUrl(request), thesaurusId, lang);
        }
        return reconciliationPublicService.reconcile(baseUrl(request), thesaurusId, lang, queries);
    }

    /**
     * Point d'entrée POST unique (comme l'API V1) : {@code extend} → enrichissement,
     * {@code queries} → réconciliation par lot, sinon manifeste.
     */
    @PostMapping(value = "/{thesaurusId}/{lang}/reconcile", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Réconciliation par lot (queries) ou enrichissement (extend) OpenRefine")
    public Map<String, Object> reconcilePost(
            @PathVariable String thesaurusId,
            @PathVariable String lang,
            @RequestParam(required = false) String queries,
            @RequestParam(required = false) String extend,
            HttpServletRequest request
    ) throws JsonProcessingException {
        if (extend != null && !extend.isBlank()) {
            return reconciliationPublicService.extend(baseUrl(request), thesaurusId, lang, extend);
        }
        if (queries != null && !queries.isBlank()) {
            return reconciliationPublicService.reconcile(baseUrl(request), thesaurusId, lang, queries);
        }
        return reconciliationPublicService.metadata(baseUrl(request), thesaurusId, lang);
    }

    @GetMapping(value = "/{thesaurusId}/{lang}/suggest/entity", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Autocomplétion d'entités pour OpenRefine")
    public Map<String, Object> suggestEntity(
            @PathVariable String thesaurusId,
            @PathVariable String lang,
            @RequestParam String prefix,
            HttpServletRequest request
    ) {
        return reconciliationPublicService.suggestEntity(baseUrl(request), thesaurusId, lang, prefix);
    }

    @GetMapping(value = "/suggest/properties", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Liste des propriétés utilisables pour la réconciliation")
    public Map<String, Object> suggestProperties() {
        return reconciliationPublicService.suggestProperties();
    }

    @GetMapping(value = {"/propose-properties", "/propose_properties"}, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Propriétés proposées pour l'enrichissement OpenRefine")
    public Map<String, Object> proposeProperties() {
        return reconciliationPublicService.proposeProperties();
    }

    @GetMapping(value = "/preview/{thesaurusId}/{conceptId}", produces = "text/html")
    @Operation(summary = "Aperçu HTML d'un concept (survol OpenRefine)")
    public ResponseEntity<String> preview(
            @PathVariable String thesaurusId,
            @PathVariable String conceptId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok()
                .header("Content-Security-Policy", "frame-ancestors 'self' *")
                .body(reconciliationPublicService.preview(thesaurusId, conceptId, lang));
    }

    /** URL publique de l'instance ; respecte un proxy inverse (X-Forwarded-Proto / X-Forwarded-Host). */
    private String baseUrl(HttpServletRequest request) {
        String forwardedHost = firstHeaderValue(request, "X-Forwarded-Host");
        if (forwardedHost != null) {
            String forwardedProto = firstHeaderValue(request, "X-Forwarded-Proto");
            String scheme = forwardedProto != null ? forwardedProto : request.getScheme();
            return scheme + "://" + forwardedHost + request.getContextPath();
        }
        String scheme = request.getScheme();
        String host = request.getServerName();
        int port = request.getServerPort();
        boolean isDefaultPort = ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
        String authority = isDefaultPort ? host : host + ":" + port;
        return scheme + "://" + authority + request.getContextPath();
    }

    private static String firstHeaderValue(HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        if (value == null || value.isBlank()) {
            return null;
        }
        String first = value.split(",")[0].trim();
        return first.matches("[A-Za-z0-9.:\\-\\[\\]]+") ? first : null;
    }
}
