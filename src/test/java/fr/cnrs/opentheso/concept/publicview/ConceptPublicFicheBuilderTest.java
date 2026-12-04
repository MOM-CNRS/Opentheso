package fr.cnrs.opentheso.concept.publicview;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cnrs.opentheso.concept.model.ConceptAlignment;
import fr.cnrs.opentheso.concept.model.ConceptAlignmentGroup;
import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.model.ConceptImageItem;
import fr.cnrs.opentheso.concept.model.ConceptLabel;
import fr.cnrs.opentheso.concept.model.ConceptNote;
import fr.cnrs.opentheso.concept.model.ConceptRelation;
import fr.cnrs.opentheso.concept.model.ConceptSummary;
import fr.cnrs.opentheso.concept.model.FacetDetailOverview;
import fr.cnrs.opentheso.concept.model.FacetMemberItem;
import fr.cnrs.opentheso.concept.model.GroupTranslationItem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConceptPublicFicheBuilderTest {

    private static final Map<String, String> LANGS = Map.of("en", "anglais", "de", "allemand", "fr", "français");

    private final ConceptPublicFicheBuilder builder = new ConceptPublicFicheBuilder();

    private static ConceptDetail amphore() {
        ConceptSummary summary = new ConceptSummary("C1", "TH1", "Amphore", "fr", "", "", "", "", "", "", "");
        return new ConceptDetail(summary, List.of(),
                List.of(new ConceptRelation("C0", "Vase", "")),
                List.of(new ConceptRelation("C2", "Amphore vinaire", ""), new ConceptRelation("C3", "Amphore à huile", "")),
                List.of(new ConceptRelation("C9", "Dolium", "")),
                List.of("Amphore de transport", " ", "Amphore de transport"),
                List.of("amfore"),
                List.of(new ConceptLabel("en", "Amphora", true, false),
                        new ConceptLabel("en", "Jar", false, false),
                        new ConceptLabel("de", "Amphore", true, false),
                        new ConceptLabel("fr", "Amphore", true, false),
                        new ConceptLabel("it", "", true, false)),
                List.of(new ConceptNote("1", "definition", "fr", "<p>Vase à deux anses</p>", "Wikidata"),
                        new ConceptNote("2", "definition", "en", "Two-handled jar"),
                        new ConceptNote("3", "scopeNote", "fr", "Pour le transport"),
                        new ConceptNote("4", "historyNote", "fr", "Antiquité"),
                        new ConceptNote("5", "editorialNote", "fr", "À relire"),
                        new ConceptNote("6", "changeNote", "fr", "Fusion")),
                List.of(new ConceptAlignmentGroup("closeMatch", "Proche",
                                List.of(new ConceptAlignment("a2", "https://data.bnf.fr/x", "", "BnF RAMEAU", true, 2))),
                        new ConceptAlignmentGroup("exactMatch", "Exact",
                                List.of(new ConceptAlignment("a1", "http://www.wikidata.org/entity/Q178401", "", "", true, 1),
                                        new ConceptAlignment("a3", " ", "", "Vide", true, 1)))),
                List.of(new ConceptRelation("G1", "Mobilier céramique", "")),
                List.of(new ConceptRelation("F1", "Par usage", "")), List.of(), List.of());
    }

    private static ConceptDetail withImages(ConceptDetail d) {
        return new ConceptDetail(d.summary(), d.breadcrumb(), d.broaderTerms(), d.narrowerTerms(), d.relatedTerms(),
                d.synonyms(), d.hiddenSynonyms(), d.translations(), d.notes(), d.alignmentGroups(), d.collections(),
                d.facets(), d.replacedBy(), d.replaces(), d.breadcrumbPaths(),
                List.of(new ConceptImageItem(1, "Amphores", "CC BY", "X", "https://img/1.jpg")),
                List.of(), List.of(), List.of(), List.of(), null, "", "");
    }

    private ConceptPublicFiche build(ConceptDetail detail, boolean showHistory) {
        return builder.build(new ConceptPublicFicheBuilder.Request(detail, "fr", "Amphore",
                "https://n2t.net/ark:/99999/fk4x", "Thésaurus démo", showHistory, LANGS::get,
                "« {0} ». {1}, Opentheso. {2} (consulté le {3}).", "2 décembre 2026"));
    }

    @Test
    void keepsWhatAVisitorNeeds_andDropsInternalNotes() {
        ConceptPublicFiche fiche = build(amphore(), false);

        assertEquals(1, fiche.getDefinitions().size(), "définition dans la langue affichée seulement");
        assertEquals(List.of("scopeNote"), fiche.getMoreNotes().stream().map(ConceptPublicFiche.NoteGroup::getTypeCode).toList(),
                "ni note éditoriale, ni note de modification, ni historique sans la préférence");
        assertEquals(List.of("Amphore de transport"), fiche.getSynonyms(), "synonymes dédoublonnés, cachés exclus");
        assertEquals(2, fiche.getNarrowers().size());
        assertEquals(1, fiche.getCollections().size());
        assertEquals(List.of("F1"), fiche.getFacets().stream().map(ConceptRelation::getConceptId).toList(),
                "les facettes du concept apparaissent dans « Fait partie de »");
        assertTrue(fiche.isHasMembership());
        assertTrue(fiche.isHasHierarchy());
    }

    @Test
    void historyNote_followsThesaurusPreference() {
        ConceptPublicFiche fiche = build(amphore(), true);
        assertEquals(List.of("scopeNote", "historyNote"),
                fiche.getMoreNotes().stream().map(ConceptPublicFiche.NoteGroup::getTypeCode).toList());
    }

    @Test
    void translations_preferredLabelsOfOtherLanguages_withLanguageNames() {
        ConceptPublicFiche fiche = build(amphore(), false);
        assertEquals(List.of("en", "de"), fiche.getTranslations().stream().map(ConceptPublicFiche.Translation::getLang).toList());
        assertEquals("anglais", fiche.getTranslations().get(0).getLanguageName());
        assertEquals(3, fiche.getLanguageCount());
    }

    @Test
    void alignments_exactFirst_blankUrisSkipped_sourceFromHostWhenMissing() {
        List<ConceptPublicFiche.Alignment> alignments = build(amphore(), false).getAlignments();
        assertEquals(2, alignments.size());
        assertEquals("exact", alignments.get(0).getKind());
        assertEquals("wikidata.org", alignments.get(0).getSourceName());
        assertEquals("close", alignments.get(1).getKind());
        assertEquals("BR", alignments.get(1).getMonogram());
    }

    @Test
    void citation_isFilledFromPattern() {
        assertEquals("« Amphore ». Thésaurus démo, Opentheso. https://n2t.net/ark:/99999/fk4x (consulté le 2 décembre 2026).",
                build(amphore(), false).getCitation());
    }

    @Test
    void jsonLd_describesConceptWithSkosAndSchemaOrg() throws Exception {
        JsonNode json = new ObjectMapper().readTree(build(withImages(amphore()), false).getJsonLd());
        assertEquals("https://n2t.net/ark:/99999/fk4x", json.get("@id").asText());
        assertEquals("skos:Concept", json.get("@type").get(0).asText());
        assertEquals("Amphore", json.get("schema:name").asText());
        assertEquals("Vase à deux anses", json.get("schema:description").asText(), "texte brut, sans balises");
        assertEquals(3, json.get("skos:prefLabel").size());
        assertEquals("http://www.wikidata.org/entity/Q178401", json.get("skos:exactMatch").get(0).get("@id").asText());
        assertEquals("https://img/1.jpg", json.get("schema:image").get(0).asText());
        assertEquals("Thésaurus démo", json.get("schema:inDefinedTermSet").get("schema:name").asText());
    }

    @Test
    void jsonLd_cannotCloseItsScriptTag() {
        ConceptSummary summary = new ConceptSummary("C1", "TH1", "x", "fr", "", "", "", "", "", "", "");
        ConceptDetail detail = new ConceptDetail(summary, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        String jsonLd = builder.build(new ConceptPublicFicheBuilder.Request(detail, "fr", "</script><b>x", "", "",
                false, code -> code, null, "")).getJsonLd();
        assertFalse(jsonLd.contains("</script"));
        assertTrue(jsonLd.contains("<\\/script"));
    }

    @Test
    void facet_parentAsBroader_membersAsNarrowers_notesAndTranslations() {
        FacetDetailOverview facet = new FacetDetailOverview("F1", "Par usage", "fr", "C1", "Amphore",
                List.of(new FacetMemberItem("C2", "Amphore vinaire"), new FacetMemberItem("C3", "Amphore à huile")),
                List.of(new GroupTranslationItem("en", "By use"), new GroupTranslationItem("de", "")),
                List.of(new ConceptNote("1", "definition", "fr", "Classement selon le contenu"),
                        new ConceptNote("2", "editorialNote", "fr", "Interne")));

        ConceptPublicFiche fiche = builder.buildFacet(facet, false, LANGS::get);

        assertEquals("Par usage", fiche.getLabel());
        assertEquals("C1", fiche.getBroaders().get(0).getConceptId());
        assertEquals(2, fiche.getNarrowers().size());
        assertEquals(1, fiche.getDefinitions().size());
        assertTrue(fiche.getMoreNotes().isEmpty(), "note éditoriale jamais publiée");
        assertEquals(List.of("en"), fiche.getTranslations().stream().map(ConceptPublicFiche.Translation::getLang).toList());
        assertEquals("", fiche.getJsonLd());
    }

    @Test
    void monogram_isShortAndReadable() {
        assertEquals("AAT", ConceptPublicFicheBuilder.monogram("Art Architecture Thesaurus"));
        assertEquals("Wi", ConceptPublicFicheBuilder.monogram("Wikidata"));
        assertEquals("BnF", ConceptPublicFicheBuilder.monogram("BnF"));
        assertEquals("Fr", ConceptPublicFicheBuilder.monogram("ark.frantiq.fr"), "domaine : nom du site");
        assertEquals("Wi", ConceptPublicFicheBuilder.monogram("wikidata.org"));
        assertEquals("↗", ConceptPublicFicheBuilder.monogram(""));
    }
}
