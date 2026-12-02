package fr.cnrs.opentheso.shared.geo;

import fr.cnrs.opentheso.models.skosapi.SKOSGPSCoordinates;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Coordonnées GPS au format WKT (GeoSPARQL {@code wktLiteral}).
 * <p>
 * Sans référence explicite, un {@code wktLiteral} est en CRS84 : <b>longitude puis latitude</b>,
 * comme Wikidata (P625) et GeoJSON. L'export écrit donc {@code Point(lon lat)}.
 * <p>
 * À l'import : un littéral préfixé {@code <http://www.opengis.net/def/crs/EPSG/0/4326>} est lu latitude
 * puis longitude (ordre de cette référence). Sans préfixe, l'ordre standard est appliqué, sauf si une
 * valeur en seconde position dépasse 90 : ce ne peut alors pas être une latitude, le littéral vient d'un
 * ancien export OpenTheso (qui écrivait latitude puis longitude) et il est lu dans cet ordre.
 * <p>
 * Géométries multiples : chaque point porte sa partie ({@code part}) et la forme de cette partie
 * ({@code shape} : point, line, polygon). Points, lignes et polygones donnent MultiPoint, MultiLineString ou
 * MultiPolygon ; un mélange donne une GeometryCollection.
 */
public final class WktGps {

    private static final Pattern CRS = Pattern.compile("^\\s*<([^>]*)>\\s*");

    private WktGps() {
    }

    // ------------------------------------------------------------------ écriture

    public static String toWkt(List<SKOSGPSCoordinates> coordinates) {
        List<SKOSGPSCoordinates> points = coordinates == null ? List.of() : coordinates.stream()
                .filter(c -> c != null && StringUtils.isNotBlank(c.getLat()) && StringUtils.isNotBlank(c.getLon()))
                .toList();
        if (points.isEmpty()) {
            return null;
        }
        List<Part> parts = groupParts(points);
        String common = parts.get(0).shape;
        boolean sameShape = parts.stream().allMatch(p -> p.shape.equals(common));
        if (!sameShape) {
            return "GeometryCollection(" + String.join(", ", parts.stream().map(WktGps::single).toList()) + ")";
        }
        switch (common) {
            case GpsShape.LINE:
                if (parts.size() == 1) {
                    return single(parts.get(0));
                }
                return "MultiLineString(" + String.join(", ", parts.stream().map(p -> "(" + coords(p.points) + ")").toList()) + ")";
            case GpsShape.POLYGON:
                if (parts.size() == 1) {
                    return single(parts.get(0));
                }
                return "MultiPolygon(" + String.join(", ", parts.stream().map(p -> "((" + coords(p.points) + "))").toList()) + ")";
            default:
                List<SKOSGPSCoordinates> all = parts.stream().flatMap(p -> p.points.stream()).toList();
                return pointsWkt(all);
        }
    }

    private static String single(Part part) {
        return switch (part.shape) {
            case GpsShape.LINE -> "LineString(" + coords(part.points) + ")";
            case GpsShape.POLYGON -> "Polygon((" + coords(part.points) + "))";
            default -> pointsWkt(part.points);
        };
    }

    private static String pointsWkt(List<SKOSGPSCoordinates> points) {
        if (points.size() == 1) {
            return "Point(" + pair(points.get(0)) + ")";
        }
        return "MultiPoint(" + String.join(", ", points.stream().map(p -> "(" + pair(p) + ")").toList()) + ")";
    }

