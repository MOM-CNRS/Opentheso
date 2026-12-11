package fr.cnrs.opentheso.toolbox.model;

import java.util.List;
import java.io.Serializable;

public record StatisticsOverview(
        StatisticsKpis kpis,
        List<StatisticsLanguageCoverage> languages,
        List<StatisticsCollectionCoverage> collections,
        StatisticsCollectionCoverage withoutCollection,
        StatisticsCandidateLife candidates,
        List<StatisticsCandidateMonth> months
) implements Serializable {
}
