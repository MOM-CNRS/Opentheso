package fr.cnrs.opentheso.shared.support;

import fr.cnrs.opentheso.entites.Gps;

import java.util.ArrayList;
import java.util.List;

public final class GpsTextParser {

    private GpsTextParser() {
    }

    /**
     * Groupes {@code (lat lng, lat lng)}. Un groupe précédé d'une forme ({@code points}, {@code line},
     * {@code polygon}) devient une partie à part entière, avec cette forme ; sans forme, tous les points vont
     * dans la partie 0 sans forme (donnée historique).
     */
    public static List<Gps> parseGroupedCoordinates(String gpsValue, String thesaurusId, String conceptId) {
        List<Gps> gpsList = new ArrayList<>();
        if (gpsValue == null || gpsValue.isBlank()) {
            return gpsList;
        }
        int from = 0;
        int nextPart = 0;
        while (from < gpsValue.length()) {
            int close = nextGroupEnd(gpsValue, from);
            if (close < 0) {
                break;
            }
            int open = gpsValue.indexOf('(', from);
            String shape = shapeBefore(gpsValue.substring(from, open));
            int part = shape == null ? 0 : nextPart++;
            int start = gpsList.size();
            addCoordinatePairs(gpsValue.substring(open + 1, close), thesaurusId, conceptId, gpsList);
            for (int i = start; i < gpsList.size(); i++) {
                gpsList.get(i).setPart(part);
                gpsList.get(i).setShape(shape);
            }
            from = close + 1;
        }
        return gpsList;
    }

    /** Mot collé avant la parenthèse ({@code line(}) : la forme du groupe, ou null. */
    private static String shapeBefore(String text) {
        String trimmed = text.trim();
        int start = trimmed.length();
        while (start > 0 && Character.isLetter(trimmed.charAt(start - 1))) {
            start--;
        }
        String word = trimmed.substring(start).toLowerCase(java.util.Locale.ROOT);
        return switch (word) {
            case "points", "point", "line", "polygon" -> fr.cnrs.opentheso.shared.geo.GpsShape.normalize(word);
            default -> null;
        };
    }

    /** @return closing ')' index of the next "(...)" group, or -1 when none remains */
    private static int nextGroupEnd(String gpsValue, int from) {
        int open = gpsValue.indexOf('(', from);
        if (open < 0) {
            return -1;
        }
        return gpsValue.indexOf(')', open + 1);
    }

    private static void addCoordinatePairs(
            String group,
            String thesaurusId,
            String conceptId,
            List<Gps> gpsList
    ) {
        List<String> tokens = splitOnWhitespace(group);
        int i = 0;
        while (i + 1 < tokens.size()) {
            Double latitude = parseDecimal(tokens.get(i));
            Double longitude = parseDecimal(tokens.get(i + 1));
            if (latitude == null || longitude == null) {
                i++;
                continue;
            }
            Gps gps = new Gps();
            gps.setIdTheso(thesaurusId);
            gps.setIdConcept(conceptId);
            gps.setPosition(gpsList.size() + 1);
            gps.setLatitude(latitude);
            gps.setLongitude(longitude);
            gpsList.add(gps);
            i += 2;
        }
    }

    private static List<String> splitOnWhitespace(String value) {
        List<String> tokens = new ArrayList<>();
        int start = -1;
        boolean decimalInToken = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (isPairBreak(c, decimalInToken, i, value)) {
                if (start >= 0) {
                    tokens.add(value.substring(start, i));
                    start = -1;
                    decimalInToken = false;
                }
            } else {
                if (start < 0) {
                    start = i;
                }
                if (c == '.' || c == ',') {
                    decimalInToken = true;
                }
            }
        }
        if (start >= 0) {
            tokens.add(value.substring(start));
        }
        return tokens;
    }

    /**
     * Comma + space is the pair delimiter used by the fiche ({@code 48.85 2.35, 48.9 2.4}).
     * A comma inside a number without a prior decimal is a European decimal ({@code 45,1}).
     */
    private static boolean isPairBreak(char c, boolean decimalInToken, int index, String value) {
        if (Character.isWhitespace(c)) {
            return true;
        }
        if (c != ',') {
            return false;
        }
        if (decimalInToken) {
            return true;
        }
        return index + 1 < value.length() && Character.isWhitespace(value.charAt(index + 1));
    }

    private static Double parseDecimal(String token) {
        if (token == null || token.isEmpty() || !isPlainDecimal(token)) {
            return null;
        }
        return Double.parseDouble(token.replace(',', '.'));
    }

    private static boolean isPlainDecimal(String token) {
        int i = 0;
        if (token.charAt(0) == '-') {
            i = 1;
        }
        boolean digitBefore = false;
        boolean digitAfter = false;
        boolean separator = false;
        for (; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c >= '0' && c <= '9') {
                if (separator) {
                    digitAfter = true;
                } else {
                    digitBefore = true;
                }
            } else if ((c == '.' || c == ',') && !separator) {
                separator = true;
            } else {
                return false;
            }
        }
        return digitBefore && (!separator || digitAfter);
    }
}
