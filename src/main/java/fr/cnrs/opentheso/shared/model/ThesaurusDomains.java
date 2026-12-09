package fr.cnrs.opentheso.shared.model;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Domaines d'un thésaurus (métadonnée Dublin Core « subject », sans langue).
 * Un thésaurus peut en avoir plusieurs : une ligne {@code subject} par domaine dans {@code thesaurus_dcterms}.
 * Saisis et affichés en une seule chaîne séparée par des virgules (le point-virgule est aussi accepté).
 */
public final class ThesaurusDomains {

    public static final String SEPARATOR = ", ";

    private ThesaurusDomains() {
    }

    /** « Archéologie, Architecture ; Archéologie » → [Archéologie, Architecture] (ordre gardé, sans doublon ni casse). */
    public static List<String> split(String raw) {
        if (StringUtils.isBlank(raw)) {
            return List.of();
        }
        List<String> parts = new ArrayList<>();
        for (String part : raw.split("[,;]")) {
            parts.add(part);
        }
        return distinct(parts);
    }

    public static List<String> distinct(Collection<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        Map<String, String> unique = new LinkedHashMap<>();
        for (String value : values) {
            String clean = StringUtils.normalizeSpace(StringUtils.defaultString(value));
            if (!clean.isEmpty()) {
                unique.putIfAbsent(clean.toLowerCase(Locale.ROOT), clean);
            }
        }
        return List.copyOf(unique.values());
    }

    public static String join(Collection<String> domains) {
        return String.join(SEPARATOR, distinct(domains));
    }
}
