package fr.cnrs.opentheso.shared.time;

import fr.cnrs.opentheso.shared.ui.I18n;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class RelativeTimeFormat {


    private RelativeTimeFormat() {
    }

    public static String exact(Instant instant) {
        if (instant == null) {
            return "";
        }
        return DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag(I18n.currentLanguage()))
                .format(instant.atZone(ZoneId.systemDefault()));
    }

    public static String relative(Instant instant) {
        return relative(instant, Dates.nowInstant());
    }

    public static String relative(Instant instant, Instant now) {
        if (instant == null) {
            return "";
        }
        Instant reference = now == null ? Dates.nowInstant() : now;
        Duration duration = Duration.between(instant, reference);
        if (duration.isNegative()) {
            duration = Duration.ZERO;
        }
        long minutes = duration.toMinutes();
        if (minutes < 1) {
            return I18n.tr("java.time.justNow");
        }
        if (minutes < 60) {
            return I18n.tr("java.time.agoMinutes", minutes);
        }
        long hours = duration.toHours();
        if (hours < 24) {
            return I18n.tr("java.time.agoHours", hours);
        }
        long days = duration.toDays();
        if (days < 7) {
            return I18n.tr("java.time.agoDays", days);
        }
        return exact(instant);
    }

    public static String lastRun(Instant instant) {
        return lastRun(instant, Dates.nowInstant());
    }

    public static String lastRun(Instant instant, Instant now) {
        return instant == null ? I18n.tr("java.time.never") : relative(instant, now);
    }
}
