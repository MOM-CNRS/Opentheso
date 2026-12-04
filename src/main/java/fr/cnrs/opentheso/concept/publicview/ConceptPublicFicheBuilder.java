package fr.cnrs.opentheso.concept.publicview;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cnrs.opentheso.concept.model.ConceptAlignment;
import fr.cnrs.opentheso.concept.model.ConceptAlignmentGroup;
import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.model.ConceptImageItem;
import fr.cnrs.opentheso.concept.model.ConceptLabel;
import fr.cnrs.opentheso.concept.model.ConceptNote;
import fr.cnrs.opentheso.concept.model.ConceptRelation;
import fr.cnrs.opentheso.concept.model.FacetDetailOverview;
import fr.cnrs.opentheso.concept.model.FacetMemberItem;
import fr.cnrs.opentheso.concept.model.GroupTranslationItem;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Service;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Assemble la fiche grand public à partir de la fiche complète déjà lue :
 * rien n'est relu en base, seules les données utiles à un visiteur sont gardées.
 */
@Slf4j
@Service
public class ConceptPublicFicheBuilder {

    /** Notes montrées sous « En savoir plus », dans cet ordre. Les notes éditoriales et de modification restent internes. */
    private static final List<String> MORE_NOTE_TYPES = List.of("scopeNote", "example", "historyNote", "note");

    private static final ObjectMapper JSON = new ObjectMapper();

    /**
     * @param detail          fiche complète du concept
     * @param lang            langue affichée
     * @param label           libellé préférentiel affiché
     * @param uri             adresse permanente (peut être vide)
     * @param thesaurusTitle  nom du thésaurus
     * @param showHistoryNote préférence « Afficher la note historique »
     * @param languageName    nom d'une langue à partir de son code
     * @param citationPattern modèle {0} libellé, {1} thésaurus, {2} adresse, {3} date de consultation
     * @param consultedOn     date de consultation déjà mise en forme
     */
    public record Request(ConceptDetail detail, String lang, String label, String uri, String thesaurusTitle,
                          boolean showHistoryNote, UnaryOperator<String> languageName,
                          String citationPattern, String consultedOn) {
    }

    public ConceptPublicFiche build(Request request) {
        ConceptDetail detail = Objects.requireNonNull(request.detail(), "detail");
        String lang = StringUtils.defaultString(request.lang()).trim();
        String label = StringUtils.defaultString(request.label()).trim();
        String uri = StringUtils.defaultString(request.uri()).trim();

        List<ConceptNote> notes = notesInLanguage(detail.getNotes(), lang);
        List<ConceptNote> definitions = notes.stream()
                .filter(note -> "definition".equals(note.typeCode()))
                .toList();
        List<ConceptPublicFiche.NoteGroup> moreNotes = new ArrayList<>();
        for (String type : MORE_NOTE_TYPES) {
            if ("historyNote".equals(type) && !request.showHistoryNote()) {
                continue;
            }
            List<ConceptNote> ofType = notes.stream().filter(note -> type.equals(note.typeCode())).toList();
            if (!ofType.isEmpty()) {
                moreNotes.add(new ConceptPublicFiche.NoteGroup("concept.public.note." + type, type, ofType));
            }
        }

        List<ConceptPublicFiche.Translation> translations = translations(detail.getTranslations(), lang,
                request.languageName());
        List<ConceptPublicFiche.Alignment> alignments = alignments(detail.getAlignmentGroups());
        List<String> synonyms = nonBlank(detail.getSynonyms());

        String citation = citation(request, label, uri);
        String jsonLd = jsonLd(detail, lang, label, uri, request.thesaurusTitle(), synonyms, definitions,
                translations, alignments);

        return ConceptPublicFiche.builder()
                .conceptId(detail.getSummary() == null ? "" : detail.getSummary().getConceptId())
                .lang(lang)
                .label(label)
                .uri(uri)
                .citation(citation)
                .jsonLd(jsonLd)
                .definitions(definitions)
                .moreNotes(moreNotes)
                .synonyms(synonyms)
                .broaders(safe(detail.getBroaderTerms()))
                .narrowers(safe(detail.getNarrowerTerms()))
                .relateds(safe(detail.getRelatedTerms()))
                .collections(safe(detail.getCollections()))
                .facets(safe(detail.getFacets()))
                .translations(translations)
                .alignments(alignments)
                .build();
    }

