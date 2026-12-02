package fr.cnrs.opentheso.shared.geo;

import org.apache.commons.lang3.StringUtils;

import java.util.Locale;

/**
 * Façon de relier les points d'une partie GPS (colonne {@code gps.shape}).
 * <ul>
 *   <li>{@code point} : points indépendants, jamais reliés ;</li>
 *   <li>{@code line} : points reliés dans l'ordre (ligne ouverte) ;</li>
 *   <li>{@code polygon} : contour fermé (le dernier point reprend le premier).</li>
 * </ul>
 * {@code null} signifie « donnée historique » : la forme se déduit des points
 * (1 point = point, contour fermé de 4 points ou plus = polygone, sinon points).
 */
public final class GpsShape {

    public static final String POINT = "point";
    public static final String LINE = "line";
    public static final String POLYGON = "polygon";

    private GpsShape() {
    }

    /** Valeur reconnue en minuscules, ou {@code null} si vide ou inconnue. */
    public static String normalize(String raw) {
        String value = StringUtils.trimToEmpty(raw).toLowerCase(Locale.ROOT);
        return switch (value) {
            case POINT, "points", "multipoint" -> POINT;
            case LINE, "lines", "linestring", "multilinestring", "polyline" -> LINE;
            case POLYGON, "polygons", "multipolygon" -> POLYGON;
            default -> null;
        };
    }
}
