package fr.cnrs.opentheso.toolbox.service;

import fr.cnrs.opentheso.setting.service.ThesaurusWorkLanguageService;
import fr.cnrs.opentheso.shared.time.Dates;
import fr.cnrs.opentheso.toolbox.model.DefinitionTranslationProgress;
import fr.cnrs.opentheso.toolbox.model.DefinitionTranslationProgress.Month;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxStatisticsQueryRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Progression, mois par mois, de la traduction des définitions d'un thésaurus. */
@Service
@RequiredArgsConstructor
public class DefinitionTranslationService {

    /** Période affichée quand aucune date de début n'est choisie. */
    static final int DEFAULT_MONTHS = 24;
    private static final LocalDate FIRST_DAY = LocalDate.of(1970, 1, 1);

    private final ToolboxStatisticsQueryRepository toolboxStatisticsQueryRepository;
    private final ThesaurusWorkLanguageService thesaurusWorkLanguageService;

    /**
     * @param source langue de départ ; par défaut la langue source du thésaurus
     * @param target langue de traduction, obligatoire et différente de la langue de départ
     * @param from   premier jour compris ; par défaut {@value #DEFAULT_MONTHS} mois, mois de fin compris
     * @param to     dernier jour compris ; par défaut, et au plus tard, aujourd'hui
     */
    @Transactional(readOnly = true)
    public DefinitionTranslationProgress load(
            String thesaurusId,
            String source,
            String target,
            LocalDate from,
            LocalDate to
    ) {
        String targetLang = lang(target);
        if (targetLang.isEmpty()) {
            throw new IllegalArgumentException("target language is required");
        }
        String sourceLang = lang(source);
        if (sourceLang.isEmpty()) {
            sourceLang = lang(thesaurusWorkLanguageService.resolveForThesaurus(thesaurusId));
        }
        if (sourceLang.equals(targetLang)) {
            throw new IllegalArgumentException("source and target languages must differ");
        }

        LocalDate today = Dates.nowDate();
        LocalDate end = to == null || to.isAfter(today) ? today : to;
        LocalDate start = from == null ? YearMonth.from(end).minusMonths(DEFAULT_MONTHS - 1L).atDay(1) : from;
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("start date is after end date");
        }
        if (start.isBefore(FIRST_DAY)) {
            start = FIRST_DAY;
        }

        Map<String, Integer> addedByMonth = toolboxStatisticsQueryRepository.countTranslatedDefinitionsByMonth(
                thesaurusId, sourceLang, targetLang, start, end);
        List<Month> months = new ArrayList<>();
        int added = 0;
        YearMonth last = YearMonth.from(end);
        for (YearMonth month = YearMonth.from(start); !month.isAfter(last); month = month.plusMonths(1)) {
            int count = addedByMonth.getOrDefault(month.toString(), 0);
            months.add(new Month(month.toString(), count));
            added += count;
        }
        return new DefinitionTranslationProgress(
                sourceLang,
                targetLang,
                start,
                end,
                toolboxStatisticsQueryRepository.countDefinedConcepts(thesaurusId, sourceLang, end),
                addedByMonth.getOrDefault(ToolboxStatisticsQueryRepository.BEFORE_PERIOD, 0),
                added,
                List.copyOf(months)
        );
    }

    private static String lang(String code) {
        return StringUtils.trimToEmpty(code).toLowerCase(Locale.ROOT);
    }
}
