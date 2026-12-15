package fr.cnrs.opentheso.stats.api;

import fr.cnrs.opentheso.admin.policy.SuperAdminAccessPolicy;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import fr.cnrs.opentheso.stats.model.ConceptMissingDefinition;
import fr.cnrs.opentheso.stats.model.ConceptToTranslate;
import fr.cnrs.opentheso.stats.model.InstanceDashboardFilters;
import fr.cnrs.opentheso.stats.model.InstanceDashboardOverview;
import fr.cnrs.opentheso.stats.model.QualityDrawerPage;
import fr.cnrs.opentheso.stats.model.StatRange;
import fr.cnrs.opentheso.stats.model.ThesaurusQualitySnapshot;
import fr.cnrs.opentheso.stats.service.InstanceDashboardService;
import fr.cnrs.opentheso.stats.service.ThesaurusQualityService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/instance-stats")
@RequiredArgsConstructor
public class InstanceDashboardController {

    private final InstanceDashboardService instanceDashboardService;
    private final ThesaurusQualityService thesaurusQualityService;
    private final SuperAdminAccessPolicy superAdminAccessPolicy;
    private final AuthenticatedUserSource authenticatedUserSource;

    @GetMapping(value = "/filters", produces = MediaType.APPLICATION_JSON_VALUE)
    public InstanceDashboardFilters filters() {
        requireAdmin();
        return instanceDashboardService.filters();
    }

    @GetMapping(value = "/overview", produces = MediaType.APPLICATION_JSON_VALUE)
    public InstanceDashboardOverview overview(
            @RequestParam(required = false) Integer days,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String thesaurusId
    ) {
        requireAdmin();
        return instanceDashboardService.overview(range(days, from, to), thesaurusId);
    }

    /** Tous les appels API de la période, en CSV (date et heure, méthode, URL). */
    @GetMapping("/api-calls.csv")
    public void apiCallsCsv(
            @RequestParam(required = false) Integer days,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletResponse response
    ) throws IOException {
        requireAdmin();
        StatRange period = range(days, from, to);
        response.setContentType("text/csv;charset=UTF-8");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Content-Disposition",
                "attachment; filename=\"appels-api_" + period.from() + "_" + period.to() + ".csv\"");
        Writer out = response.getWriter();
        instanceDashboardService.writeApiCallsCsv(period, out);
        out.flush();
    }

    static StatRange range(Integer days, LocalDate from, LocalDate to) {
        try {
            return StatRange.of(days, from, to);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @GetMapping(value = "/quality", produces = MediaType.APPLICATION_JSON_VALUE)
    public ThesaurusQualitySnapshot quality(@RequestParam String thesaurusId) {
        requireAdmin();
        requireThesaurus(thesaurusId);
        return thesaurusQualityService.load(thesaurusId.trim());
    }

    @GetMapping(value = "/quality/to-translate", produces = MediaType.APPLICATION_JSON_VALUE)
    public QualityDrawerPage<ConceptToTranslate> toTranslate(
            @RequestParam String thesaurusId,
            @RequestParam int languages
    ) {
        requireAdmin();
        requireThesaurus(thesaurusId);
        return thesaurusQualityService.conceptsToTranslate(thesaurusId.trim(), languages);
    }

    @GetMapping(value = "/quality/missing-definitions", produces = MediaType.APPLICATION_JSON_VALUE)
    public QualityDrawerPage<ConceptMissingDefinition> missingDefinitions(
            @RequestParam String thesaurusId,
            @RequestParam String lang
    ) {
        requireAdmin();
        requireThesaurus(thesaurusId);
        return thesaurusQualityService.missingDefinitions(thesaurusId.trim(), lang);
    }

    private void requireAdmin() {
        superAdminAccessPolicy.requireSuperAdmin(authenticatedUserSource.getUserId().orElse(null));
    }

    private static void requireThesaurus(String thesaurusId) {
        if (StringUtils.isBlank(thesaurusId)) {
            throw new IllegalArgumentException("thesaurusId is required");
        }
    }
}
