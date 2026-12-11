package fr.cnrs.opentheso.shared.model;

import fr.cnrs.opentheso.entites.ThesaurusDcTerm;
import fr.cnrs.opentheso.models.concept.DCMIResource;
import org.apache.commons.lang3.StringUtils;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Domaine d'un thésaurus : métadonnée Dublin Core « subject », une entrée par langue.
 * L'éditeur DCTerms permet d'en saisir plusieurs dans une langue : seule la première (la plus ancienne) compte.
 * Une entrée sans langue vaut pour la langue principale du thésaurus ; une adresse web n'est pas un domaine affichable.
 */
public final class ThesaurusDomains {

    private ThesaurusDomains() {
    }

    public static String clean(String value) {
        return StringUtils.normalizeSpace(StringUtils.defaultString(value));
    }

    public static String langKey(String lang) {
        return StringUtils.trimToEmpty(lang).toLowerCase(Locale.ROOT);
    }

    public static boolean isSubjectName(String name) {
        return DCMIResource.SUBJECT.equalsIgnoreCase(StringUtils.trim(name));
    }

    /** Vrai pour un sujet affichable comme domaine (pas une adresse web). */
    public static boolean isDomain(ThesaurusDcTerm term) {
        String value = clean(term.getValue()).toLowerCase(Locale.ROOT);
        return isSubjectName(term.getName()) && !value.isEmpty()
                && !value.startsWith("http://") && !value.startsWith("https://");
    }

    /** Langue d'une entrée ; sans langue, celle du thésaurus. */
    public static String langOf(ThesaurusDcTerm term, String sourceLang) {
        String lang = langKey(term.getLanguage());
        return lang.isEmpty() ? langKey(sourceLang) : lang;
    }

    /** Domaine retenu par langue (code en minuscules) : une entrée avec langue passe avant une entrée sans langue. */
    public static Map<String, String> byLanguage(Collection<ThesaurusDcTerm> terms, String sourceLang) {
        List<ThesaurusDcTerm> ordered = terms.stream()
                .filter(ThesaurusDomains::isDomain)
                .sorted(Comparator.comparing((ThesaurusDcTerm term) -> StringUtils.isBlank(term.getLanguage()))
                        .thenComparing(ThesaurusDcTerm::getId))
                .toList();
        Map<String, String> domains = new LinkedHashMap<>();
        for (ThesaurusDcTerm term : ordered) {
            domains.putIfAbsent(langOf(term, sourceLang), clean(term.getValue()));
        }
        return domains;
    }

    /** « en=History », une langue par ligne : forme échangée avec la page. */
    public static String encode(Map<String, String> domains) {
        StringBuilder encoded = new StringBuilder();
        domains.forEach((code, value) -> {
            if (StringUtils.isNoneBlank(code, value)) {
                encoded.append(encoded.isEmpty() ? "" : "\n").append(code).append('=').append(clean(value));
            }
        });
        return encoded.toString();
    }

    public static Map<String, String> decode(String encoded) {
        Map<String, String> domains = new LinkedHashMap<>();
        for (String line : StringUtils.defaultString(encoded).split("\\R")) {
            int split = line.indexOf('=');
            if (split > 0 && StringUtils.isNotBlank(line.substring(split + 1))) {
                domains.put(langKey(line.substring(0, split)), clean(line.substring(split + 1)));
            }
        }
        return domains;
    }
}
