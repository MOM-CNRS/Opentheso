package fr.cnrs.opentheso.utils;

import fr.cnrs.opentheso.entites.Note;
import fr.cnrs.opentheso.models.skosapi.SKOSDocumentation;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SkosNoteSourcesTest {

    @Test
    void attach_matchesOnTextIgnoringHtmlEntitiesAndSpaces() {
        SKOSResource concept = concept("C1");
        concept.addDocumentation("Bronze &amp; cuivre  alliage", "fr", SKOSProperty.DEFINITION);
        concept.addDocumentation("Autre définition", "fr", SKOSProperty.DEFINITION);

        SkosNoteSources.attach(List.of(concept), List.of(
                note("C1", "definition", "fr", "<p>Bronze & cuivre alliage</p>", "Larousse"),
                note("C1", "definition", "fr", "Texte qui ne correspond pas", "Autre")));

        assertEquals("Larousse", concept.getDocumentationsList().get(0).getSource());
        assertNull(concept.getDocumentationsList().get(1).getSource());
    }

    @Test
    void attach_fallsBackToTheOnlyNoteOfThatTypeAndLanguage() {
        SKOSResource concept = concept("C1");
        concept.addDocumentation("Texte retouché à l'export", "fr", SKOSProperty.DEFINITION);
        concept.addDocumentation("Note d'application", "fr", SKOSProperty.SCOPE_NOTE);

        SkosNoteSources.attach(List.of(concept), List.of(
                note("C1", "definition", "fr", "Texte d'origine", "ISO 25964"),
                note("C2", "scopeNote", "fr", "Note d'application", "Ailleurs")));

        assertEquals("ISO 25964", concept.getDocumentationsList().get(0).getSource());
        assertNull(concept.getDocumentationsList().get(1).getSource(), "note d'un autre concept");
    }

    @Test
    void match_ignoresOtherTypesAndLanguages() {
        SKOSDocumentation doc = doc("Définition", "fr", SKOSProperty.DEFINITION);

        assertNull(SkosNoteSources.match(doc, List.of(doc), List.of(
                note("C1", "scopeNote", "fr", "Définition", "x"),
                note("C1", "definition", "en", "Définition", "y"))));
    }

    private static SKOSResource concept(String id) {
        SKOSResource resource = new SKOSResource();
        resource.setIdentifier(id);
        return resource;
    }

    private static SKOSDocumentation doc(String text, String lang, int prop) {
        try {
            return new SKOSDocumentation(text, lang, prop);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Note note(String identifier, String type, String lang, String text, String source) {
        return Note.builder().identifier(identifier).noteTypeCode(type).lang(lang)
                .lexicalValue(text).noteSource(source).build();
    }
}
