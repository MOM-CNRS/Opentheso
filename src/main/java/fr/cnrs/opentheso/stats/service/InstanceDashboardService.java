package fr.cnrs.opentheso.stats.service;

import fr.cnrs.opentheso.admin.model.AdminThesaurus;
import fr.cnrs.opentheso.admin.service.AdminCatalogService;
import fr.cnrs.opentheso.stats.model.InstanceDashboardFilters;
import fr.cnrs.opentheso.stats.model.InstanceDashboardKpis;
import fr.cnrs.opentheso.stats.model.InstanceDashboardOverview;
import fr.cnrs.opentheso.stats.model.SearchStats;
import fr.cnrs.opentheso.stats.model.SearchTermStat;
import fr.cnrs.opentheso.stats.model.SynonymSearchStat;
import fr.cnrs.opentheso.stats.model.ThesaurusTraffic;
import fr.cnrs.opentheso.stats.model.TopConcept;
import fr.cnrs.opentheso.stats.model.StatRange;
import fr.cnrs.opentheso.stats.model.ThesaurusOption;
import fr.cnrs.opentheso.stats.model.TrafficPoint;
import fr.cnrs.opentheso.stats.persistence.StatUsageQueryRepository;
import fr.cnrs.opentheso.stats.persistence.StatUsageQueryRepository.UsageKpis;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InstanceDashboardService {

    private static final Logger log = LoggerFactory.getLogger(InstanceDashboardService.class);

    static final int TOP_CONCEPTS = 12;
    static final int TOP_SEARCHES = 8;
    static final int TOP_API = 8;

    private final StatUsageQueryRepository usageQueryRepository;
    private final AdminCatalogService adminCatalogService;

    @Transactional(readOnly = true)
    public InstanceDashboardFilters filters() {
        List<ThesaurusOption> thesauri = adminCatalogService.listAllThesauri(true, "fr").stream()
                .map(this::toOption)
                .sorted(Comparator.comparing(ThesaurusOption::label, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(ThesaurusOption::id, String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new InstanceDashboardFilters(thesauri);
    }

    @Transactional(readOnly = true)
    public InstanceDashboardOverview overview(StatRange period, String thesaurusId) {
        return buildOverview(period, StringUtils.trimToNull(thesaurusId), true);
    }

    /**
     * Audience d'un seul thésaurus, pour sa page de statistiques : mêmes calculs que
     * {@link #overview}, sans les données propres à l'instance (appels API, nombre de
     * thésaurus actifs, répartition par thésaurus), qui ne sont pas filtrables par thésaurus.
     */
    @Transactional(readOnly = true)
    public InstanceDashboardOverview thesaurusOverview(StatRange period, String thesaurusId) {
        String th = StringUtils.trimToNull(thesaurusId);
        if (th == null) {
            throw new IllegalArgumentException("thesaurusId is required");
        }
        return buildOverview(period, th, false);
    }

    private InstanceDashboardOverview buildOverview(StatRange period, String th, boolean instanceScope) {
        LocalDate from = period.from();
        LocalDate to = period.to();
        LocalDateTime fromTs = from.atStartOfDay();
        LocalDateTime toTs = to.plusDays(1).atStartOfDay();
        try {
            UsageKpis raw = usageQueryRepository.loadKpis(from, to, th);
            if (raw == null) {
                return emptyOverview(period, from, to, th);
            }
            InstanceDashboardKpis kpis = instanceScope
                    ? new InstanceDashboardKpis(raw.views(), raw.searches(), raw.apiCalls(), raw.activeThesauri())
                    : new InstanceDashboardKpis(raw.views(), raw.searches(), 0, 0);
            boolean noActivity = kpis.views() == 0 && kpis.searches() == 0 && kpis.apiCalls() == 0;
            Titles titles = new Titles(usageQueryRepository.loadThesaurusTitles());
            return new InstanceDashboardOverview(
                    period.days(),
                    from,
                    to,
                    th,
                    kpis,
                    fillMissingDays(from, to, usageQueryRepository.loadTraffic(from, to, th)),
                    th == null
                            ? usageQueryRepository.loadByThesaurus(from, to).stream()
                                    .map(r -> new ThesaurusTraffic(r.thesaurusId(),
                                            titles.of(r.thesaurusId(), r.label()), r.views()))
                                    .toList()
                            : List.of(),
                    usageQueryRepository.loadByLanguage(fromTs, toTs, th),
                    usageQueryRepository.loadTopConcepts(from, to, th, TOP_CONCEPTS).stream()
                            .map(c -> new TopConcept(c.conceptId(), c.label(), c.thesaurusId(),
                                    titles.of(c.thesaurusId(), c.thesaurusLabel()), c.views(), c.languages()))
                            .toList(),
                    instanceScope ? usageQueryRepository.loadApiUsage(fromTs, toTs, TOP_API) : List.of(),
                    new SearchStats(
                            titles.terms(usageQueryRepository.loadFailedSearches(fromTs, toTs, th, TOP_SEARCHES)),
                            usageQueryRepository.loadSynonymSearches(fromTs, toTs, th, TOP_SEARCHES).stream()
                                    .map(s -> new SynonymSearchStat(s.searchedTerm(), s.selectedTerm(), s.thesaurusId(),
                                            titles.of(s.thesaurusId(), s.thesaurusLabel()), s.occurrences()))
                                    .toList(),
                            titles.terms(usageQueryRepository.loadGlobalSearches(fromTs, toTs, th, TOP_SEARCHES))
                    ),
                    noActivity
            );
        } catch (DataAccessException e) {
            log.warn("Dashboard d'instance indisponible : {}", e.getMessage());
            return emptyOverview(period, from, to, th);
        }
    }

    /**
     * Noms des thésaurus dans leur langue source, à la place de ceux du journal ; l'ancien nom
     * reste pour un thésaurus supprimé depuis.
     */
    private record Titles(Map<String, String> byId) {
        String of(String thesaurusId, String logged) {
            String title = thesaurusId == null ? null : byId.get(thesaurusId);
            return title != null ? title : logged;
        }

        List<SearchTermStat> terms(List<SearchTermStat> rows) {
            return rows.stream()
                    .map(r -> new SearchTermStat(r.term(), r.thesaurusId(),
                            of(r.thesaurusId(), r.thesaurusLabel()), r.occurrences()))
                    .toList();
        }
    }

    private static InstanceDashboardOverview emptyOverview(
            StatRange period, LocalDate from, LocalDate to, String thesaurusId
    ) {
        return new InstanceDashboardOverview(
                period.days(), from, to, thesaurusId,
                new InstanceDashboardKpis(0, 0, 0, 0),
                fillMissingDays(from, to, List.of()),
                List.of(), List.of(), List.of(), List.of(),
                SearchStats.empty(),
                true
        );
    }

    /**
     * Appels API de la période, un par ligne (date et heure, méthode, URL), du plus récent au plus
     * ancien. Les appels de plus d'un an ont été purgés ; l'adresse IP n'est pas conservée.
     */
    @Transactional(readOnly = true)
    public void writeApiCallsCsv(StatRange period, Writer out) throws IOException {
        out.write(BOM);
        out.write("date;methode;url\n");
        try {
            usageQueryRepository.forEachApiCall(
                    period.from().atStartOfDay(),
                    period.to().plusDays(1).atStartOfDay(),
                    (time, method, url) -> out.write(csvTime(time) + ";" + csv(method) + ";" + csv(url) + "\n"));
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    private static final String BOM = "\uFEFF";
    private static final DateTimeFormatter CSV_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static String csvTime(LocalDateTime time) {
        return time == null ? "" : CSV_TIME.format(time);
    }

    static String csv(String value) {
        if (value == null) {
            return "";
        }
        String v = value;
        // Une cellule qui commence par = + - @ serait lue comme une formule par un tableur.
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.indexOf(';') >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0) {
            return '"' + v.replace("\"", "\"\"") + '"';
        }
        return v;
    }

    static List<TrafficPoint> fillMissingDays(LocalDate from, LocalDate to, List<TrafficPoint> points) {
        Map<LocalDate, Long> byDate = points.stream()
                .collect(Collectors.toMap(TrafficPoint::date, TrafficPoint::views, Long::sum));
        List<TrafficPoint> filled = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            filled.add(new TrafficPoint(day, byDate.getOrDefault(day, 0L)));
        }
        return filled;
    }

    private ThesaurusOption toOption(AdminThesaurus thesaurus) {
        String label = StringUtils.isBlank(thesaurus.title()) ? thesaurus.id() : thesaurus.title();
        return new ThesaurusOption(
                thesaurus.id(),
                label,
                StringUtils.trimToEmpty(thesaurus.projectName()),
                thesaurus.privateThesaurus()
        );
    }
}