    /**
     * Fiche publique d'une facette : son nom, ses notes, le concept dont elle dépend
     * (dans {@code broaders}) et ses membres (dans {@code narrowers}).
     */
    public ConceptPublicFiche buildFacet(FacetDetailOverview facet, boolean showHistoryNote,
                                         UnaryOperator<String> languageName) {
        Objects.requireNonNull(facet, "facet");
        String lang = StringUtils.defaultString(facet.lang()).trim();
        List<ConceptNote> notes = notesInLanguage(facet.notes(), lang);
        List<ConceptPublicFiche.NoteGroup> moreNotes = new ArrayList<>();
        for (String type : MORE_NOTE_TYPES) {
            if ("historyNote".equals(type) && !showHistoryNote) {
                continue;
            }
            List<ConceptNote> ofType = notes.stream().filter(note -> type.equals(note.typeCode())).toList();
            if (!ofType.isEmpty()) {
                moreNotes.add(new ConceptPublicFiche.NoteGroup("concept.public.note." + type, type, ofType));
            }
        }
        List<ConceptLabel> labels = facet.translations() == null ? List.of() : facet.translations().stream()
                .filter(Objects::nonNull)
                .map((GroupTranslationItem item) -> new ConceptLabel(item.lang(), item.value(), true, false))
                .toList();
        List<ConceptRelation> parent = StringUtils.isBlank(facet.parentConceptId()) ? List.of()
                : List.of(new ConceptRelation(facet.parentConceptId(), facet.parentConceptLabel(), ""));
        List<ConceptRelation> members = facet.members() == null ? List.of() : facet.members().stream()
                .filter(Objects::nonNull)
                .map((FacetMemberItem item) -> new ConceptRelation(item.conceptId(), item.label(), ""))
                .toList();
        return ConceptPublicFiche.builder()
                .conceptId(StringUtils.defaultString(facet.facetId()))
                .lang(lang)
                .label(StringUtils.defaultString(facet.label()).trim())
                .uri("")
                .citation("")
                .jsonLd("")
                .definitions(notes.stream().filter(note -> "definition".equals(note.typeCode())).toList())
                .moreNotes(moreNotes)
                .synonyms(List.of())
                .broaders(parent)
                .narrowers(members)
                .relateds(List.of())
                .collections(List.of())
                .facets(List.of())
                .translations(translations(labels, lang, languageName))
                .alignments(List.of())
                .build();
    }

    static List<ConceptNote> notesInLanguage(List<ConceptNote> notes, String lang) {
        if (notes == null) {
            return List.of();
        }
        String wanted = primary(lang);
        return notes.stream()
                .filter(Objects::nonNull)
                .filter(note -> StringUtils.isNotBlank(note.value()))
                .filter(note -> {
                    String noteLang = primary(note.lang());
                    return noteLang.isEmpty() || noteLang.equals(wanted);
                })
                .toList();
    }

    static List<ConceptPublicFiche.Translation> translations(List<ConceptLabel> labels, String lang,
                                                            UnaryOperator<String> languageName) {
        if (labels == null) {
            return List.of();
        }
        String current = primaryOrFull(lang);
        Map<String, ConceptPublicFiche.Translation> byLang = new LinkedHashMap<>();
        for (ConceptLabel label : labels) {
            if (label == null || !label.isPreferred() || label.isHidden()
                    || StringUtils.isBlank(label.lang()) || StringUtils.isBlank(label.value())) {
                continue;
            }
            String code = label.lang().trim();
            if (code.equalsIgnoreCase(current) || code.equalsIgnoreCase(StringUtils.defaultString(lang).trim())) {
                continue;
            }
            String name = languageName == null ? code : StringUtils.defaultIfBlank(languageName.apply(code), code);
            byLang.putIfAbsent(code.toLowerCase(Locale.ROOT),
                    new ConceptPublicFiche.Translation(code, name, label.value().trim()));
        }
        return List.copyOf(byLang.values());
    }

