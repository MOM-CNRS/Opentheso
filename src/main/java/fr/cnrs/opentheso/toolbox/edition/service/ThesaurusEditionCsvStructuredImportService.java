package fr.cnrs.opentheso.toolbox.edition.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.models.nodes.NodeTree;
import fr.cnrs.opentheso.toolbox.edition.persistence.ThesaurusEditionCsvStructuredImportPersistence;
import fr.cnrs.opentheso.toolbox.model.NewThesaurusFormOptions;
import fr.cnrs.opentheso.toolbox.service.NewThesaurusService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ThesaurusEditionCsvStructuredImportService {

    private final ThesaurusEditionCsvStructuredImportPersistence thesaurusEditionCsvStructuredImportPersistence;
    private final NewThesaurusService newThesaurusService;

    public StructuredLoadResult loadCsvFile(byte[] content, char delimiter) {
        var result = thesaurusEditionCsvStructuredImportPersistence.parse(content, delimiter);
        return new StructuredLoadResult(result.root(), result.totalConcepts(), result.error(), result.isSuccess());
    }

    public StructuredImportOutcome importNewThesaurus(
            String thesaurusName,
            String sourceLang,
            int userId,
            String userName,
            boolean superAdmin,
            Integer projectGroupId,
            NodeTree root
    ) {
        Integer groupId = projectGroupId;
        if (!superAdmin && groupId == null) {
            NewThesaurusFormOptions options = newThesaurusService.loadFormOptions(userId, false);
            if (options.projects().size() == 1) {
                groupId = options.projects().get(0).id();
            }
        }

        var result = thesaurusEditionCsvStructuredImportPersistence.importNewThesaurus(
                thesaurusName,
                StringUtils.defaultIfBlank(sourceLang, "fr"),
                groupId,
                userId,
                userName,
                root
        );

        if (!result.isSuccess()) {
            throw new IllegalStateException(StringUtils.defaultIfBlank(result.message(), I18n.tr("java.svc.importCsvStructureImpossible")));
        }
        return new StructuredImportOutcome(result.thesaurusId(), result.importedConcepts(), result.message());
    }

    public record StructuredLoadResult(NodeTree root, int totalConcepts, String error, boolean success) {
    }

    public record StructuredImportOutcome(String thesaurusId, int importedConcepts, String message) {
    }
}
