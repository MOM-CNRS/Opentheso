package fr.cnrs.opentheso.toolbox.service;

import fr.cnrs.opentheso.setting.service.ThesaurusWorkLanguageService;
import fr.cnrs.opentheso.shared.time.Dates;
import fr.cnrs.opentheso.toolbox.model.DefinitionTranslationProgress.Month;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxStatisticsQueryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DefinitionTranslationServiceTest {

    @Mock
    private ToolboxStatisticsQueryRepository repository;
    @Mock
    private ThesaurusWorkLanguageService workLanguageService;
    @InjectMocks
    private DefinitionTranslationService service;

    @Test
    void load_fillsMonthsWithoutTranslationAndKeepsEarlierOnesApart() {
        LocalDate from = LocalDate.of(2025, 11, 15);
        LocalDate to = LocalDate.of(2026, 2, 10);
        when(repository.countTranslatedDefinitionsByMonth("TH1", "fr", "en", from, to))
                .thenReturn(Map.of("before", 40, "2025-11", 5, "2026-02", 7));
        when(repository.countDefinedConcepts("TH1", "fr", to)).thenReturn(100);

        var progress = service.load("TH1", "FR", " en ", from, to);

        assertEquals(List.of(new Month("2025-11", 5), new Month("2025-12", 0), new Month("2026-01", 0),
                new Month("2026-02", 7)), progress.months());
        assertEquals(100, progress.sourceTotal());
        assertEquals(40, progress.before());
        assertEquals(12, progress.added());
    }

    @Test
    void load_defaultsToSourceLanguageAndLast24Months() {
        when(workLanguageService.resolveForThesaurus("TH1")).thenReturn("de");
        when(repository.countTranslatedDefinitionsByMonth(eq("TH1"), eq("de"), eq("en"), any(), any()))
                .thenReturn(Map.of());

        var progress = service.load("TH1", null, "en", null, Dates.nowDate().plusYears(3));

        assertEquals("de", progress.source());
        assertEquals(Dates.nowDate(), progress.to());
        assertEquals(24, progress.months().size());
        assertEquals(1, progress.from().getDayOfMonth());
    }

    @Test
    void load_refusesMissingOrIdenticalLanguagesAndReversedDates() {
        assertThrows(IllegalArgumentException.class, () -> service.load("TH1", "fr", " ", null, null));
        assertThrows(IllegalArgumentException.class, () -> service.load("TH1", "fr", "FR", null, null));
        assertThrows(IllegalArgumentException.class, () -> service.load("TH1", "fr", "en",
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1)));
    }
}
