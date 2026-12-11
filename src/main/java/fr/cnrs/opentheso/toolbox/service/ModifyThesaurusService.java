package fr.cnrs.opentheso.toolbox.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.entites.Preferences;
import fr.cnrs.opentheso.entites.ThesaurusDcTerm;
import fr.cnrs.opentheso.shared.model.ThesaurusDomains;
import fr.cnrs.opentheso.models.concept.DCMIResource;
import fr.cnrs.opentheso.models.thesaurus.Thesaurus;
import fr.cnrs.opentheso.repositories.TermRepository;
import fr.cnrs.opentheso.repositories.ThesaurusDcTermRepository;
import fr.cnrs.opentheso.toolbox.persistence.ThesaurusIdentifierPersistence;
import fr.cnrs.opentheso.toolbox.persistence.ThesaurusLifecyclePersistence;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxPreferencePersistence;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxThesaurusArkPersistence;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxThesaurusPersistence;
import fr.cnrs.opentheso.shared.repository.EditionQueryRepository;
import fr.cnrs.opentheso.shared.repository.ThesaurusSettingsQueryRepository;
import fr.cnrs.opentheso.shared.repository.projection.EditionCollectionRow;
import fr.cnrs.opentheso.toolbox.exception.InvalidToolboxDataException;
import fr.cnrs.opentheso.toolbox.mapper.ToolboxMapper;
import fr.cnrs.opentheso.toolbox.model.EditionCollectionNode;
import fr.cnrs.opentheso.toolbox.model.EditionMetadata;
import fr.cnrs.opentheso.toolbox.model.EditionThesaurusDetails;
import fr.cnrs.opentheso.toolbox.model.EditionThesaurusLanguage;
import fr.cnrs.opentheso.toolbox.model.LanguageOption;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.primefaces.model.DefaultTreeNode;
import org.primefaces.model.TreeNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModifyThesaurusService {

    private final EditionQueryRepository editionQueryRepository;
    private final ThesaurusSettingsQueryRepository thesaurusSettingsQueryRepository;
    private final ToolboxPreferencePersistence toolboxPreferencePersistence;
    private final ToolboxThesaurusPersistence toolboxThesaurusPersistence;
    private final ToolboxThesaurusArkPersistence toolboxThesaurusArkPersistence;
    private final ThesaurusLifecyclePersistence thesaurusLifecyclePersistence;
    private final ThesaurusDcTermRepository thesaurusDcTermRepository;
    private final TermRepository termRepository;
    private final ThesaurusIdentifierPersistence thesaurusIdentifierPersistence;

    private static final java.util.regex.Pattern THESAURUS_ID = java.util.regex.Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]{0,63}");

    @Value("${settings.workLanguage:fr}")
    private String workLanguage;

    @Transactional(readOnly = true)
    public EditionThesaurusDetails loadDetails(String thesaurusId) {
        return editionQueryRepository.findThesaurusDetails(thesaurusId, workLanguage)
                .map(ToolboxMapper::toThesaurusDetails)
                .orElseThrow(() -> new InvalidToolboxDataException(I18n.tr("java.svc.thesaurusIntrouvable")));
    }

    @Transactional(readOnly = true)
    public List<EditionThesaurusLanguage> loadLanguages(String thesaurusId) {
        String sourceLang = toolboxPreferencePersistence.getWorkLanguage(thesaurusId);
        String lang = StringUtils.isBlank(sourceLang) ? workLanguage : sourceLang;
        return thesaurusSettingsQueryRepository.findUsedLanguages(thesaurusId, lang).stream()
                .map(ToolboxMapper::toEditionLanguage)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LanguageOption> loadAllLanguages() {
        return editionQueryRepository.findAllLanguages().stream()
                .map(ToolboxMapper::toLanguageOption)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EditionMetadata> loadMetadata(String thesaurusId) {
        List<EditionMetadata> loaded = thesaurusDcTermRepository.findAllByIdThesaurus(thesaurusId).stream()
                .map(term -> {
                    EditionMetadata metadata = new EditionMetadata();
                    metadata.setId(term.getId().intValue());
                    metadata.setName(term.getName());
                    metadata.setValue(term.getValue());
                    metadata.setLanguage(term.getLanguage());
                    metadata.setType(term.getDataType());
                    return metadata;
                })
                .toList();
        return dedupeSingularEditionMetadata(loaded);
    }

    /**
     * Une seule ligne pour created/modified (valeur la plus récente), pour éviter les doublons DC.
     */
    static List<EditionMetadata> dedupeSingularEditionMetadata(List<EditionMetadata> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        Map<String, EditionMetadata> singularBest = new LinkedHashMap<>();
        List<EditionMetadata> others = new ArrayList<>();
        for (EditionMetadata item : items) {
            String name = item.getName() == null ? "" : item.getName().trim().toLowerCase();
            if ("created".equals(name) || "modified".equals(name)) {
                EditionMetadata previous = singularBest.get(name);
                if (previous == null || isNewerDcDate(item.getValue(), previous.getValue())) {
                    singularBest.put(name, item);
                }
            } else {
                others.add(item);
            }
        }
        List<EditionMetadata> result = new ArrayList<>(others.size() + singularBest.size());
        result.addAll(others);
        result.addAll(singularBest.values());
        return result;
    }

    private static boolean isNewerDcDate(String candidate, String current) {
        if (StringUtils.isBlank(candidate)) {
            return false;
        }
        if (StringUtils.isBlank(current)) {
            return true;
        }
        try {
            return java.time.Instant.parse(normalizeDcDate(candidate))
                    .isAfter(java.time.Instant.parse(normalizeDcDate(current)));
        } catch (Exception ignored) {
            return candidate.compareTo(current) > 0;
        }
    }

    private static String normalizeDcDate(String value) {
        String trimmed = value.trim();
        if (trimmed.length() == 10) {
            return trimmed + "T00:00:00Z";
        }
        if (trimmed.endsWith("Z") || trimmed.contains("+") || trimmed.matches(".*[+-]\\d{2}:\\d{2}$")) {
            return trimmed;
        }
        return trimmed + "Z";
    }

    public List<String> loadDcmiResources() {
        return new DCMIResource().getAllResources();
    }

    public List<String> loadDcmiTypes() {
        return new DCMIResource().getAllTypes();
    }

    @Transactional(readOnly = true)
    public TreeNode<EditionCollectionNode> loadCollectionTree(String thesaurusId) {
        String sourceLang = toolboxPreferencePersistence.getWorkLanguage(thesaurusId);
        String lang = StringUtils.isBlank(sourceLang) ? workLanguage : sourceLang;
        List<EditionCollectionRow> rows = editionQueryRepository.findCollections(thesaurusId, lang);
        return buildCollectionTree(rows);
    }

    @Transactional
    public void changeSourceLanguage(String thesaurusId, String languageCode) {
        if (StringUtils.isBlank(languageCode)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.langueSourceEstObligatoire"));
        }
        if (!toolboxPreferencePersistence.setWorkLanguage(languageCode, thesaurusId)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.erreurPendantModificationLangueSource"));
        }
    }

    @Transactional
    public void changeIdentifier(String currentId, String requestedId) {
        String next = fr.cnrs.opentheso.utils.StringUtils.convertString(StringUtils.trimToEmpty(requestedId));
        if (StringUtils.isBlank(next)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.identifiantThesaurusEstObligatoire"));
        }
        if (next.equals(currentId)) {
            return;
        }
        if (!THESAURUS_ID.matcher(next).matches()) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.identifiantNePeutContenirQueLettres"));
        }
        if (!thesaurusIdentifierPersistence.changeIdentifier(currentId, next)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.thesaurusPorteDejaCetIdentifiant"));
        }
    }

    @Transactional
    public void changeVisibility(String thesaurusId, boolean privateThesaurus) {
        toolboxThesaurusPersistence.setVisibility(thesaurusId, privateThesaurus);
    }

    @Transactional(readOnly = true)
    public boolean isMasterThesaurus(String thesaurusId) {
        return toolboxPreferencePersistence.isMaster(thesaurusId);
    }

    @Transactional
    public void updateMasterRole(String thesaurusId, boolean master) {
        if (StringUtils.isBlank(thesaurusId)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.thesaurusIntrouvable"));
        }
        toolboxPreferencePersistence.updateMasterRole(thesaurusId, master);
    }

    @Transactional(readOnly = true)
    public Preferences loadPreferences(String thesaurusId) {
        return toolboxPreferencePersistence.findPreferences(thesaurusId);
    }

    @Transactional
    public void updateMasterLink(
            String thesaurusId,
            String masterServerUrl,
            String masterThesaurusId,
            String masterApiKey
    ) {
        if (StringUtils.isBlank(thesaurusId)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.thesaurusIntrouvable"));
        }
        toolboxPreferencePersistence.updateMasterLink(
                thesaurusId, masterServerUrl, masterThesaurusId, masterApiKey);
    }

    @Transactional
    public String generateArkId(String thesaurusId) {
        return toolboxThesaurusArkPersistence.generateArkIdForThesaurus(thesaurusId);
    }

    @Transactional
    public String changeThesaurusId(String currentId, String newId) {
        if (StringUtils.isBlank(newId)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.nouvelIdentifiantEstObligatoire"));
        }
        if (!thesaurusLifecyclePersistence.changeThesaurusId(currentId, newId)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.erreurChangementIdentifiantVerifiezQueIdentifiant"));
        }
        return newId;
    }

    @Transactional
    public void addLanguage(String thesaurusId, String title, String languageCode, String creatorName) {
        if (StringUtils.isBlank(title)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.labelEstObligatoire2"));
        }
        if (StringUtils.isBlank(languageCode)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.langueEstObligatoire"));
        }
        Thesaurus thesaurus = new Thesaurus();
        thesaurus.setCreator(creatorName);
        thesaurus.setContributor(creatorName);
        thesaurus.setId_thesaurus(thesaurusId);
        thesaurus.setTitle(title);
        thesaurus.setLanguage(languageCode);
        toolboxThesaurusPersistence.addTranslation(thesaurus);
    }

    /** Domaine du thésaurus par langue (code en minuscules) : lignes DC « subject », sinon l'ancien champ des libellés. */
    @Transactional(readOnly = true)
    public Map<String, String> loadSubjects(String thesaurusId, String sourceLang) {
        Map<String, String> domains = ThesaurusDomains.byLanguage(
                thesaurusDcTermRepository.findAllByIdThesaurus(thesaurusId), sourceLang);
        return domains.isEmpty() ? toolboxThesaurusPersistence.findSubjects(thesaurusId) : domains;
    }

    /** Recopie le domaine de chaque langue (lignes DC « subject ») dans le champ subject des libellés. */
    private void syncLabelSubjects(String thesaurusId, String sourceLang) {
        toolboxThesaurusPersistence.updateSubjects(thesaurusId, ThesaurusDomains.byLanguage(
                thesaurusDcTermRepository.findAllByIdThesaurus(thesaurusId), sourceLang));
    }

    /**
     * Domaine du thésaurus, un par langue. Seules les langues dont le domaine change sont réécrites : leurs entrées
     * « subject » sont remplacées par la nouvelle, ou supprimées si le champ est vidé. Les autres langues, et les
     * sujets qui sont des adresses web, restent tels quels.
     *
     * @param wanted domaine par code de langue ; une langue absente n'est pas touchée
     */
    @Transactional
    public void changeSubjects(String thesaurusId, Map<String, String> wanted, String sourceLang) {
        List<ThesaurusDcTerm> terms = thesaurusDcTermRepository.findAllByIdThesaurus(thesaurusId);
        Map<String, String> current = ThesaurusDomains.byLanguage(terms, sourceLang);
        boolean changed = false;
        for (var entry : wanted.entrySet()) {
            String lang = ThesaurusDomains.langKey(entry.getKey());
            String value = ThesaurusDomains.clean(entry.getValue());
            if (lang.isEmpty() || value.equals(current.getOrDefault(lang, ""))) {
                continue;
            }
            terms.stream()
                    .filter(ThesaurusDomains::isDomain)
                    .filter(term -> lang.equals(ThesaurusDomains.langOf(term, sourceLang)))
                    .forEach(term -> thesaurusDcTermRepository.deleteDcElementThesaurus(term.getId().intValue(), thesaurusId));
            if (!value.isEmpty()) {
                thesaurusDcTermRepository.save(ThesaurusDcTerm.builder()
                        .idThesaurus(thesaurusId)
                        .name(fr.cnrs.opentheso.models.concept.DCMIResource.SUBJECT)
                        .value(value)
                        .language(lang)
                        .build());
            }
            changed = true;
        }
        if (changed) {
            syncLabelSubjects(thesaurusId, sourceLang);
        }
    }

    @Transactional
    public void updateLanguages(
            String thesaurusId,
            String principal,
            List<String> languages,
            String title,
            String creatorName
    ) {
        updateLanguages(thesaurusId, principal, languages, title, creatorName, Map.of());
    }

    @Transactional
    public void updateLanguages(
            String thesaurusId,
            String principal,
            List<String> languages,
            String title,
            String creatorName,
            Map<String, String> titlesByLanguage
    ) {
        if (StringUtils.isBlank(title)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.labelEstObligatoire2"));
        }
        String source = StringUtils.trimToEmpty(principal);
        if (StringUtils.isBlank(source)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.languePrincipaleEstObligatoire"));
        }
        LinkedHashSet<String> desired = new LinkedHashSet<>();
        if (languages != null) {
            for (String language : languages) {
                if (StringUtils.isNotBlank(language)) {
                    desired.add(language.trim());
                }
            }
        }
        if (desired.stream().noneMatch(language -> language.equalsIgnoreCase(source))) {
            desired.add(source);
        }
        List<String> current = toolboxThesaurusPersistence.listLanguageCodes(thesaurusId);
        for (String language : desired) {
            String languageTitle = titleForLanguage(language, source, title, titlesByLanguage);
            boolean present = current.stream().anyMatch(existing -> existing.equalsIgnoreCase(language));
            if (!present) {
                addLanguage(thesaurusId, languageTitle, language, creatorName);
            } else if (!language.equalsIgnoreCase(source) && hasOwnTitle(language, titlesByLanguage)) {
                updateLanguage(thesaurusId, language, languageTitle, creatorName);
            }
        }
        for (String language : current) {
            boolean keep = desired.stream().anyMatch(wanted -> wanted.equalsIgnoreCase(language));
            if (keep || language.equalsIgnoreCase(source)) {
                continue;
            }
            if (termRepository.existsByIdThesaurusAndLang(thesaurusId, language)) {
                throw new InvalidToolboxDataException(
                        I18n.tr("java.svc.impossibleRetirerLangueTermesUtilisent", language)
                );
            }
            deleteLanguage(thesaurusId, language);
        }
        updateLanguage(thesaurusId, source, title.trim(), creatorName);
        changeSourceLanguage(thesaurusId, source);
    }

    private String titleForLanguage(
            String language,
            String principal,
            String principalTitle,
            Map<String, String> titlesByLanguage
    ) {
        if (language.equalsIgnoreCase(principal) || titlesByLanguage == null) {
            return principalTitle.trim();
        }
        for (var entry : titlesByLanguage.entrySet()) {
            if (entry.getKey() != null
                    && entry.getKey().equalsIgnoreCase(language)
                    && StringUtils.isNotBlank(entry.getValue())) {
                return entry.getValue().trim();
            }
        }
        return principalTitle.trim();
    }

    private boolean hasOwnTitle(String language, Map<String, String> titlesByLanguage) {
        if (titlesByLanguage == null) {
            return false;
        }
        for (var entry : titlesByLanguage.entrySet()) {
            if (entry.getKey() != null
                    && entry.getKey().equalsIgnoreCase(language)
                    && StringUtils.isNotBlank(entry.getValue())) {
                return true;
            }
        }
        return false;
    }

    @Transactional
    public void updateLanguage(String thesaurusId, String languageCode, String title, String creatorName) {
        if (StringUtils.isBlank(title)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.labelEstObligatoire2"));
        }
        Thesaurus thesaurus = new Thesaurus();
        thesaurus.setCreator(creatorName);
        thesaurus.setContributor(creatorName);
        thesaurus.setId_thesaurus(thesaurusId);
        thesaurus.setTitle(title);
        thesaurus.setLanguage(languageCode);
        if (!toolboxThesaurusPersistence.updateTranslation(thesaurus)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.erreurPendantModification"));
        }
    }

    @Transactional
    public void deleteLanguage(String thesaurusId, String languageCode) {
        if (StringUtils.isBlank(languageCode)) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.pasLangueSelectionnee"));
        }
        toolboxThesaurusPersistence.deleteTranslation(thesaurusId, languageCode);
    }

    @Transactional
    public void saveMetadata(String thesaurusId, EditionMetadata metadata) {
        if (StringUtils.isBlank(metadata.getValue())) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.valeurEstObligatoire2"));
        }
        if (metadata.getId() == -1) {
            try {
                var saved = thesaurusDcTermRepository.save(ThesaurusDcTerm.builder()
                        .idThesaurus(thesaurusId)
                        .name(metadata.getName())
                        .value(metadata.getValue())
                        .language(metadata.getLanguage())
                        .dataType(metadata.getType())
                        .build());
                metadata.setId(saved.getId().intValue());
            } catch (DataIntegrityViolationException e) {
                log.debug("DC Term déjà existant, insertion ignorée : {} {} {}", thesaurusId, metadata.getName(), metadata.getValue());
            }
            if (ThesaurusDomains.isSubjectName(metadata.getName())) {
                syncLabelSubjects(thesaurusId, toolboxPreferencePersistence.getWorkLanguage(thesaurusId));
            }
            return;
        }
        var existing = thesaurusDcTermRepository.findById(metadata.getId());
        if (existing.isEmpty()) {
            throw new InvalidToolboxDataException(I18n.tr("java.svc.metadonneeIntrouvable"));
        }
        var entity = existing.get();
        boolean touchesSubject = ThesaurusDomains.isSubjectName(entity.getName()) || ThesaurusDomains.isSubjectName(metadata.getName());
        entity.setName(metadata.getName());
        entity.setLanguage(metadata.getLanguage());
        entity.setValue(metadata.getValue());
        entity.setDataType(metadata.getType());
        try {
            thesaurusDcTermRepository.save(entity);
        } catch (DataIntegrityViolationException e) {
            log.debug("DC Term déjà existant, mise à jour ignorée : {} {} {}", thesaurusId, metadata.getName(), metadata.getValue());
        }
        if (touchesSubject) {
            syncLabelSubjects(thesaurusId, toolboxPreferencePersistence.getWorkLanguage(thesaurusId));
        }
    }

    @Transactional
    public void deleteMetadata(String thesaurusId, int metadataId) {
        boolean subject = thesaurusDcTermRepository.findById(metadataId).map(term -> ThesaurusDomains.isSubjectName(term.getName())).orElse(false);
        thesaurusDcTermRepository.deleteDcElementThesaurus(metadataId, thesaurusId);
        if (subject) {
            syncLabelSubjects(thesaurusId, toolboxPreferencePersistence.getWorkLanguage(thesaurusId));
        }
    }

    @Transactional
    public void updateCollectionsVisibility(String thesaurusId, List<String> groupIds, boolean isPrivate) {
        editionQueryRepository.updateCollectionsVisibility(thesaurusId, groupIds, isPrivate);
    }

    TreeNode<EditionCollectionNode> buildCollectionTree(List<EditionCollectionRow> rows) {
        Map<String, EditionCollectionNode> nodesById = new LinkedHashMap<>();
        Map<String, List<String>> childrenByParent = new HashMap<>();

        for (EditionCollectionRow row : rows) {
            EditionCollectionNode node = new EditionCollectionNode();
            node.setId(row.id());
            node.setLabel(row.label());
            node.setPrivateCollection(row.privateCollection());
            nodesById.put(row.id(), node);
            if (row.parentId() != null) {
                childrenByParent.computeIfAbsent(row.parentId(), key -> new ArrayList<>()).add(row.id());
            }
        }

        TreeNode<EditionCollectionNode> root = new DefaultTreeNode<>(null, null);
        Set<String> visited = new HashSet<>();
        for (EditionCollectionRow row : rows) {
            if (row.parentId() == null) {
                appendCollectionNode(root, row.id(), nodesById, childrenByParent, visited);
            }
        }
        return root;
    }

    private void appendCollectionNode(
            TreeNode<EditionCollectionNode> parent,
            String nodeId,
            Map<String, EditionCollectionNode> nodesById,
            Map<String, List<String>> childrenByParent,
            Set<String> visited
    ) {
        if (!visited.add(nodeId)) {
            log.warn("Cycle détecté dans l'arbre des collections au nœud {}", nodeId);
            return;
        }
        EditionCollectionNode data = nodesById.get(nodeId);
        if (data == null) {
            return;
        }
        TreeNode<EditionCollectionNode> treeNode = new DefaultTreeNode<>(data, parent);
        for (String childId : childrenByParent.getOrDefault(nodeId, List.of())) {
            appendCollectionNode(treeNode, childId, nodesById, childrenByParent, visited);
        }
    }
}
