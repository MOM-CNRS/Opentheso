package fr.cnrs.opentheso.utils;

import fr.cnrs.opentheso.entites.Note;
import fr.cnrs.opentheso.models.skosapi.SKOSDocumentation;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import org.apache.commons.lang3.StringUtils;
import org.jsoup.Jsoup;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Rapproche les notes SKOS (texte + type + langue) des lignes de la table {@code note}, pour transporter
 * leur source ({@code notesource}) à l'export comme à l'import. Les textes sont comparés après retrait
 * du HTML et des espaces en trop : l'export et l'import les transforment légèrement.
 */
public final class SkosNoteSources {

    private SkosNoteSources() {
    }

    public static String noteTypeCode(int property) {
        return switch (property) {
            case SKOSProperty.DEFINITION -> "definition";
            case SKOSProperty.SCOPE_NOTE -> "scopeNote";
            case SKOSProperty.EXAMPLE -> "example";
            case SKOSProperty.HISTORY_NOTE -> "historyNote";
            case SKOSProperty.EDITORIAL_NOTE -> "editorialNote";
            case SKOSProperty.CHANGE_NOTE -> "changeNote";
            default -> "note";
        };
    }

    /** Clé de comparaison d'un texte de note : sans balises, entités décodées, espaces réduits. */
    static String textKey(String text) {
        if (text == null) {
            return "";
        }
        return StringUtils.normalizeSpace(Jsoup.parse(text).text());
    }

    /**
     * Choisit, parmi les notes en base, celle qui correspond à la note SKOS : même type, même langue, même texte.
     * À défaut de texte identique, une note unique de ce type et de cette langue de chaque côté suffit.
     */
    public static Note match(SKOSDocumentation doc, List<SKOSDocumentation> siblings, List<Note> candidates) {
        if (doc == null || candidates == null || candidates.isEmpty()) {
            return null;
        }
        String type = noteTypeCode(doc.getProperty());
        List<Note> sameKind = candidates.stream()
                .filter(note -> type.equals(note.getNoteTypeCode()))
                .filter(note -> StringUtils.equalsIgnoreCase(note.getLang(), doc.getLanguage()))
                .toList();
        if (sameKind.isEmpty()) {
            return null;
        }
        String key = textKey(doc.getText());
        for (Note note : sameKind) {
            if (key.equals(textKey(note.getLexicalValue()))) {
                return note;
            }
        }
        long docsOfKind = siblings == null ? 1 : siblings.stream()
                .filter(Objects::nonNull)
                .filter(other -> other.getProperty() == doc.getProperty())
                .filter(other -> StringUtils.equalsIgnoreCase(other.getLanguage(), doc.getLanguage()))
                .count();
        return sameKind.size() == 1 && docsOfKind == 1 ? sameKind.get(0) : null;
    }

    /** Export : recopie la source et les dates des notes en base sur les notes SKOS des ressources (clé : identifiant). */
    public static void attach(Collection<SKOSResource> resources, List<Note> sourcedNotes) {
        if (resources == null || resources.isEmpty() || sourcedNotes == null || sourcedNotes.isEmpty()) {
            return;
        }
        Map<String, List<Note>> byIdentifier = new HashMap<>();
        for (Note note : sourcedNotes) {
            if (StringUtils.isNotBlank(note.getIdentifier()) && StringUtils.isNotBlank(note.getNoteSource())) {
                byIdentifier.computeIfAbsent(note.getIdentifier(), key -> new ArrayList<>()).add(note);
            }
        }
        for (SKOSResource resource : resources) {
            if (resource == null || resource.getDocumentationsList() == null) {
                continue;
            }
            List<Note> candidates = byIdentifier.get(resource.getIdentifier());
            if (candidates == null) {
                continue;
            }
            for (SKOSDocumentation doc : resource.getDocumentationsList()) {
                if (StringUtils.isNotBlank(doc.getSource())) {
                    continue;
                }
                Note note = match(doc, resource.getDocumentationsList(), candidates);
                if (note != null) {
                    doc.setSource(note.getNoteSource().trim());
                    doc.setCreated(note.getCreated());
                    doc.setModified(note.getModified());
                }
            }
        }
    }
}
