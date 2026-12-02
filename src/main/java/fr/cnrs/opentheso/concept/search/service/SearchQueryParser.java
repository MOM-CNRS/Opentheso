package fr.cnrs.opentheso.concept.search.service;

import fr.cnrs.opentheso.concept.search.model.ConceptSearchMode;
import fr.cnrs.opentheso.concept.search.model.ParsedSearchQuery;
import fr.cnrs.opentheso.concept.search.model.SearchClause;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Codes de recherche combinables ({@code obsidienne note:assiette}), style Gmail.
 */
public final class SearchQueryParser {

    private static final Map<String, ConceptSearchMode> KEYS = new LinkedHashMap<>();
    private static final Pattern OPERATOR = Pattern.compile(
            "(?i)(?:^|\\s)(note|notes|def|definition|définition|id|ark|identifiant|notation|nota|pref|label|libelle|syn|alt|synonyme)"
                    + "\\s*:\\s*(?:\"([^\"]*)\"|«([^»]*)»|(\\S+))?"
    );

    static {
        KEYS.put("note", ConceptSearchMode.NOTE);
        KEYS.put("notes", ConceptSearchMode.NOTE);
        KEYS.put("def", ConceptSearchMode.NOTE);
        KEYS.put("definition", ConceptSearchMode.NOTE);
        KEYS.put("définition", ConceptSearchMode.NOTE);
        KEYS.put("id", ConceptSearchMode.IDENTIFIER);
        KEYS.put("ark", ConceptSearchMode.IDENTIFIER);
        KEYS.put("identifiant", ConceptSearchMode.IDENTIFIER);
        KEYS.put("notation", ConceptSearchMode.NOTATION);
        KEYS.put("nota", ConceptSearchMode.NOTATION);
        KEYS.put("pref", ConceptSearchMode.PREFERRED);
        KEYS.put("label", ConceptSearchMode.PREFERRED);
        KEYS.put("libelle", ConceptSearchMode.PREFERRED);
        KEYS.put("syn", ConceptSearchMode.SYNONYM);
        KEYS.put("alt", ConceptSearchMode.SYNONYM);
        KEYS.put("synonyme", ConceptSearchMode.SYNONYM);
    }

    private SearchQueryParser() {
    }

    public static ParsedSearchQuery parse(String raw) {
        String source = StringUtils.defaultString(raw);
        if (source.isBlank()) {
            return new ParsedSearchQuery("", List.of(), false);
        }
        Matcher matcher = OPERATOR.matcher(source);
        List<MatchResult> matches = new ArrayList<>();
        while (matcher.find()) {
            matches.add(matcher.toMatchResult());
        }
        List<SearchClause> operators = new ArrayList<>();
        StringBuilder rest = new StringBuilder();
        int cursor = 0;
        boolean found = !matches.isEmpty();
        for (int i = 0; i < matches.size(); i++) {
            MatchResult match = matches.get(i);
            if (match.start() < cursor) {
                continue;
            }
            rest.append(source, cursor, match.start());
            cursor = match.end();
            String key = match.group(1).toLowerCase(Locale.ROOT);
            ConceptSearchMode mode = KEYS.get(key);
            if (mode == null) {
                rest.append(match.group());
                continue;
            }
            String value = firstNonBlank(match.group(2), match.group(3), match.group(4));
            if (mode == ConceptSearchMode.NOTE && match.group(4) != null) {
                // def: porte sur tous les mots qui suivent, jusqu'au préfixe suivant (texte libre).
                int next = i + 1 < matches.size() ? matches.get(i + 1).start() : source.length();
                value = source.substring(match.start(4), next);
                cursor = next;
            }
            if (StringUtils.isNotBlank(value)) {
                operators.add(new SearchClause(mode, value.trim().replaceAll("\\s+", " "), canonicalKey(mode)));
            }
        }
        rest.append(source.substring(cursor));
        List<SearchClause> clauses = new ArrayList<>();
        String remainder = rest.toString().replaceAll("\\s+", " ").trim();
        if (StringUtils.isNotBlank(remainder)) {
            String quoted = unwrapQuotes(remainder);
            if (quoted != null) {
                clauses.add(new SearchClause(ConceptSearchMode.EXACT, quoted, ""));
            } else {
                clauses.add(new SearchClause(ConceptSearchMode.FULL_TEXT, remainder, ""));
            }
        }
        clauses.addAll(operators);
        return new ParsedSearchQuery(source.trim(), List.copyOf(clauses), found);
    }

    public static String canonicalKey(ConceptSearchMode mode) {
        return switch (mode) {
            case NOTE -> "def";
            case IDENTIFIER -> "id";
            case NOTATION -> "notation";
            case PREFERRED -> "pref";
            case SYNONYM -> "syn";
            default -> "";
        };
    }

    private static String unwrapQuotes(String text) {
        if (text == null || text.length() < 2) {
            return null;
        }
        char start = text.charAt(0);
        char end = text.charAt(text.length() - 1);
        boolean quoted = (start == '"' && end == '"')
                || (start == '«' && end == '»')
                || (start == '“' && end == '”');
        if (!quoted) {
            return null;
        }
        String inner = text.substring(1, text.length() - 1).trim();
        return inner.isEmpty() ? null : inner;
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (StringUtils.isNotBlank(value)) {
                return value;
            }
        }
        return "";
    }
}
