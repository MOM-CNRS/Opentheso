package fr.cnrs.opentheso.stats.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Période d'un tableau de bord : une période prédéfinie ({@link DashboardPeriod}) ou des dates
 * choisies (du … au …, bornes incluses).
 */
public record StatRange(LocalDate from, LocalDate to, int days) {

    /** Écart maximal accepté entre les deux dates choisies. */
    public static final int MAX_DAYS = 3 * 366;

    public static StatRange of(DashboardPeriod period) {
        return new StatRange(period.fromDate(), period.toDate(), period.days());
    }

    /**
     * Dates choisies si les deux sont données, sinon la période prédéfinie {@code days}.
     *
     * @throws IllegalArgumentException si une seule date est donnée, si elles sont inversées
     *                                  ou trop éloignées
     */
    public static StatRange of(Integer days, LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return of(DashboardPeriod.fromDays(days));
        }
        if (from == null || to == null) {
            throw new IllegalArgumentException("from and to go together");
        }
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("from is after to");
        }
        long span = ChronoUnit.DAYS.between(from, to);
        if (span > MAX_DAYS) {
            throw new IllegalArgumentException("period too long");
        }
        return new StatRange(from, to, (int) span);
    }
}
