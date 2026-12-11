package fr.cnrs.opentheso.publichome.service;

import fr.cnrs.opentheso.concept.search.model.InstanceSearchGroup;
import fr.cnrs.opentheso.concept.search.model.InstanceSearchResponse;
import fr.cnrs.opentheso.concept.search.model.ThesaurusBarSearchHit;
import fr.cnrs.opentheso.concept.search.service.InstanceConceptSearchService;
import fr.cnrs.opentheso.publichome.model.PublicSearchHit;
import fr.cnrs.opentheso.publichome.model.PublicSearchResponse;
import fr.cnrs.opentheso.publichome.persistence.PublicSearchEnrichmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jsoup.Jsoup;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Recherche de l'accueil grand public : la recherche de toute l'instance (thésaurus publics seulement),
 * mise à plat en une liste unique, avec le début de la définition et une vignette.
 * <p>
 * Les filtres de l'interface se traduisent en codes de la recherche existante :
 * « Nom du terme » → {@code pref:}, « Synonymes » → {@code alt:}, « Définitions » → {@code def:},
 * domaine → {@code domaine:"…"}. « Partout » cherche dans les noms et les synonymes, puis dans les définitions
 * (à partir de trois lettres). Un visiteur peut aussi taper ces codes lui-même.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PublicHomeSearchService {

    public static final int DEFAULT_PER_THESAURUS = 10;
    static final int DEFINITION_MAX = 220;

    private static final Pattern HAS_PREFIX = Pattern.compile("(?i)(?:^|\\s)(pref|label|libelle|alt|syn|synonyme|def|definition|définition|note|notes|id|ark|identifiant|notation|nota):");
    private static final Pattern PREFIX_TOKEN = Pattern.compile("(?i)^\\p{L}+:");

    private final InstanceConceptSearchService instanceConceptSearchService;
    private final PublicSearchEnrichmentRepository enrichmentRepository;

    /**
     * @param query     texte tapé
     * @param scope     {@code all}, {@code pref}, {@code alt} ou {@code def}
     * @param lang      langue des libellés ({@code null} ou {@code all} : toutes)
     * @param uiLang    langue de l'interface (noms des thésaurus)
     * @param thesauri  thésaurus retenus (vide : tous)
     * @param domain    domaine des thésaurus (vide : tous)
     * @param perThesaurus nombre de concepts lus par thésaurus
     */
    public PublicSearchResponse search(String query, String scope, String lang, String uiLang,
                                       Collection<String> thesauri, String domain, int perThesaurus) {
        String composed = compose(query, scope, domain);
        int limit = perThesaurus > 0 ? perThesaurus : DEFAULT_PER_THESAURUS;
        InstanceSearchResponse response = instanceConceptSearchService.search(composed, lang, uiLang, limit,
                searchesEverywhere(scope));
        if (response.groups().isEmpty()) {
            return PublicSearchResponse.empty(response.query(), response.searchedCount());
        }
        List<PublicSearchResponse.ThesaurusCount> counts = response.groups().stream()
                .map(group -> new PublicSearchResponse.ThesaurusCount(group.thesaurusId(), group.name(), group.total()))
                .toList();
        Set<String> wanted = thesauri == null ? Set.of() : Set.copyOf(thesauri.stream()
                .filter(StringUtils::isNotBlank).map(String::trim).toList());
        List<InstanceSearchGroup> selected = response.groups().stream()
                .filter(group -> wanted.isEmpty() || wanted.contains(group.thesaurusId()))
                .toList();

        String plain = plainText(response.query());
        String effectiveLang = StringUtils.isBlank(lang) || "all".equalsIgnoreCase(lang) ? null : lang;
        List<Ranked> ranked = new ArrayList<>();
        int total = 0;
        boolean truncated = false;
        int groupIndex = 0;
        for (InstanceSearchGroup group : selected) {
            total += group.total();
            List<ThesaurusBarSearchHit> hits = group.hits().stream()
                    .filter(hit -> "concept".equals(hit.kind()) || "alt".equals(hit.kind()))
                    .filter(hit -> StringUtils.isNotBlank(hit.id()))
                    .toList();
            truncated |= group.total() > group.hits().size();
            List<String> ids = hits.stream().map(ThesaurusBarSearchHit::id).distinct().toList();
            Map<String, String> definitions = Map.of();
            Map<String, String> images = Map.of();
            try {
                definitions = enrichmentRepository.definitions(group.thesaurusId(), ids, effectiveLang);
                images = enrichmentRepository.firstImages(group.thesaurusId(), ids);
            } catch (DataAccessException e) {
                log.warn("Définitions et images indisponibles pour {} : {}", group.thesaurusId(), e.getMessage());
            }
            int order = 0;
            for (ThesaurusBarSearchHit hit : hits) {
                String match = matchOf(hit);
                PublicSearchHit result = new PublicSearchHit(
                        group.thesaurusId(), group.name(), hit.id(),
                        StringUtils.defaultString(hit.label()),
                        StringUtils.defaultString(hit.path()),
                        match,
                        "alt".equals(match) ? StringUtils.defaultString(hit.via()) : "",
                        snippet(definitions.get(hit.id())),
                        StringUtils.defaultString(images.get(hit.id())),
                        hit.deprecated());
                ranked.add(new Ranked(result, rank(result, plain), groupIndex, order++));
            }
            groupIndex++;
        }
        ranked.sort(Comparator.comparingInt(Ranked::rank)
                .thenComparingInt(Ranked::group)
                .thenComparingInt(Ranked::order));
        return new PublicSearchResponse(response.query(), total, response.searchedCount(),
                ranked.stream().map(Ranked::hit).toList(), counts, truncated);
    }

    private record Ranked(PublicSearchHit hit, int rank, int group, int order) {
    }

    /** « Partout » : tout ce qui n'est pas un des trois filtres. */
    private static boolean searchesEverywhere(String scope) {
        return !Set.of("pref", "alt", "def")
                .contains(StringUtils.defaultString(scope).trim().toLowerCase(Locale.ROOT));
    }

    /** Texte cherché + code du filtre « Chercher dans » + domaine. */
    static String compose(String query, String scope, String domain) {
        String text = StringUtils.normalizeSpace(StringUtils.defaultString(query));
        String prefix = switch (StringUtils.defaultString(scope).trim().toLowerCase(Locale.ROOT)) {
            case "pref" -> "pref:";
            case "alt" -> "alt:";
            case "def" -> "def:";
            default -> "";
        };
        if (!prefix.isEmpty() && !text.isEmpty() && !HAS_PREFIX.matcher(text).find()) {
            text = prefix + text;
        }
        String cleanDomain = StringUtils.normalizeSpace(StringUtils.defaultString(domain)).replace("\"", "");
        if (!cleanDomain.isEmpty()) {
            text = text + " domaine:\"" + cleanDomain + "\"";
        }
        return text.trim();
    }

    static String matchOf(ThesaurusBarSearchHit hit) {
        if ("alt".equals(hit.kind())) {
            return "alt";
        }
        if ("note".equals(hit.via())) {
            return "def";
        }
        return "pref";
    }

    /** 0 : libellé identique au texte cherché ; 1 : nom ; 2 : synonyme ; 3 : définition ; dépréciés après. */
    static int rank(PublicSearchHit hit, String plainQuery) {
        int base = switch (hit.match()) {
            case "alt" -> 2;
            case "def" -> 3;
            default -> 1;
        };
        if (!plainQuery.isEmpty() && fold(hit.label()).equals(plainQuery)) {
            base = 0;
        }
        return hit.deprecated() ? base + 10 : base;
    }

    /** Texte cherché sans les codes ({@code pref:amphore} → « amphore »), replié pour comparer. */
    static String plainText(String query) {
        List<String> words = new ArrayList<>();
        for (String token : StringUtils.defaultString(query).trim().split("\\s+")) {
            String word = PREFIX_TOKEN.matcher(token).replaceFirst("");
            if (!word.isEmpty()) {
                words.add(word);
            }
        }
        return fold(String.join(" ", words));
    }

    /** Début de la définition en texte brut, coupé à la fin d'un mot. */
    static String snippet(String html) {
        if (StringUtils.isBlank(html)) {
            return "";
        }
        String text = StringUtils.normalizeSpace(Jsoup.parse(html).text());
        if (text.length() <= DEFINITION_MAX) {
            return text;
        }
        int cut = text.lastIndexOf(' ', DEFINITION_MAX);
        return text.substring(0, cut > DEFINITION_MAX / 2 ? cut : DEFINITION_MAX).replaceAll("[\\s,;:.]+$", "") + "…";
    }

    private static String fold(String value) {
        String lower = StringUtils.defaultString(value).trim().toLowerCase(Locale.ROOT);
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
