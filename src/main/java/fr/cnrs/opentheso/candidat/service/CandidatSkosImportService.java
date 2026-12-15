package fr.cnrs.opentheso.candidat.service;

import fr.cnrs.opentheso.concept.io.service.ImportIdentifiers;
import fr.cnrs.opentheso.concept.io.csv.CsvListSkosReader;
import fr.cnrs.opentheso.concept.io.rdf.ConceptSkosRdfImportEngine;
import fr.cnrs.opentheso.models.skosapi.SKOSLabel;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.shared.session.ThesaurusPreferencesProvider;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;

/**
 * Import de candidats depuis un fichier SKOS (RDF/XML, JSON-LD, Turtle, RDF/JSON) ou CSV.
 * Le CSV (format de l'import en liste de la fiche concept) est d'abord converti en document SKOS
 * ({@link CsvListSkosReader}) : les deux formats suivent ensuite le même chemin d'import.
 */
@Service
@RequiredArgsConstructor
public class CandidatSkosImportService {

    private final ConceptSkosRdfImportEngine conceptSkosRdfImportEngine;
    private final ThesaurusPreferencesProvider thesaurusPreferencesProvider;
    private final ImportIdentifiers candidatImportIdentifiers;

    public SkosLoadResult loadSkosFile(InputStream inputStream, int typeImport, String selectedLang, StringBuilder errorBuffer) throws IOException {
        String lang = StringUtils.isBlank(selectedLang) ? "fr" : selectedLang;
        var document = conceptSkosRdfImportEngine.readSkos(inputStream, resolveFormat(typeImport), lang, errorBuffer);
        return new SkosLoadResult(
                document,
                document.getTitle(),
                document.getConceptList() == null ? 0 : document.getConceptList().size()
        );
    }

    /**
     * Lit un CSV « liste de concepts » (même format que l'import en liste de la fiche concept)
     * et le convertit en document SKOS.
     */
    public CsvListSkosReader.Result loadCsvFile(byte[] bytes, char delimiter) throws IOException {
        return CsvListSkosReader.read(bytes, delimiter);
    }

    /** Aperçu avant import : liens internes, vers l'existant, introuvables ; identifiants déjà présents. */
    public ImportIdentifiers.Plan planImport(SKOSXmlDocument document, String thesaurusId, boolean generateIds) {
        return candidatImportIdentifiers.plan(document, thesaurusId, generateIds);
    }

    /**
     * Crée les candidats du document dans le thésaurus (statut « en attente »).
     * Les liens vers un identifiant introuvable sont ignorés. Avec generateIds, chaque concept du fichier reçoit
     * un nouvel identifiant ; sinon l'identifiant du fichier est gardé et un concept déjà présent n'est pas recréé
     * (compté dans skipped).
     */
    public ImportResult importCandidates(SKOSXmlDocument document, String thesaurusId, int userId, String sourceLang,
                                         boolean generateIds) throws IOException {
        var concepts = document == null ? null : document.getConceptList();
        if (concepts == null || concepts.isEmpty()) {
            return new ImportResult(0, 0);
        }
        var preferences = thesaurusPreferencesProvider.findPreferences(thesaurusId)
                .orElseThrow(() -> new IOException("Préférences du thésaurus introuvables"));
        candidatImportIdentifiers.prepare(document, thesaurusId, generateIds);
        conceptSkosRdfImportEngine.configureImport("yyyy-MM-dd", userId, -1, sourceLang, preferences);
        conceptSkosRdfImportEngine.setImportDocument(document);
        int created = 0;
        int skipped = 0;
        for (SKOSResource resource : concepts) {
            if (conceptSkosRdfImportEngine.importCandidate(resource, thesaurusId)) {
                created++;
            } else {
                skipped++;
            }
        }
        return new ImportResult(created, skipped);
    }

    /** Libellé préféré d'une ressource, de préférence dans la langue demandée. */
    public static String preferredLabel(SKOSResource resource, String lang) {
        if (resource == null || resource.getLabelsList() == null) {
            return "";
        }
        String any = "";
        for (SKOSLabel label : resource.getLabelsList()) {
            if (label.getProperty() != SKOSProperty.PREF_LABEL || StringUtils.isBlank(label.getLabel())) {
                continue;
            }
            if (StringUtils.equalsIgnoreCase(label.getLanguage(), lang)) {
                return label.getLabel();
            }
            if (any.isEmpty()) {
                any = label.getLabel();
            }
        }
        return any;
    }

    private RDFFormat resolveFormat(int typeImport) {
        return switch (typeImport) {
            case 1 -> RDFFormat.JSONLD;
            case 2 -> RDFFormat.TURTLE;
            case 3 -> RDFFormat.RDFJSON;
            default -> RDFFormat.RDFXML;
        };
    }

    public record SkosLoadResult(SKOSXmlDocument document, String uri, int totalConcepts) {
    }

    public record ImportResult(int created, int skipped) {
    }

    @FunctionalInterface
    public interface ProgressCallback {
        void onProgress(int current, int total);
    }
}