    static List<ConceptPublicFiche.Alignment> alignments(List<ConceptAlignmentGroup> groups) {
        if (groups == null) {
            return List.of();
        }
        List<ConceptPublicFiche.Alignment> result = new ArrayList<>();
        for (ConceptAlignmentGroup group : groups) {
            if (group == null || group.items() == null) {
                continue;
            }
            String kind = kind(group.typeKey());
            for (ConceptAlignment item : group.items()) {
                if (item == null || StringUtils.isBlank(item.uri())) {
                    continue;
                }
                String source = StringUtils.defaultIfBlank(StringUtils.trimToEmpty(item.sourceName()), hostOf(item.uri()));
                result.add(new ConceptPublicFiche.Alignment(source, item.uri().trim(), kind, monogram(source)));
            }
        }
        // Les équivalents exacts d'abord, puis l'ordre d'origine
        result.sort((a, b) -> Integer.compare(rank(a.getKind()), rank(b.getKind())));
        return result;
    }

    static String kind(String typeKey) {
        return switch (StringUtils.defaultString(typeKey).toLowerCase(Locale.ROOT)) {
            case "exactmatch" -> "exact";
            case "closematch" -> "close";
            case "broadmatch" -> "broad";
            case "narrowmatch" -> "narrow";
            default -> "related";
        };
    }

    private static int rank(String kind) {
        return switch (kind) {
            case "exact" -> 0;
            case "close" -> 1;
            default -> 2;
        };
    }

    static String monogram(String source) {
        String value = StringUtils.defaultString(source).trim();
        if (value.isEmpty()) {
            return "↗";
        }
        if (value.matches("[\\w-]+(\\.[\\w-]+)+")) {
            // Nom de domaine (pas de nom de source) : on garde le nom du site, « ark.frantiq.fr » → « frantiq »
            String[] labels = value.split("\\.");
            value = labels.length >= 2 ? labels[labels.length - 2] : labels[0];
        }
        String[] words = value.split("[\\s_\\-—–:/.]+");
        if (words.length >= 2) {
            StringBuilder initials = new StringBuilder();
            for (String word : words) {
                if (!word.isEmpty() && Character.isLetterOrDigit(word.charAt(0)) && initials.length() < 3) {
                    initials.append(Character.toUpperCase(word.charAt(0)));
                }
            }
            if (initials.length() >= 2) {
                return initials.toString();
            }
        }
        String letters = value.replaceAll("[^\\p{L}\\p{N}]", "");
        if (letters.isEmpty()) {
            return "↗";
        }
        return letters.length() <= 3 ? letters : letters.substring(0, 1).toUpperCase(Locale.ROOT)
                + letters.substring(1, 2).toLowerCase(Locale.ROOT);
    }