    /** Regroupe par partie et fixe la forme de chacune (déduite pour une donnée historique, corrigée si impossible). */
    private static List<Part> groupParts(List<SKOSGPSCoordinates> points) {
        Map<Integer, Part> byPart = new LinkedHashMap<>();
        for (SKOSGPSCoordinates c : points) {
            Part part = byPart.computeIfAbsent(c.getPart(), k -> new Part());
            part.points.add(c);
            if (part.shape == null) {
                part.shape = GpsShape.normalize(c.getShape());
            }
        }
        List<Part> parts = new ArrayList<>(byPart.values());
        for (Part part : parts) {
            if (part.shape == null) {
                part.shape = isClosedRing(part.points) ? GpsShape.POLYGON : GpsShape.POINT;
            }
            if (GpsShape.POLYGON.equals(part.shape)) {
                if (!isClosedRing(part.points) && part.points.size() >= 3) {
                    part.points.add(part.points.get(0));
                }
                if (part.points.size() < 4) {
                    part.shape = part.points.size() >= 2 ? GpsShape.LINE : GpsShape.POINT;
                }
            }
            if (GpsShape.LINE.equals(part.shape) && part.points.size() < 2) {
                part.shape = GpsShape.POINT;
            }
        }
        return parts;
    }

    private static final class Part {
        private final List<SKOSGPSCoordinates> points = new ArrayList<>();
        private String shape;
    }

    private static String coords(List<SKOSGPSCoordinates> points) {
        return String.join(", ", points.stream().map(WktGps::pair).toList());
    }

    private static String pair(SKOSGPSCoordinates c) {
        return c.getLon().trim() + " " + c.getLat().trim();
    }

    private static boolean isClosedRing(List<SKOSGPSCoordinates> points) {
        if (points.size() < 4) {
            return false;
        }
        SKOSGPSCoordinates first = points.get(0);
        SKOSGPSCoordinates last = points.get(points.size() - 1);
        return first.getLat().trim().equals(last.getLat().trim()) && first.getLon().trim().equals(last.getLon().trim());
    }

    // ------------------------------------------------------------------ lecture

    /**
     * Lit un {@code wktLiteral} ; renvoie une liste vide si le littéral n'est pas reconnu.
     * Chaque point reçoit sa partie et la forme de sa partie. Seul le contour extérieur des polygones est gardé.
     */
    public static List<SKOSGPSCoordinates> parse(String literal) {
        if (StringUtils.isBlank(literal)) {
            return List.of();
        }
        String text = literal.trim();
        Boolean latFirst = null;
        Matcher crs = CRS.matcher(text);
        if (crs.find()) {
            latFirst = crs.group(1).toUpperCase(Locale.ROOT).endsWith("EPSG/0/4326");
            text = text.substring(crs.end());
        }
        List<RawPart> parts = new ArrayList<>();
        try {
            Reader reader = new Reader(text);
            reader.geometry(parts);
            if (!reader.atEnd()) {
                return List.of();
            }
        } catch (IllegalArgumentException e) {
            return List.of();
        }
        if (latFirst == null) {
            latFirst = parts.stream().flatMap(p -> p.pairs.stream())
                    .anyMatch(p -> Math.abs(Double.parseDouble(p[1])) > 90);
        }
        List<SKOSGPSCoordinates> points = new ArrayList<>();
        int index = 0;
        for (RawPart part : parts) {
            if (part.pairs.isEmpty()) {
                continue;
            }
            for (String[] p : part.pairs) {
                points.add(latFirst
                        ? new SKOSGPSCoordinates(p[0], p[1], index, part.shape)
                        : new SKOSGPSCoordinates(p[1], p[0], index, part.shape));
            }
            index++;
        }
        return points;
    }

    private static final class RawPart {
        private final String shape;
        private final List<String[]> pairs = new ArrayList<>();

        private RawPart(String shape) {
            this.shape = shape;
        }
    }

    /** Analyse descendante d'une géométrie WKT (coordonnées gardées telles qu'écrites). */
    private static final class Reader {
        private final String s;
        private int i;

        private Reader(String s) {
            this.s = s;
        }

        boolean atEnd() {
            skip();
            return i >= s.length();
        }

