package fr.cnrs.opentheso.concept.history;

import fr.cnrs.opentheso.concept.export.service.ConceptSkosExportService;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Concept complet au format SKOS (RDF/XML, sans l'en-tête du thésaurus), pris juste avant sa suppression
 * pour le garder au journal.
 * <p>
 * La lecture se fait dans une transaction à part : un échec de l'export ne doit jamais empêcher
 * ni annuler la suppression, il laisse seulement la trace sans son SKOS.
 */
@Slf4j
@Component
public class ConceptDeletionSnapshot {

    private final ConceptSkosExportService exportService;
    private final TransactionTemplate separateReadOnly;

    @Autowired
    public ConceptDeletionSnapshot(ConceptSkosExportService exportService, PlatformTransactionManager transactionManager) {
        this.exportService = exportService;
        this.separateReadOnly = new TransactionTemplate(transactionManager);
        this.separateReadOnly.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.separateReadOnly.setReadOnly(true);
    }

    /** RDF/XML du concept, ou {@code null} si l'export échoue. */
    public String skos(String thesaurusId, String conceptId) {
        if (StringUtils.isAnyBlank(thesaurusId, conceptId)) {
            return null;
        }
        try {
            return separateReadOnly.execute(status -> {
                try {
                    // Le concept seul : l'en-tête du thésaurus (ConceptScheme et ses concepts de tête) n'apporte rien ici
                    SKOSXmlDocument document = exportService.buildDocument(thesaurusId, List.of(conceptId), null);
                    document.setConceptScheme(null);
                    byte[] content = exportService.serialize(document, thesaurusId, List.of(conceptId), "rdf").content();
                    return content == null ? null : new String(content, StandardCharsets.UTF_8);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        } catch (RuntimeException e) {
            log.warn("Export SKOS du concept {} ({}) impossible avant sa suppression : {}", conceptId, thesaurusId, e.getMessage());
            return null;
        }
    }
}
