package fr.cnrs.opentheso.concept.publicview;

import fr.cnrs.opentheso.concept.model.ConceptNote;
import fr.cnrs.opentheso.concept.model.ConceptRelation;
import lombok.Builder;
import lombok.Value;

import java.io.Serializable;
import java.util.List;

/** Contenu de la fiche concept grand public (lecture seule). */
@Value
@Builder
public class ConceptPublicFiche implements Serializable {

    String conceptId;
    String lang;
    String label;
    /** Adresse permanente : ARK, Handle, URI d'origine ou permalien de l'instance. */
    String uri;
    String citation;
    /** JSON-LD (SKOS + schema.org), prêt à placer dans un {@code <script type="application/ld+json">}. */
    String jsonLd;
    List<ConceptNote> definitions;
    List<NoteGroup> moreNotes;
    List<String> synonyms;
    List<ConceptRelation> broaders;
    List<ConceptRelation> narrowers;
    List<ConceptRelation> relateds;
    List<ConceptRelation> collections;
    /** Facettes dont le concept est membre. */
    List<ConceptRelation> facets;
    List<Translation> translations;
    List<Alignment> alignments;

    public boolean isHasHierarchy() {
        return !broaders.isEmpty() || !narrowers.isEmpty();
    }

    /** Le concept appartient-il à une collection ou à une facette ? */
    public boolean isHasMembership() {
        return !collections.isEmpty() || !facets.isEmpty();
    }

    public boolean isHasLanguages() {
        return !translations.isEmpty();
    }

    /** Nombre de langues où le concept est nommé, langue affichée comprise. */
    public int getLanguageCount() {
        return translations.size() + 1;
    }

    @Value
    public static class NoteGroup implements Serializable {
        /** Clé de traduction du titre du groupe. */
        String titleKey;
        String typeCode;
        List<ConceptNote> notes;
    }

    @Value
    public static class Translation implements Serializable {
        String lang;
        String languageName;
        String label;
    }

    @Value
    public static class Alignment implements Serializable {
        String sourceName;
        String uri;
        /** exact, close, broad, narrow, related */
        String kind;
        /** Abrégé affiché dans la pastille (2 à 4 caractères). */
        String monogram;
    }
}
