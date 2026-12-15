package fr.cnrs.opentheso.concept.io.rdf;

import fr.cnrs.opentheso.entites.Preferences;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.skos.imports.SkosConceptImportOperations;
import fr.cnrs.opentheso.toolbox.edition.io.skos.ThesaurusEditionSkosImportEngine;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class ConceptSkosImportPersistence {

    private final ThesaurusEditionSkosImportEngine thesaurusEditionSkosImportEngine;
    private final SkosConceptImportOperations skosConceptImportOperations;

    public void configureImport(String dateFormat, int userId, int groupId, String sourceLang, Preferences preferences) {
        thesaurusEditionSkosImportEngine.setInfos(dateFormat, userId, groupId, sourceLang);
        thesaurusEditionSkosImportEngine.setNodePreference(preferences);
        // Même chemin que l'import candidat legacy (insertConcept, pas la procédure SQL).
        skosConceptImportOperations.configureImport(dateFormat, userId, groupId, sourceLang, preferences);
    }

    /**
     * Import ponctuel dans un thésaurus existant : identifiants locaux tirés des URI, jamais l'ARK / Handle /
     * DOI de la source (ils appartiennent au thésaurus d'origine).
     */
    public void useLocalIdentifiers() {
        thesaurusEditionSkosImportEngine.setSelectedIdentifier(null);
        thesaurusEditionSkosImportEngine.setPrefixHandle(null);
        thesaurusEditionSkosImportEngine.setPrefixDoi(null);
    }

    public String resolveConceptId(SKOSResource resource) {
        return thesaurusEditionSkosImportEngine.resolveConceptId(resource);
    }

    public String resolveTargetId(String uri) {
        return thesaurusEditionSkosImportEngine.resolveTargetId(uri);
    }

    public void setImportDocument(SKOSXmlDocument document) {
        thesaurusEditionSkosImportEngine.setRdf4jThesaurus(document);
        skosConceptImportOperations.setImportDocument(document);
    }

    /** @return false si le candidat existait déjà (même identifiant) et n'a pas été créé */
    public boolean importCandidate(SKOSResource resource, String thesaurusId) throws IOException {
        return skosConceptImportOperations.importCandidateConcept(resource, thesaurusId);
    }

    public void importConcept(SKOSResource resource, String thesaurusId, boolean asCandidate) throws IOException {
        if (asCandidate) {
            skosConceptImportOperations.importCandidateConcept(resource, thesaurusId);
            return;
        }
        thesaurusEditionSkosImportEngine.importConcept(resource, thesaurusId, false);
    }
}
