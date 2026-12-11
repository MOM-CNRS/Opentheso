package fr.cnrs.opentheso.concept.search.service;

import fr.cnrs.opentheso.concept.model.ThesaurusPickerRow;
import fr.cnrs.opentheso.concept.search.model.InstanceSearchGroup;
import fr.cnrs.opentheso.concept.search.model.InstanceSearchResponse;
import fr.cnrs.opentheso.concept.search.model.ThesaurusBarSearchResponse;
import fr.cnrs.opentheso.concept.service.ConsultationCatalogService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recherche de concepts dans tous les thésaurus publics de l'instance (page d'accueil).
 * <p>
 * Les thésaurus privés ne sont jamais interrogés, même pour une personne connectée : la page d'accueil
 * cherche dans ce que tout le monde peut consulter.
 * <p>
 * Le préfixe {@code domaine:} (ou {@code domain:}) ne cherche pas dans les concepts : il limite la recherche aux
 * thésaurus dont le domaine contient ce texte, sans tenir compte des majuscules ni des accents
 * ({@code domaine:archéo} garde « Archéologie » et « Archéo1 »). Un domaine de plusieurs mots s'écrit entre
 * guillemets, ou sans guillemets : les mots qui suivent sont pris tant qu'un domaine existant les contient
 * ({@code amphore domaine:science de l'Antiquité} garde « amphore » comme texte cherché). Le préfixe {@code projet:} (ou {@code project:}) fait de même
 * avec les projets auxquels le thésaurus est rattaché. Les deux filtres se cumulent.
 */
@Service
@RequiredArgsConstructor
public class InstanceConceptSearchService {

    public static final int MIN_QUERY = 2;
    public static final int MAX_QUERY = 200;
    static final int MIN_DEFINITION_WORD = 3;
    public static final int DEFAULT_PER_THESAURUS = 5;
    public static final int MAX_PER_THESAURUS = 20;

    private static final Pattern FILTER_TOKEN = Pattern.compile("(?i)^(domaine|domain|projet|project):(.*)$");
    private static final Pattern ANY_PREFIX = Pattern.compile("^\\p{L}+:.*");

    private final ConsultationCatalogService consultationCatalogService;
    private final ThesaurusBarSearchService thesaurusBarSearchService;
    private final InstanceSearchPrefilter instanceSearchPrefilter;

    public List<ThesaurusPickerRow> publicThesauri(String uiLang) {
        return consultationCatalogService.listPickerThesauri(null, false, uiLang).stream()
                .filter(row -> !row.privateThesaurus())
                .toList();
    }

    public InstanceSearchResponse search(String query, String lang, String uiLang, int perThesaurus) {
        return search(query, lang, uiLang, perThesaurus, false);
    }

    /**
     * @param withDefinitions cherche aussi dans les définitions, après les libellés, quand le texte ne porte aucun
     *                        code et qu'un de ses mots a au moins {@link #MIN_DEFINITION_WORD} lettres
     */
    public InstanceSearchResponse search(String query, String lang, String uiLang, int perThesaurus,
                                         boolean withDefinitions) {
        List<ThesaurusPickerRow> publics = publicThesauri(uiLang);
        ThesaurusFilter filter = extractFilters(query,
                publics.stream().map(ThesaurusPickerRow::searchDomains).toList(),
                publics.stream().map(ThesaurusPickerRow::projects).toList());
        List<ThesaurusPickerRow> thesauri = publics.stream()
                .filter(row -> contains(row.searchDomains(), filter.domain()))
                .filter(row -> contains(row.projects(), filter.project()))
                .toList();
        String trimmed = filter.query();
        if (trimmed.length() < MIN_QUERY || trimmed.length() > MAX_QUERY) {
            return InstanceSearchResponse.empty(trimmed, filter.domain(), filter.project(), thesauri.size());
        }
        int size = perThesaurus > 0 ? Math.min(perThesaurus, MAX_PER_THESAURUS) : DEFAULT_PER_THESAURUS;
        // Seuls les thésaurus où la recherche peut trouver quelque chose sont interrogés un par un
        List<String> ids = thesauri.stream().map(ThesaurusPickerRow::id).toList();
        Set<String> candidates = instanceSearchPrefilter.candidates(trimmed, ids);
        boolean definitions = withDefinitions && searchableInDefinitions(trimmed);
        Set<String> definitionCandidates = definitions
                ? instanceSearchPrefilter.definitionCandidates(trimmed, ids) : Set.of();
        List<InstanceSearchGroup> groups = new ArrayList<>();
        int total = 0;
        for (ThesaurusPickerRow thesaurus : thesauri) {
            boolean inLabels = candidates == null || candidates.contains(thesaurus.id());
            boolean inDefinitions = definitions
                    && (definitionCandidates == null || definitionCandidates.contains(thesaurus.id()));
            if (!inLabels && !inDefinitions) {
                continue;
            }
            String searchLang = langFor(thesaurus, lang);
            ThesaurusBarSearchResponse response = inDefinitions
                    ? thesaurusBarSearchService.previewWithDefinitions(thesaurus.id(), searchLang, trimmed, size, inLabels)
                    : thesaurusBarSearchService.preview(thesaurus.id(), searchLang, trimmed, size);
            if (response.total() > 0) {
                groups.add(new InstanceSearchGroup(thesaurus.id(), thesaurus.name(),
                        StringUtils.defaultString(thesaurus.domain()), StringUtils.defaultString(thesaurus.projects()),
                        response.total(), response.hits()));
                total += response.total();
            }
        }
        groups.sort(Comparator.comparingInt(InstanceSearchGroup::total).reversed()
                .thenComparing(InstanceSearchGroup::name, String.CASE_INSENSITIVE_ORDER));
        return new InstanceSearchResponse(trimmed, filter.domain(), filter.project(), total, thesauri.size(), groups);
    }

    /** Texte sans code dont un mot est assez long : un mot de deux lettres relirait presque toutes les définitions. */
    private static boolean searchableInDefinitions(String text) {
        return !SearchQueryParser.parse(text).hasOperators()
                && Arrays.stream(text.split("[^\\p{L}\\p{N}]+")).anyMatch(word -> word.length() >= MIN_DEFINITION_WORD);
    }

    /** Filtres sans liste de domaines ni de projets connus : un mot, ou des guillemets. */
    static ThesaurusFilter extractFilters(String query) {
        return extractFilters(query, List.of(), List.of());
    }

    /**
     * Filtres {@code domaine:} et {@code projet:} retirés du texte cherché ; s'ils sont répétés, le dernier l'emporte.
     * Sans guillemets, le filtre prend le mot suivant, puis les mots d'après tant qu'au moins un domaine (ou un projet)
     * connu contient encore l'ensemble, et jamais un mot qui commence un autre préfixe ({@code def:}…).
     */
    static ThesaurusFilter extractFilters(String query, List<String> domains, List<String> projects) {
        List<String> tokens = new ArrayList<>(List.of(StringUtils.defaultString(query).trim().split("\\s+")));
        tokens.removeIf(String::isEmpty);
        List<String> rest = new ArrayList<>();
        String domain = "";
        String project = "";
        for (int i = 0; i < tokens.size(); i++) {
            Matcher m = FILTER_TOKEN.matcher(tokens.get(i));
            if (!m.matches()) {
                rest.add(tokens.get(i));
                continue;
            }
            boolean isProject = m.group(1).toLowerCase(Locale.ROOT).startsWith("proj");
            List<String> known = isProject ? projects : domains;
            String value = m.group(2);
            if (value.isEmpty() && i + 1 < tokens.size() && !ANY_PREFIX.matcher(tokens.get(i + 1)).matches()) {
                value = tokens.get(++i);
            }
            if (value.startsWith("\"") || value.startsWith("«")) {
                String close = value.startsWith("\"") ? "\"" : "»";
                StringBuilder quoted = new StringBuilder(value.substring(1));
                while (!quoted.toString().endsWith(close) && i + 1 < tokens.size()) {
                    quoted.append(' ').append(tokens.get(++i));
                }
                String text = quoted.toString();
                value = text.endsWith(close) ? text.substring(0, text.length() - close.length()) : text;
            } else if (!value.isEmpty()) {
                while (i + 1 < tokens.size() && !ANY_PREFIX.matcher(tokens.get(i + 1)).matches()) {
                    String longer = value + " " + tokens.get(i + 1);
                    if (known.stream().noneMatch(k -> fold(k).contains(fold(longer)))) {
                        break;
                    }
                    value = longer;
                    i++;
                }
            }
            if (isProject) {
                project = value.trim();
            } else {
                domain = value.trim();
            }
        }
        return new ThesaurusFilter(String.join(" ", rest), domain, project);
    }

    record ThesaurusFilter(String query, String domain, String project) {
    }

    private static boolean contains(String haystack, String needle) {
        return needle.isEmpty() || fold(haystack).contains(fold(needle));
    }

    private static String fold(String value) {
        String lower = StringUtils.defaultString(value).toLowerCase(Locale.ROOT);
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** Langue demandée si le thésaurus la possède ; sinon toutes ses langues (null). */
    static String langFor(ThesaurusPickerRow thesaurus, String lang) {
        if (StringUtils.isBlank(lang) || "all".equalsIgnoreCase(lang)) {
            return null;
        }
        List<String> langs = thesaurus.languages() == null ? List.of() : thesaurus.languages();
        return langs.stream().anyMatch(l -> Strings.CI.equals(l, lang)) ? lang : null;
    }
}