        void geometry(List<RawPart> out) {
            String type = word().toUpperCase(Locale.ROOT);
            skip();
            int save = i;
            String dim = peekWord().toUpperCase(Locale.ROOT);
            if (dim.equals("Z") || dim.equals("M") || dim.equals("ZM")) {
                word();
            } else {
                i = save;
            }
            if (peekWord().equalsIgnoreCase("EMPTY")) {
                word();
                return;
            }
            switch (type) {
                case "POINT" -> {
                    RawPart part = new RawPart(GpsShape.POINT);
                    expect('(');
                    part.pairs.add(coord());
                    expect(')');
                    out.add(part);
                }
                case "MULTIPOINT" -> {
                    RawPart part = new RawPart(GpsShape.POINT);
                    expect('(');
                    do {
                        if (peek('(')) {
                            // (x y) ; l'ancien export écrivait aussi ((x y, x y))
                            expect('(');
                            do {
                                part.pairs.add(coord());
                            } while (accept(','));
                            expect(')');
                        } else {
                            part.pairs.add(coord());
                        }
                    } while (accept(','));
                    expect(')');
                    out.add(part);
                }
                case "LINESTRING" -> out.add(coordList(GpsShape.LINE));
                case "MULTILINESTRING" -> {
                    expect('(');
                    do {
                        out.add(coordList(GpsShape.LINE));
                    } while (accept(','));
                    expect(')');
                }
                case "POLYGON" -> out.add(polygon());
                case "MULTIPOLYGON" -> {
                    expect('(');
                    do {
                        out.add(polygon());
                    } while (accept(','));
                    expect(')');
                }
                case "GEOMETRYCOLLECTION" -> {
                    expect('(');
                    do {
                        geometry(out);
                    } while (accept(','));
                    expect(')');
                }
                default -> throw new IllegalArgumentException("type WKT inconnu : " + type);
            }
        }

        /** ( (contour extérieur), (trou), … ) : seul le contour extérieur est gardé. */
        private RawPart polygon() {
            expect('(');
            RawPart outer = coordList(GpsShape.POLYGON);
            while (accept(',')) {
                coordList(GpsShape.POLYGON);
            }
            expect(')');
            return outer;
        }

        private RawPart coordList(String shape) {
            RawPart part = new RawPart(shape);
            expect('(');
            do {
                part.pairs.add(coord());
            } while (accept(','));
            expect(')');
            return part;
        }

        private String[] coord() {
            String x = number();
            String y = number();
            while (true) {
                skip();
                if (i < s.length() && isNumberStart(s.charAt(i))) {
                    number(); // Z ou M ignorés
                } else {
                    break;
                }
            }
            return new String[]{x, y};
        }

        private String number() {
            skip();
            int start = i;
            while (i < s.length() && "+-.0123456789eE".indexOf(s.charAt(i)) >= 0) {
                i++;
            }
            String value = s.substring(start, i);
            try {
                Double.parseDouble(value);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("nombre attendu");
            }
            return value;
        }

        private static boolean isNumberStart(char c) {
            return c == '-' || c == '+' || c == '.' || Character.isDigit(c);
        }

        private String word() {
            skip();
            int start = i;
            while (i < s.length() && Character.isLetter(s.charAt(i))) {
                i++;
            }
            if (start == i) {
                throw new IllegalArgumentException("mot attendu");
            }
            return s.substring(start, i);
        }

        private String peekWord() {
            int save = i;
            skip();
            int start = i;
            while (i < s.length() && Character.isLetter(s.charAt(i))) {
                i++;
            }
            String value = s.substring(start, i);
            i = save;
            return value;
        }

        private boolean peek(char c) {
            skip();
            return i < s.length() && s.charAt(i) == c;
        }

        private boolean accept(char c) {
            if (peek(c)) {
                i++;
                return true;
            }
            return false;
        }

        private void expect(char c) {
            if (!accept(c)) {
                throw new IllegalArgumentException("« " + c + " » attendu");
            }
        }

        private void skip() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
                i++;
            }
        }
    }
}
