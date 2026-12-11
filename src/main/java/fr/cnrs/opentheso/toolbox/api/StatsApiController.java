package fr.cnrs.opentheso.toolbox.api;

import fr.cnrs.opentheso.rights.ThesaurusReadAccess;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.toolbox.model.DefinitionTranslationProgress;
import fr.cnrs.opentheso.toolbox.model.StatisticsCompleteness;
import fr.cnrs.opentheso.toolbox.model.StatisticsKpis;
import fr.cnrs.opentheso.toolbox.model.StatisticsOverview;
import fr.cnrs.opentheso.toolbox.service.DefinitionTranslationService;
import fr.cnrs.opentheso.toolbox.service.ThesaurusStatisticsService;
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

import java.time.LocalDate;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class StatsApiController {

    private final ThesaurusStatisticsService thesaurusStatisticsService;
    private final DefinitionTranslationService definitionTranslationService;
    private final ThesaurusContext thesaurusContext;
    private final ThesaurusReadAccess thesaurusReadAccess;

    @GetMapping(value = "/stats/kpis", produces = MediaType.APPLICATION_JSON_VALUE)
    public StatisticsKpis kpis() {
        return thesaurusStatisticsService.loadKpis(thesaurusId());
    }

    @GetMapping(value = "/stats/overview", produces = MediaType.APPLICATION_JSON_VALUE)
    public StatisticsOverview overview() {
        return thesaurusStatisticsService.loadOverview(thesaurusId(), workLang());
    }

    @GetMapping(value = "/stats/completeness", produces = MediaType.APPLICATION_JSON_VALUE)
    public StatisticsCompleteness completeness() {
        return thesaurusStatisticsService.loadCompleteness(thesaurusId());
    }

    /** Traduction des définitions entre deux dates ; {@code target} est obligatoire. */
    @GetMapping(value = "/stats/definitions", produces = MediaType.APPLICATION_JSON_VALUE)
    public DefinitionTranslationProgress definitions(
            @RequestParam(required = false) String source,
            @RequestParam String target,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        try {
            return definitionTranslationService.load(thesaurusId(), source, target, from, to);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        }
    }

    private String thesaurusId() {
        String thesaurusId = thesaurusContext.resolveThesaurusId();
        thesaurusReadAccess.require(thesaurusId);
        return thesaurusId;
    }

    private String workLang() {
        return StringUtils.defaultIfBlank(thesaurusContext.resolveWorkLanguage(), "fr");
    }
}
