package fr.cnrs.opentheso.concept.api;

import fr.cnrs.opentheso.rights.ThesaurusReadAccess;
import fr.cnrs.opentheso.concept.model.ConceptTableRowsResponse;
import fr.cnrs.opentheso.concept.service.ConceptTableConsultationService;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Vue tableau : réservée aux utilisateurs connectés (elle expose les noms des contributeurs,
 * les dates de modification et les candidats).
 */
@RestController
@RequestMapping("/api")
public class TableApiController {

    private final ThesaurusReadAccess thesaurusReadAccess;

    private final AuthenticatedUserSource authenticatedUserSource;

    private final ConceptTableConsultationService conceptTableConsultationService;

    public TableApiController(ConceptTableConsultationService conceptTableConsultationService,
                              ThesaurusReadAccess thesaurusReadAccess,
                              AuthenticatedUserSource authenticatedUserSource) {
        this.thesaurusReadAccess = thesaurusReadAccess;
        this.authenticatedUserSource = authenticatedUserSource;
        this.conceptTableConsultationService = conceptTableConsultationService;
    }

    @GetMapping(value = "/table-rows", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ConceptTableRowsResponse> tableRows(
            @RequestParam(required = false) String thesaurusId,
            @RequestParam(required = false) String lang
    ) {
        if (!authenticatedUserSource.isLoggedIn()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        thesaurusReadAccess.require(thesaurusId);
        if (StringUtils.isBlank(thesaurusId)) {
            return ResponseEntity.ok(new ConceptTableRowsResponse(List.of(), false));
        }
        String resolvedLang = StringUtils.firstNonBlank(lang, "fr");
        return ResponseEntity.ok(conceptTableConsultationService.loadRows(thesaurusId, resolvedLang));
    }
}
