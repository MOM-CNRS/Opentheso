package fr.cnrs.opentheso.concept.api;

import fr.cnrs.opentheso.concept.history.ConceptChangeLogPurgeService;
import fr.cnrs.opentheso.concept.history.ConceptChangeLogReadService;
import fr.cnrs.opentheso.rights.Permission;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * Historique d'un concept pour le bloc de la fiche. Il montre qui a modifié quoi :
 * réservé aux administrateurs du thésaurus et aux super-administrateurs (même règle que l'affichage du bloc).
 */
@RestController
@RequestMapping("/api/concepts")
@RequiredArgsConstructor
public class ConceptHistoryApiController {

    private final ConceptChangeLogReadService readService;
    private final ConceptChangeLogPurgeService purgeService;
    private final RightsService rightsService;
    private final AuthenticatedUserSource authenticatedUserSource;

    @GetMapping(value = "/history", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<ConceptChangeLogReadService.Entry>> history(
            @RequestParam(required = false) String thesaurusId,
            @RequestParam(required = false) String conceptId,
            @RequestParam(required = false) String lang,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to
    ) {
        if (StringUtils.isAnyBlank(thesaurusId, conceptId)) {
            return ResponseEntity.badRequest().build();
        }
        LocalDate[] dates = parseDates(from, to);
        if (dates == null) {
            return ResponseEntity.badRequest().build();
        }
        ResponseEntity<List<ConceptChangeLogReadService.Entry>> refused = refuseUnlessAdmin(thesaurusId);
        if (refused != null) {
            return refused;
        }
        return ResponseEntity.ok(readService.load(thesaurusId, conceptId, lang, dates[0], dates[1]));
    }

    /** Journal de tout le thésaurus (page Journal des modifications), concepts supprimés compris. */
    @GetMapping(value = "/history/thesaurus", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<ConceptChangeLogReadService.Entry>> thesaurusHistory(
            @RequestParam(required = false) String thesaurusId,
            @RequestParam(required = false) String lang,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String element,
            @RequestParam(required = false) String action
    ) {
        if (StringUtils.isBlank(thesaurusId) || !isCode(element) || !isCode(action)) {
            return ResponseEntity.badRequest().build();
        }
        LocalDate[] dates = parseDates(from, to);
        if (dates == null) {
            return ResponseEntity.badRequest().build();
        }
        ResponseEntity<List<ConceptChangeLogReadService.Entry>> refused = refuseUnlessAdmin(thesaurusId);
        if (refused != null) {
            return refused;
        }
        return ResponseEntity.ok(readService.loadThesaurus(thesaurusId, lang,
                new ConceptChangeLogReadService.Filter(dates[0], dates[1],
                        StringUtils.trimToNull(element), StringUtils.trimToNull(action))));
    }

    /**
     * Purge des lignes affichées par les filtres de la page Journal du thésaurus (leurs identifiants).
     * Réservée, comme la page, aux administrateurs du thésaurus et aux super-administrateurs : pas aux managers.
     * Les /api ne portant pas de jeton CSRF, la requête doit être en JSON et venir de la même origine.
     */
    @PostMapping(value = "/history/thesaurus/purge",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Integer>> purgeThesaurusHistory(
            @RequestBody(required = false) PurgeRequest body,
            HttpServletRequest request
    ) {
        if (body == null || StringUtils.isBlank(body.thesaurusId()) || body.ids() == null || body.ids().isEmpty()
                || body.ids().size() > ConceptChangeLogPurgeService.MAX_IDS) {
            return ResponseEntity.badRequest().build();
        }
        if (!sameOrigin(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        ResponseEntity<Map<String, Integer>> refused = refuseUnlessAdmin(body.thesaurusId());
        if (refused != null) {
            return refused;
        }
        Integer userId = authenticatedUserSource.getUserId().orElse(null);
        return ResponseEntity.ok(Map.of("deleted", purgeService.purge(body.thesaurusId(), body.ids(), userId)));
    }

    /** Lignes du journal à purger : celles d'un seul thésaurus, désignées par leur identifiant. */
    public record PurgeRequest(String thesaurusId, List<Long> ids) {
    }

    /** L'en-tête Origin, quand le navigateur l'envoie, doit désigner ce serveur (Host ou X-Forwarded-Host). */
    static boolean sameOrigin(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (StringUtils.isBlank(origin) || "null".equals(origin)) {
            return StringUtils.isBlank(origin);
        }
        try {
            URI uri = URI.create(origin.trim());
            String originHost = uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
            // Derrière un proxy inverse, Host peut être réécrit : l'hôte public est alors dans X-Forwarded-Host
            for (String header : new String[]{"Host", "X-Forwarded-Host"}) {
                String value = request.getHeader(header);
                if (StringUtils.isNotBlank(value)) {
                    String host = value.split(",")[0].trim();
                    if (host.equalsIgnoreCase(originHost) || host.equalsIgnoreCase(uri.getHost())) {
                        return true;
                    }
                }
            }
            return false;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** {@code null} si l'accès est permis, sinon la réponse 401 / 403. */
    private <T> ResponseEntity<T> refuseUnlessAdmin(String thesaurusId) {
        Integer userId = authenticatedUserSource.getUserId().orElse(null);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!rightsService.can(userId, Permission.SUPER_ADMIN)
                && !rightsService.canOnThesaurus(userId, Permission.MANAGE_THESAURUS, thesaurusId.trim())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return null;
    }

    /** Bornes de dates (null = sans borne), ou {@code null} si une date est mal écrite. */
    private static LocalDate[] parseDates(String from, String to) {
        try {
            return new LocalDate[]{
                    StringUtils.isBlank(from) ? null : LocalDate.parse(from.trim()),
                    StringUtils.isBlank(to) ? null : LocalDate.parse(to.trim())};
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Élément ou action du journal : un code court en lettres (label, note, DELETE…). */
    private static boolean isCode(String value) {
        return StringUtils.isBlank(value) || value.trim().matches("[A-Za-z]{1,32}");
    }
}
