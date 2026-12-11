package fr.cnrs.opentheso.toolbox.api;

import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.toolbox.model.StatisticsCandidateLife;
import fr.cnrs.opentheso.toolbox.model.StatisticsCollectionCoverage;
import fr.cnrs.opentheso.toolbox.model.StatisticsCompleteness;
import fr.cnrs.opentheso.toolbox.model.StatisticsKpis;
import fr.cnrs.opentheso.toolbox.model.StatisticsOverview;
import fr.cnrs.opentheso.toolbox.service.DefinitionTranslationService;
import fr.cnrs.opentheso.toolbox.service.ThesaurusStatisticsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatsApiControllerTest {

    @Mock
    private ThesaurusStatisticsService thesaurusStatisticsService;
    @Mock
    private DefinitionTranslationService definitionTranslationService;
    @Mock
    private ThesaurusContext thesaurusContext;

    private StatsApiController controller;

    @BeforeEach
    void setUp() {
        controller = new StatsApiController(thesaurusStatisticsService, definitionTranslationService, thesaurusContext, org.mockito.Mockito.mock(fr.cnrs.opentheso.rights.ThesaurusReadAccess.class));
        lenient().when(thesaurusContext.resolveThesaurusId()).thenReturn("th17");
    }

    @Test
    void definitionsRefuseAnInvalidLanguageChoice() {
        when(definitionTranslationService.load("th17", "fr", "fr", null, null))
                .thenThrow(new IllegalArgumentException("source and target languages must differ"));

        var error = assertThrows(ResponseStatusException.class,
                () -> controller.definitions("fr", "fr", null, null));

        assertEquals(400, error.getStatusCode().value());
    }

    @Test
    void kpisArePublicAndUsePendingCandidates() {
        var kpis = new StatisticsKpis(4382, 21, 12, 4);
        when(thesaurusStatisticsService.loadKpis("th17")).thenReturn(kpis);

        assertSame(kpis, controller.kpis());
    }

    @Test
    void overviewIsPublicLikeThePrototypeHomeCard() {
        when(thesaurusContext.resolveWorkLanguage()).thenReturn("fr");
        var overview = new StatisticsOverview(
                new StatisticsKpis(1, 2, 3, 4),
                List.of(),
                List.of(),
                new StatisticsCollectionCoverage("", "", 0, 0),
                StatisticsCandidateLife.empty(),
                List.of()
        );
        when(thesaurusStatisticsService.loadOverview("th17", "fr")).thenReturn(overview);

        assertSame(overview, controller.overview());
    }

    @Test
    void completenessIsPublicLikeThePrototypeHomeCard() {
        var completeness = new StatisticsCompleteness(7, 40);
        when(thesaurusStatisticsService.loadCompleteness("th17")).thenReturn(completeness);

        assertSame(completeness, controller.completeness());
    }
}
