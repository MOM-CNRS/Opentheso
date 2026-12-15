package fr.cnrs.opentheso.stats.api;

import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import fr.cnrs.opentheso.stats.model.ConceptMissingDefinition;
import fr.cnrs.opentheso.stats.model.ConceptToTranslate;
import fr.cnrs.opentheso.stats.model.InstanceDashboardOverview;
import fr.cnrs.opentheso.stats.model.QualityDrawerPage;
import fr.cnrs.opentheso.stats.model.ThesaurusQualitySnapshot;
import fr.cnrs.opentheso.stats.policy.ThesaurusStatsAccessPolicy;
import fr.cnrs.opentheso.stats.service.InstanceDashboardService;
import fr.cnrs.opentheso.stats.service.ThesaurusQualityService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Statistiques détaillées d'un thésaurus, pour sa page Statistiques : mêmes services que le
 * tableau de bord d'instance ({@link InstanceDashboardController}), limités au thésaurus et
 * ouverts à ses gestionnaires (qualité) et administrateurs (audience).
 */
@RestController
@RequestMapping("/api/thesaurus-stats")
@RequiredArgsConstructor
public class ThesaurusDashboardController {

    private final InstanceDashboardService instanceDashboardService;
    private final ThesaurusQualityService thesaurusQualityService;
    private final ThesaurusStatsAccessPolicy accessPolicy;
    private final AuthenticatedUserSource authenticatedUserSource;

    @GetMapping(value = "/overview", produces = MediaType.APPLICATION_JSON_VALUE)
    public InstanceDashboardOverview overview(
            @RequestParam(required = false) Integer days,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam String thesaurusId
    ) {
        accessPolicy.requireUsage(userId(), thesaurusId);
        return instanceDashboardService.thesaurusOverview(
                InstanceDashboardController.range(days, from, to), thesaurusId.trim());
    }

    @GetMapping(value = "/quality", produces = MediaType.APPLICATION_JSON_VALUE)
    public ThesaurusQualitySnapshot quality(@RequestParam String thesaurusId) {
        accessPolicy.requireQuality(userId(), thesaurusId);
        return thesaurusQualityService.load(thesaurusId.trim());
    }

    @GetMapping(value = "/quality/to-translate", produces = MediaType.APPLICATION_JSON_VALUE)
    public QualityDrawerPage<ConceptToTranslate> toTranslate(
            @RequestParam String thesaurusId,
            @RequestParam int languages
    ) {
        accessPolicy.requireQuality(userId(), thesaurusId);
        return thesaurusQualityService.conceptsToTranslate(thesaurusId.trim(), languages);
    }

    @GetMapping(value = "/quality/missing-definitions", produces = MediaType.APPLICATION_JSON_VALUE)
    public QualityDrawerPage<ConceptMissingDefinition> missingDefinitions(
            @RequestParam String thesaurusId,
            @RequestParam String lang
    ) {
        accessPolicy.requireQuality(userId(), thesaurusId);
        return thesaurusQualityService.missingDefinitions(thesaurusId.trim(), lang);
    }

    private Integer userId() {
        return authenticatedUserSource.getUserId().orElse(null);
    }
}
