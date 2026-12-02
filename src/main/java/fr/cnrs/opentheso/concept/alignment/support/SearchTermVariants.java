package fr.cnrs.opentheso.concept.alignment.support;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Variantes de recherche proposées pour un libellé local (sources externes indexées au singulier,
 * sans qualificatif) : {@code marbres → marbre}, {@code chevaux → cheval}, {@code vases grecs → vase grec},
 * {@code Mercure (dieu) → Mercure}.
 */
public final class SearchTermVariants {

    private static final int MAX = 4;

    private SearchTermVariants() {
    }

    public static List<String> of(String label, String lang) {
        String base = StringUtils.normalizeSpace(StringUtils.defaultString(label));
        if (base.isEmpty()) {
            return List.of();
        }
        Set<String> out = new LinkedHashSet<>();
        String noQualifier = StringUtils.normalizeSpace(base.replaceAll("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]\\s*", " "));
        boolean french = StringUtils.startsWithIgnoreCase(StringUtils.defaultString(lang), "fr");
        if (!noQualifier.isEmpty()) {
            out.add(noQualifier);
            out.add(singular(noQualifier, french));
        }
        out.removeIf(v -> v.isBlank() || v.equalsIgnoreCase(base));
        List<String> result = new ArrayList<>(out);
        return result.size() > MAX ? result.subList(0, MAX) : result;
    }

    private static String singular(String phrase, boolean french) {
        String[] words = phrase.split(" ");
        for (int i = 0; i < words.length; i++) {
            words[i] = singularWord(words[i], french);
        }
        return String.join(" ", words);
    }

    static String singularWord(String word, boolean french) {
        String lower = word.toLowerCase(Locale.ROOT);
        if (word.length() < 4 || !Character.isLetter(word.charAt(word.length() - 1))) {
            return word;
        }
        if (lower.endsWith("eaux") || lower.endsWith("eux") || lower.endsWith("oux")) {
            return word.substring(0, word.length() - 1);
        }
        if (french && lower.endsWith("aux") && word.length() > 4) {
            return word.substring(0, word.length() - 3) + (Character.isUpperCase(word.charAt(word.length() - 1)) ? "AL" : "al");
        }
        if (lower.endsWith("s") && !lower.endsWith("ss") && !lower.endsWith("us") && !lower.endsWith("is")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }
}
