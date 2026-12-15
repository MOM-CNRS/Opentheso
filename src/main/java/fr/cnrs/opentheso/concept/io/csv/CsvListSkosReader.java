package fr.cnrs.opentheso.concept.io.csv;

import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.services.imports.csv.CsvReadHelper;
import org.apache.commons.lang3.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Passerelle vers le lecteur CSV historique ({@link CsvReadHelper}) : lit un CSV « liste de concepts »
 * (colonnes URI ou identifier, skos:prefLabel@xx, skos:altLabel@xx, skos:definition@xx, skos:broader…,
 * valeurs multiples séparées par ##) et le convertit en document SKOS.
 */
public final class CsvListSkosReader {

    private static final String CSV_URI_PREFIX = "urn:opentheso:csv:";

    private CsvListSkosReader() {
    }

    /** Les lignes sans URI ni identifiant sont ignorées et comptées dans {@link Result#ignoredRows()}. */
    public static Result read(byte[] bytes, char delimiter) throws IOException {
        bytes = withoutBom(bytes);
        CsvReadHelper reader = new CsvReadHelper(delimiter);
        String error = "";
        try (Reader langs = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8);
             Reader rows = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            if (!reader.setLangs(langs)) {
                error = StringUtils.defaultString(reader.getMessage());
            }
            if (!reader.readListFile(rows)) {
                error = StringUtils.defaultString(error) + StringUtils.defaultString(reader.getMessage());
            }
        }
        List<CsvReadHelper.ConceptObject> objects = reader.getConceptObjects() == null
                ? List.of() : reader.getConceptObjects();
        boolean noLabels = !objects.isEmpty() && objects.stream()
                .allMatch(o -> o.getPrefLabels() == null || o.getPrefLabels().isEmpty());
        SKOSXmlDocument document = new SKOSXmlDocument();
        int ignored = 0;
        for (CsvReadHelper.ConceptObject object : objects) {
            SKOSResource resource = toSkosResource(object, document);
            if (resource == null) {
                ignored++;
            } else {
                document.addconcept(resource);
            }
        }
        return new Result(document, document.getConceptList().size(), ignored, noLabels,
                StringUtils.trimToEmpty(error), StringUtils.trimToEmpty(reader.getMessage()));
    }

    private static SKOSResource toSkosResource(CsvReadHelper.ConceptObject object, SKOSXmlDocument document) {
        String uri = StringUtils.trimToEmpty(object.getUri());
        String id = StringUtils.trimToEmpty(object.getIdConcept());
        if (uri.isEmpty() && id.isEmpty()) {
            return null;
        }
        if (uri.isEmpty()) {
            uri = CSV_URI_PREFIX + id;
        }
        SKOSResource resource = new SKOSResource(uri, SKOSProperty.CONCEPT);
        if (!id.isEmpty()) {
            // L'identifiant du candidat est celui de la colonne identifier (sinon, la fin de l'URI).
            document.getEquivalenceUriArkHandle().put(uri, id);
        }
        addLabels(resource, object.getPrefLabels(), SKOSProperty.PREF_LABEL);
        addLabels(resource, object.getAltLabels(), SKOSProperty.ALT_LABEL);
        addLabels(resource, object.getHiddenLabels(), SKOSProperty.HIDDEN_LABEL);
        addNotes(resource, object.getDefinitions(), SKOSProperty.DEFINITION);
        addNotes(resource, object.getScopeNotes(), SKOSProperty.SCOPE_NOTE);
        addNotes(resource, object.getNote(), SKOSProperty.NOTE);
        addNotes(resource, object.getExamples(), SKOSProperty.EXAMPLE);
        addNotes(resource, object.getHistoryNotes(), SKOSProperty.HISTORY_NOTE);
        addNotes(resource, object.getChangeNotes(), SKOSProperty.CHANGE_NOTE);
        addNotes(resource, object.getEditorialNotes(), SKOSProperty.EDITORIAL_NOTE);
        addRelations(resource, object.getBroaders(), SKOSProperty.BROADER);
        addRelations(resource, object.getRelateds(), SKOSProperty.RELATED);
        addMatches(resource, object.getExactMatchs(), SKOSProperty.EXACT_MATCH);
        addMatches(resource, object.getCloseMatchs(), SKOSProperty.CLOSE_MATCH);
        addMatches(resource, object.getBroadMatchs(), SKOSProperty.BROAD_MATCH);
        addMatches(resource, object.getNarrowMatchs(), SKOSProperty.NARROWER_MATCH);
        addMatches(resource, object.getRelatedMatchs(), SKOSProperty.RELATED_MATCH);
        if (StringUtils.isNotBlank(object.getNotation())) {
            resource.addNotation(object.getNotation().trim());
        }
        return resource;
    }

    private static void addLabels(SKOSResource resource, List<CsvReadHelper.Label> labels, int property) {
        for (CsvReadHelper.Label label : nonNull(labels)) {
            if (label != null && StringUtils.isNotBlank(label.getLabel())) {
                resource.addLabel(label.getLabel().trim(), label.getLang(), property);
            }
        }
    }

    private static void addNotes(SKOSResource resource, List<CsvReadHelper.Label> notes, int property) {
        for (CsvReadHelper.Label note : nonNull(notes)) {
            if (note != null && StringUtils.isNotBlank(note.getLabel())) {
                resource.addDocumentation(note.getLabel().trim(), note.getLang(), property);
            }
        }
    }

    private static void addRelations(SKOSResource resource, List<String> uris, int property) {
        for (String target : nonNull(uris)) {
            if (StringUtils.isNotBlank(target)) {
                resource.addRelation("", target.trim(), property);
            }
        }
    }

    private static void addMatches(SKOSResource resource, List<String> uris, int property) {
        for (String target : nonNull(uris)) {
            if (StringUtils.isNotBlank(target)) {
                resource.addMatch(target.trim(), property);
            }
        }
    }

    /**
     * Retire la marque d'ordre des octets (BOM) qu'Excel ajoute en « CSV UTF-8 » : sinon la première
     * colonne s'appelle « \uFEFFURI » et n'est pas reconnue.
     */
    public static byte[] withoutBom(byte[] bytes) {
        if (bytes != null && bytes.length >= 3
                && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB && bytes[2] == (byte) 0xBF) {
            return Arrays.copyOfRange(bytes, 3, bytes.length);
        }
        return bytes;
    }

    private static <T> List<T> nonNull(List<T> list) {
        return list == null ? new ArrayList<>() : list;
    }

    /**
     * @param noLabels vrai si aucune ligne n'a de libellé : le séparateur choisi est probablement faux
     */
    public record Result(SKOSXmlDocument document, int totalConcepts, int ignoredRows, boolean noLabels,
                                String error, String warning) {
    }

}