    private static String hostOf(String uri) {
        try {
            String host = java.net.URI.create(uri.trim()).getHost();
            return host == null ? "" : host.replaceFirst("^www\\.", "");
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    private static String citation(Request request, String label, String uri) {
        String pattern = StringUtils.defaultIfBlank(request.citationPattern(), "« {0} ». {1}, Opentheso. {2} ({3}).");
        try {
            return MessageFormat.format(pattern, label, StringUtils.defaultString(request.thesaurusTitle()).trim(),
                    uri, StringUtils.defaultString(request.consultedOn()))
                    .replace(" .", ".").replace("  ", " ").trim();
        } catch (IllegalArgumentException e) {
            return label;
        }
    }

    static String jsonLd(ConceptDetail detail, String lang, String label, String uri, String thesaurusTitle,
                         List<String> synonyms, List<ConceptNote> definitions,
                         List<ConceptPublicFiche.Translation> translations,
                         List<ConceptPublicFiche.Alignment> alignments) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("skos", "http://www.w3.org/2004/02/skos/core#");
        context.put("schema", "https://schema.org/");

        Map<String, Object> node = new LinkedHashMap<>();
        node.put("@context", context);
        if (StringUtils.isNotBlank(uri)) {
            node.put("@id", uri);
            node.put("schema:url", uri);
        }
        node.put("@type", List.of("skos:Concept", "schema:DefinedTerm"));

        List<Map<String, String>> prefLabels = new ArrayList<>();
        if (StringUtils.isNotBlank(label)) {
            prefLabels.add(literal(label, lang));
            node.put("schema:name", label);
        }
        for (ConceptPublicFiche.Translation translation : translations) {
            prefLabels.add(literal(translation.getLabel(), translation.getLang()));
        }
        if (!prefLabels.isEmpty()) {
            node.put("skos:prefLabel", prefLabels);
        }
        if (!synonyms.isEmpty()) {
            node.put("skos:altLabel", synonyms.stream().map(value -> literal(value, lang)).toList());
        }
        List<String> plainDefinitions = definitions.stream()
                .map(note -> Jsoup.parse(note.value()).text().trim())
                .filter(StringUtils::isNotBlank)
                .toList();
        if (!plainDefinitions.isEmpty()) {
            node.put("skos:definition", plainDefinitions.stream().map(value -> literal(value, lang)).toList());
            node.put("schema:description", plainDefinitions.get(0));
        }
        List<String> exact = alignments.stream().filter(a -> "exact".equals(a.getKind())).map(ConceptPublicFiche.Alignment::getUri).toList();
        List<String> close = alignments.stream().filter(a -> "close".equals(a.getKind())).map(ConceptPublicFiche.Alignment::getUri).toList();
        if (!exact.isEmpty()) {
            node.put("skos:exactMatch", exact.stream().map(ConceptPublicFicheBuilder::ref).toList());
        }
        if (!close.isEmpty()) {
            node.put("skos:closeMatch", close.stream().map(ConceptPublicFicheBuilder::ref).toList());
        }
        if (detail.getImages() != null) {
            List<String> images = detail.getImages().stream()
                    .filter(Objects::nonNull)
                    .map(ConceptImageItem::uri)
                    .filter(StringUtils::isNotBlank)
                    .toList();
            if (!images.isEmpty()) {
                node.put("schema:image", images);
            }
        }
        if (StringUtils.isNotBlank(thesaurusTitle)) {
            Map<String, Object> set = new LinkedHashMap<>();
            set.put("@type", "schema:DefinedTermSet");
            set.put("schema:name", thesaurusTitle.trim());
            node.put("schema:inDefinedTermSet", set);
        }
        try {
            // « </ » fermerait la balise script qui contient le JSON
            return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(node).replace("</", "<\\/");
        } catch (JsonProcessingException e) {
            log.warn("JSON-LD de la fiche publique non produit : {}", e.getMessage());
            return "";
        }
    }

    private static Map<String, String> literal(String value, String lang) {
        Map<String, String> literal = new LinkedHashMap<>();
        literal.put("@value", value);
        if (StringUtils.isNotBlank(lang)) {
            literal.put("@language", lang);
        }
        return literal;
    }

    private static Map<String, String> ref(String uri) {
        return Map.of("@id", uri);
    }

    private static List<String> nonBlank(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream().filter(StringUtils::isNotBlank).map(String::trim).distinct().toList();
    }

    private static <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values.stream().filter(Objects::nonNull).toList();
    }

    private static String primary(String lang) {
        String value = StringUtils.trimToEmpty(lang).toLowerCase(Locale.ROOT);
        if (value.isEmpty() || "null".equals(value)) {
            return "";
        }
        int cut = value.indexOf('-') > 0 ? value.indexOf('-') : value.indexOf('_');
        return cut > 0 ? value.substring(0, cut) : value;
    }

    private static String primaryOrFull(String lang) {
        return StringUtils.trimToEmpty(lang);
    }
}
