package fr.cnrs.opentheso.toolbox.edition.io.skos;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.entites.ConceptGroup;
import fr.cnrs.opentheso.entites.ConceptGroupConcept;
import fr.cnrs.opentheso.entites.ConceptGroupLabelHistorique;
import fr.cnrs.opentheso.entites.ExternalResource;
import fr.cnrs.opentheso.entites.Note;
import fr.cnrs.opentheso.entites.Preferences;
import fr.cnrs.opentheso.entites.RelationGroup;
import fr.cnrs.opentheso.entites.ThesaurusDcTerm;
import fr.cnrs.opentheso.entites.ThesaurusLabel;
import fr.cnrs.opentheso.entites.UserGroupThesaurus;
import fr.cnrs.opentheso.models.group.ConceptGroupLabel;
import fr.cnrs.opentheso.models.nodes.DcElement;
import fr.cnrs.opentheso.models.nodes.NodeImage;
import fr.cnrs.opentheso.models.skosapi.SKOSAgent;
import fr.cnrs.opentheso.models.skosapi.SKOSDate;
import fr.cnrs.opentheso.models.skosapi.SKOSDocumentation;
import fr.cnrs.opentheso.shared.persistence.SkosNoteSourceImporter;
import fr.cnrs.opentheso.models.skosapi.SKOSGPSCoordinates;
import fr.cnrs.opentheso.models.skosapi.SKOSLabel;
import fr.cnrs.opentheso.models.skosapi.SKOSMatch;
import fr.cnrs.opentheso.models.skosapi.SKOSNotation;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSRelation;
import fr.cnrs.opentheso.models.skosapi.SKOSReplaces;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.models.thesaurus.Thesaurus;
import fr.cnrs.opentheso.repositories.ConceptFacetRepository;
import fr.cnrs.opentheso.repositories.ConceptReplacedByRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupConceptRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupLabelHistoriqueRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupLabelRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupRepository;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.repositories.ExternalResourcesRepository;
import fr.cnrs.opentheso.repositories.ImagesRepository;
import fr.cnrs.opentheso.repositories.NoteRepository;
import fr.cnrs.opentheso.repositories.PreferencesRepository;
import fr.cnrs.opentheso.repositories.RelationGroupRepository;
import fr.cnrs.opentheso.repositories.ThesaurusDcTermRepository;
import fr.cnrs.opentheso.repositories.ThesaurusLabelRepository;
import fr.cnrs.opentheso.repositories.UserGroupThesaurusRepository;
import fr.cnrs.opentheso.shared.model.ThesaurusDomains;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxPreferencePersistence;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxThesaurusPersistence;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.springframework.stereotype.Component;

import fr.cnrs.opentheso.shared.time.Dates;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

@Data
@Slf4j
@Component
@RequiredArgsConstructor
public class ThesaurusEditionSkosImportEngine {

    private static final String SEPERATEUR = "##";
    private static final String SOUS_SEPERATEUR = "@@";
    private static final String ARK_MARKER = "ark:/";
    private static final String IDENTIFIER_HANDLE = "handle";
    private static final String NOTE_DEFINITION = "definition";
    private static final String NOTE_SCOPE = "scopeNote";
    private static final String NOTE_EXAMPLE = "example";
    private static final String NOTE_HISTORY = "historyNote";
    private static final String NOTE_EDITORIAL = "editorialNote";
    private static final String NOTE_CHANGE = "changeNote";
    private static final String NOTE_GENERIC = "note";

    private final ToolboxThesaurusPersistence toolboxThesaurusPersistence;
    private final ToolboxPreferencePersistence toolboxPreferencePersistence;
    private final PreferencesRepository preferencesRepository;
    private final ThesaurusLabelRepository thesaurusLabelRepository;
    private final ThesaurusDcTermRepository thesaurusDcTermRepository;
    private final UserGroupThesaurusRepository userGroupThesaurusRepository;
    private final ConceptRepository conceptRepository;
    private final ConceptFacetRepository conceptFacetRepository;
    private final ExternalResourcesRepository externalResourcesRepository;
    private final ImagesRepository imagesRepository;
    private final ConceptGroupRepository conceptGroupRepository;
    private final ConceptGroupConceptRepository conceptGroupConceptRepository;
    private final ConceptGroupLabelRepository conceptGroupLabelRepository;
    private final ConceptGroupLabelHistoriqueRepository conceptGroupLabelHistoriqueRepository;
    private final RelationGroupRepository relationGroupRepository;
    private final NoteRepository noteRepository;
    private final SkosNoteSourceImporter skosNoteSourceImporter;
    private final ConceptReplacedByRepository conceptReplacedByRepository;


    private int idUser;
    private int idGroupUser;
    private final Set<String> idLangsFound = new HashSet<>();
    private Set<String> hasTopConcceptList = new HashSet<>();
    private String langueSource;
    private String formatDate;
    private String selectedIdentifier;
    private String prefixHandle;
    private String prefixDoi;
    private Preferences nodePreference;
    private StringBuilder message = new StringBuilder();
    private HashMap<String, String> memberHashMap = new HashMap<>();
    // Ensembles : un même lien peut être déclaré plusieurs fois (subGroup + superGroup, member répété)
    private final Set<GroupLink> pendingGroupConcepts = new LinkedHashSet<>();
    private final Set<GroupLink> pendingSubGroups = new LinkedHashSet<>();
    private SKOSXmlDocument skosXmlDocument;
    private SkosResourceIndex resourceIndex = new SkosResourceIndex(null, this::getIdFromUri);
    /** Vrai seulement quand l'import crée le thésaurus : ses préférences peuvent alors être initialisées. */
    private boolean creatingThesaurus;
    private DateTimeFormatter dateFormatter;
    boolean isFirst = true;
    /** Rôle à appliquer à l'import (false = esclave par défaut). */
    private boolean importAsMaster;


    public void setInfos(String formatDate, int idUser, int idGroupUser, String langueSource) {
        this.formatDate = formatDate;
        this.idUser = idUser;
        this.idGroupUser = idGroupUser;
        this.langueSource = langueSource;
        this.isFirst = true;
        this.idLangsFound.clear();
        this.hasTopConcceptList.clear();
        this.memberHashMap.clear();
        this.pendingGroupConcepts.clear();
        this.pendingSubGroups.clear();
        this.creatingThesaurus = false;
        this.message = new StringBuilder();
        this.dateFormatter = DateTimeFormatter.ofPattern(StringUtils.defaultIfBlank(formatDate, "yyyy-MM-dd"));
        this.importAsMaster = false;
    }

    public String addThesaurus() {

        SKOSResource conceptScheme = skosXmlDocument.getConceptScheme();
        if (conceptScheme == null) {
            message.append(I18n.tr("java.svc.erreurSkosManqueBaliseConceptsheme"));
            return null;
        }

        var duplicateGroupId = resourceIndex.duplicateGroupId();
        if (duplicateGroupId.isPresent()) {
            message.append(I18n.tr("java.svc.erreurSkosPlusieursCollectionsOntMeme"))
                    .append(duplicateGroupId.get());
            return null;
        }
        creatingThesaurus = true;

        Thesaurus thesaurus = conceptScheme.getThesaurus();
        applyConceptSchemeAgents(conceptScheme, thesaurus);

        String idTheso1;
        langueSource = StringUtils.defaultIfBlank(normalizeLangCode(langueSource), "fr");
        if (thesaurus.getLanguage() == null) {
            thesaurus.setLanguage(langueSource);
        }
        if ((idTheso1 = toolboxThesaurusPersistence.createThesaurusId()) == null) {
            message.append(I18n.tr("java.svc.erreurLorsCreationThesaurus"));
            return null;
        }

        // Titre initial : prefLabel source, puis dcterms:title, puis défaut
        String dctermsTitle = StringUtils.trimToNull(thesaurus.getTitle());
        if (looksLikeUri(dctermsTitle)) {
            dctermsTitle = null;
            thesaurus.setTitle(null);
        }
        String displayTitle = resolveImportDisplayTitle(conceptScheme, dctermsTitle, idTheso1);
        thesaurus.setId_thesaurus(idTheso1);
        thesaurus.setTitle(displayTitle);

        persistConceptSchemeDcTerms(idTheso1);
        displayTitle = persistConceptSchemeTitles(thesaurus, displayTitle);
        toolboxThesaurusPersistence.updateSubjects(idTheso1, ThesaurusDomains.byLanguage(
                thesaurusDcTermRepository.findAllByIdThesaurus(idTheso1), langueSource));

        // ajouter le thésaurus dans le group de l'utilisateur
        if (idGroupUser != -1) { // si le groupeUser = - 1, c'est le cas d'un SuperAdmin, alors on n'intègre pas le thésaurus dans un groupUser
            var userGroupThesaurus = UserGroupThesaurus.builder().idThesaurus(thesaurus.getId_thesaurus()).idGroup(idGroupUser).build();
            userGroupThesaurusRepository.save(userGroupThesaurus);
        }

        for (SKOSRelation relation : skosXmlDocument.getConceptScheme().getRelationsList()) {
            if (relation.getProperty() == SKOSProperty.HAS_TOP_CONCEPT) {
                hasTopConcceptList.add(relation.getTargetUri());
            }
        }
        String preferredTitle = displayTitle;
        if (nodePreference != null && StringUtils.isNotBlank(nodePreference.getPreferredName())) {
            preferredTitle = nodePreference.getPreferredName();
        }
        initPreferencesThesaurus(idTheso1, preferredTitle);
        restoreThesaurusArk(conceptScheme, idTheso1);
        captureMasterLinkFromConceptScheme(conceptScheme, idTheso1);
        return idTheso1;
    }

    private void applyConceptSchemeAgents(SKOSResource conceptScheme, Thesaurus thesaurus) {
        String creator = "";
        String contributor = "";
        for (SKOSAgent agent : conceptScheme.getAgentList()) {
            if (agent.getProperty() == SKOSProperty.CREATOR) {
                creator = agent.getAgent();
            } else if (agent.getProperty() == SKOSProperty.CONTRIBUTOR) {
                contributor = agent.getAgent();
            }
        }
        thesaurus.setCreator(creator);
        thesaurus.setContributor(contributor);
    }

    private void persistConceptSchemeDcTerms(String idTheso) {
        for (DcElement dcElement : dedupeSingularThesaurusDcTerms(
                skosXmlDocument.getConceptScheme().getThesaurus().getDcElement())) {
            thesaurusDcTermRepository.save(ThesaurusDcTerm.builder()
                    .idThesaurus(idTheso)
                    .name(dcElement.getName())
                    .value(dcElement.getValue())
                    .language(dcElement.getLanguage())
                    .dataType(dcElement.getType())
                    .build());
        }
    }

    private String persistConceptSchemeTitles(Thesaurus thesaurus, String displayTitle) {
        TitlePersistState state = persistPrefLabelTitles(thesaurus, displayTitle);
        if (!state.titlePersisted() && StringUtils.isNotBlank(state.displayTitle())) {
            persistFallbackTitle(thesaurus, state.displayTitle());
            return state.displayTitle();
        }
        if (!state.titlePersisted()) {
            persistFallbackTitle(thesaurus, state.displayTitle());
            return state.displayTitle();
        }
        if (!state.sourceLangTitlePersisted()) {
            persistFallbackTitle(thesaurus, state.displayTitle());
        }
        return state.displayTitle();
    }

    private TitlePersistState persistPrefLabelTitles(Thesaurus thesaurus, String displayTitle) {
        boolean titlePersisted = false;
        boolean sourceLangTitlePersisted = false;
        Set<String> persistedLangs = new HashSet<>();
        for (SKOSLabel label : skosXmlDocument.getConceptScheme().getLabelsList()) {
            String updatedTitle = persistOnePrefLabel(thesaurus, label, persistedLangs);
            if (updatedTitle == null) {
                continue;
            }
            titlePersisted = true;
            if (langueSource.equalsIgnoreCase(normalizeLangCode(label.getLanguage()))) {
                sourceLangTitlePersisted = true;
                displayTitle = updatedTitle;
            }
        }
        return new TitlePersistState(titlePersisted, sourceLangTitlePersisted, displayTitle);
    }

    private String persistOnePrefLabel(Thesaurus thesaurus, SKOSLabel label, Set<String> persistedLangs) {
        if (StringUtils.isBlank(label.getLabel()) || looksLikeUri(label.getLabel())) {
            return null;
        }
        String labelLang = normalizeLangCode(label.getLanguage());
        if (!persistedLangs.add(labelLang)) {
            return null;
        }
        thesaurus.setTitle(label.getLabel().trim());
        thesaurus.setLanguage(labelLang);
        toolboxThesaurusPersistence.addTranslation(thesaurus);
        return label.getLabel().trim();
    }

    private void persistFallbackTitle(Thesaurus thesaurus, String displayTitle) {
        thesaurus.setTitle(displayTitle);
        thesaurus.setLanguage(langueSource);
        toolboxThesaurusPersistence.addTranslation(thesaurus);
    }

    private record TitlePersistState(boolean titlePersisted, boolean sourceLangTitlePersisted, String displayTitle) {
    }

    /**
     * Conserve l'ARK du ConceptScheme. Un ARK déjà porté par un autre thésaurus n'est pas réattribué :
     * le résolveur ne saurait plus lequel désigner.
     */
    private void restoreThesaurusArk(SKOSResource conceptScheme, String idTheso) {
        if (!"ark".equalsIgnoreCase(selectedIdentifier) || conceptScheme.getUri() == null) {
            return;
        }
        String idArk = getIdArkFromUri(conceptScheme.getUri());
        if (StringUtils.isBlank(idArk)) {
            return;
        }
        if (toolboxThesaurusPersistence.arkExists(idArk)) {
            log.warn("ARK {} déjà attribué à un autre thésaurus, non repris pour {}", idArk, idTheso);
            return;
        }
        toolboxThesaurusPersistence.updateArkId(idTheso, idArk);
    }

    private void captureMasterLinkFromConceptScheme(SKOSResource conceptScheme, String localThesaurusId) {
        if (conceptScheme == null || StringUtils.isBlank(conceptScheme.getUri())) {
            return;
        }
        String uri = conceptScheme.getUri().trim();
        String masterThesaurusId = extractQueryParam(uri, "idt");
        String masterServerUrl = extractServerBaseUrl(uri);
        if (StringUtils.isAnyBlank(masterServerUrl, masterThesaurusId)) {
            return;
        }
        toolboxPreferencePersistence.updateMasterLink(localThesaurusId, masterServerUrl, masterThesaurusId, null);
    }

    private String extractQueryParam(String uri, String paramName) {
        int queryIndex = uri.indexOf('?');
        if (queryIndex < 0 || queryIndex >= uri.length() - 1) {
            return null;
        }
        String query = uri.substring(queryIndex + 1);
        for (String part : query.split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2 && paramName.equalsIgnoreCase(pair[0].trim())) {
                return pair[1].trim();
            }
        }
        return null;
    }

    private String extractServerBaseUrl(String uri) {
        try {
            java.net.URI parsed = java.net.URI.create(uri);
            if (StringUtils.isBlank(parsed.getScheme()) || StringUtils.isBlank(parsed.getHost())) {
                return null;
            }
            StringBuilder base = new StringBuilder();
            base.append(parsed.getScheme()).append("://").append(parsed.getHost());
            if (parsed.getPort() > 0) {
                base.append(':').append(parsed.getPort());
            }
            // Garder le contexte applicatif s'il existe (ex. /opentheso)
            String path = parsed.getPath();
            if (StringUtils.isNotBlank(path) && path.contains("/")) {
                // Retirer le dernier segment ressource éventuel, garder le préfixe applicatif.
                String normalized = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
                int lastSlash = normalized.lastIndexOf('/');
                if (lastSlash > 0) {
                    base.append(normalized.substring(0, lastSlash));
                }
            }
            return base.toString();
        } catch (Exception ex) {
            return null;
        }
    }

    private String resolveImportDisplayTitle(SKOSResource conceptScheme, String dctermsTitle, String idTheso) {
        String fromLabels = findDisplayTitleFromLabels(conceptScheme);
        if (fromLabels != null) {
            return fromLabels;
        }
        if (StringUtils.isNotBlank(dctermsTitle)) {
            return dctermsTitle.trim();
        }
        String fromDc = findDisplayTitleFromDc(conceptScheme);
        if (fromDc != null) {
            return fromDc;
        }
        return "theso_" + idTheso;
    }

    private String findDisplayTitleFromLabels(SKOSResource conceptScheme) {
        if (conceptScheme.getLabelsList() == null) {
            return null;
        }
        for (SKOSLabel label : conceptScheme.getLabelsList()) {
            if (StringUtils.isBlank(label.getLabel()) || looksLikeUri(label.getLabel())) {
                continue;
            }
            if (langueSource.equalsIgnoreCase(normalizeLangCode(label.getLanguage()))) {
                return label.getLabel().trim();
            }
        }
        for (SKOSLabel label : conceptScheme.getLabelsList()) {
            if (StringUtils.isNotBlank(label.getLabel()) && !looksLikeUri(label.getLabel())) {
                return label.getLabel().trim();
            }
        }
        return null;
    }

    private String findDisplayTitleFromDc(SKOSResource conceptScheme) {
        if (conceptScheme.getThesaurus() == null || CollectionUtils.isEmpty(conceptScheme.getThesaurus().getDcElement())) {
            return null;
        }
        for (DcElement dcElement : conceptScheme.getThesaurus().getDcElement()) {
            if ("title".equalsIgnoreCase(dcElement.getName())
                    && StringUtils.isNotBlank(dcElement.getValue())
                    && !looksLikeUri(dcElement.getValue())) {
                return dcElement.getValue().trim();
            }
        }
        return null;
    }

    private String normalizeLangCode(String lang) {
        if (StringUtils.isBlank(lang)) {
            return langueSource;
        }
        String normalized = lang.trim().toLowerCase();
        int dash = normalized.indexOf('-');
        if (dash > 0) {
            normalized = normalized.substring(0, dash);
        }
        return normalized;
    }

    private boolean looksLikeUri(String value) {
        if (StringUtils.isBlank(value)) {
            return false;
        }
        String trimmed = value.trim();
        return trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("urn:");
    }

    /**
     * Pour {@code created}/{@code modified}, ne conserve qu'une seule valeur (la plus récente).
     * Les autres propriétés DC peuvent rester multi-valuées.
     */
    static java.util.List<DcElement> dedupeSingularThesaurusDcTerms(java.util.List<DcElement> source) {
        if (source == null || source.isEmpty()) {
            return java.util.List.of();
        }
        java.util.Map<String, DcElement> singularBest = new java.util.LinkedHashMap<>();
        java.util.List<DcElement> others = new java.util.ArrayList<>();
        Set<String> seenNameAndValue = new HashSet<>();
        for (DcElement element : source) {
            DcElement cleaned = sanitizeThesaurusDcElement(element);
            if (cleaned == null) {
                continue;
            }
            String name = cleaned.getName().toLowerCase();
            if ("created".equals(name) || "modified".equals(name)) {
                DcElement previous = singularBest.get(name);
                if (previous == null || isNewerDcDate(cleaned.getValue(), previous.getValue())) {
                    singularBest.put(name, cleaned);
                }
                continue;
            }
            // Même clé qu'en base : thésaurus, nom, valeur et langue.
            if (seenNameAndValue.add(cleaned.getName() + "\u0001" + cleaned.getValue()
                    + "\u0001" + StringUtils.defaultString(cleaned.getLanguage()))) {
                others.add(cleaned);
            }
        }
        java.util.List<DcElement> result = new java.util.ArrayList<>(others.size() + singularBest.size());
        result.addAll(others);
        result.addAll(singularBest.values());
        return result;
    }

    /**
     * Nom et valeur sont obligatoires. Un octet NUL fait échouer PostgreSQL
     * et annule toute la transaction d'import.
     */
    static DcElement sanitizeThesaurusDcElement(DcElement element) {
        if (element == null) {
            return null;
        }
        String name = StringUtils.trimToNull(stripNul(element.getName()));
        String value = StringUtils.trimToNull(stripNul(element.getValue()));
        if (name == null || value == null) {
            return null;
        }
        element.setName(name);
        element.setValue(value);
        element.setLanguage(StringUtils.trimToNull(stripNul(element.getLanguage())));
        return element;
    }

    private static String stripNul(String value) {
        if (value == null || value.indexOf('\0') < 0) {
            return value;
        }
        return value.replace("\0", "");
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
            // Comparaison textuelle en dernier recours (ISO-like).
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

    private void initPreferencesThesaurus(String idThesaurus, String preferredTitle) {
        langueSource = StringUtils.isEmpty(langueSource) ? "fr" : langueSource;
        toolboxPreferencePersistence.initPreferences(idThesaurus, langueSource);
        toolboxPreferencePersistence.updatePreferredName(idThesaurus, preferredTitle);
        nodePreference = toolboxPreferencePersistence.findPreferences(idThesaurus);
        if (selectedIdentifier.equalsIgnoreCase("ark")) {
            nodePreference.setOriginalUriIsArk(true);
        }
        if (selectedIdentifier.equalsIgnoreCase(IDENTIFIER_HANDLE)) {
            nodePreference.setOriginalUriIsHandle(true);
        }
        if (selectedIdentifier.equalsIgnoreCase("doi")) {
            nodePreference.setOriginalUriIsDoi(true);
        }
        nodePreference.setMaster(importAsMaster);
        preferencesRepository.save(nodePreference);
    }

    private void setOriginalUri(String uri) {

        if (nodePreference == null) {
            return;
        }
        nodePreference.setCheminSite(uri+"/");
        // Ne pas écraser le nom préféré avec l'identifiant technique
        nodePreference.setOriginalUri(uri);
        preferencesRepository.save(nodePreference);
    }

    /**
     * L'export ajoute "/" + idArk (NAAN compris) : l'URI d'origine s'arrête donc à "ark:".
     * Le chemin du site n'est pas modifié, un résolveur ARK n'étant pas l'adresse d'un Opentheso.
     */
    private void setOriginalArkUri(String conceptUri) {
        if (nodePreference == null) {
            return;
        }
        int markerIndex = conceptUri.indexOf(ARK_MARKER);
        String originalUri = conceptUri.substring(0, markerIndex + ARK_MARKER.length() - 1);
        String idArk = getIdArkFromUri(conceptUri);
        nodePreference.setOriginalUri(originalUri);
        String naan = StringUtils.substringBefore(idArk, "/");
        if (StringUtils.isNotBlank(naan)) {
            nodePreference.setIdNaan(naan);
        }
        preferencesRepository.save(nodePreference);
    }

    public void addGroups(List<SKOSResource> groupResource, String idTheso) {
        for (SKOSResource group : groupResource) {
            addOneGroup(group, idTheso);
        }
        flushPendingSubGroups(idTheso);
        flushPendingGroupConcepts(idTheso);
    }

    private void addOneGroup(SKOSResource group, String idTheso) {
        String idGroup = resourceIndex.idOf(group, SkosResourceIndex.Kind.GROUP);
        String notationValue = firstNotationValue(group);
        String type = groupTypeCode(group.getProperty());
        String idArkHandle = resolveSelectedIdentifier(group.getUri());
        ParsedDates dates = parseSkosDates(group.getDateList());
        try {
            insertGroup(idGroup, idTheso, idArkHandle, type, notationValue, dates.created(), dates.modified());
        } catch (Exception ex) {
            log.error(ex.getMessage());
            insertGroup(idGroup, idTheso, idArkHandle, type, notationValue, dates.created(), dates.modified());
        }
        addGroupRelations(group, idGroup);
        addGroupLabels(group, idGroup, idTheso);
        addGroupNotesFromResource(group, idGroup, idTheso);
    }

    private String firstNotationValue(SKOSResource group) {
        var notationList = group.getNotationList();
        if (notationList == null || notationList.isEmpty()) {
            return "";
        }
        SKOSNotation notation = notationList.get(0);
        return notation == null ? "" : notation.getNotation();
    }

    private String groupTypeCode(int property) {
        return switch (property) {
            case SKOSProperty.COLLECTION -> "C";
            case SKOSProperty.CONCEPT_GROUP -> "G";
            case SKOSProperty.THEME -> "T";
            default -> "MT";
        };
    }

    private String resolveSelectedIdentifier(String uri) {
        if (StringUtils.isEmpty(selectedIdentifier)) {
            return "";
        }
        String idArkHandle = null;
        if (selectedIdentifier.equalsIgnoreCase("ark")) {
            idArkHandle = getIdArkFromUri(uri);
        }
        if (selectedIdentifier.equalsIgnoreCase(IDENTIFIER_HANDLE)) {
            idArkHandle = getIdHandleFromUri(uri);
        }
        if (selectedIdentifier.equalsIgnoreCase("doi")) {
            idArkHandle = getIdDoiFromUri(uri);
        }
        return idArkHandle == null ? "" : idArkHandle;
    }

    private void addGroupRelations(SKOSResource group, String idGroup) {
        for (SKOSRelation relation : group.getRelationsList()) {
            String targetUri = relation.getTargetUri();
            switch (relation.getProperty()) {
                case SKOSProperty.SUBGROUP -> queueSubGroup(idGroup, resolveGroupId(targetUri));
                case SKOSProperty.SUPERGROUP -> {
                    // Un parent absent du fichier ferait disparaître la collection des racines
                    String parentId = resolveGroupId(targetUri);
                    if (resourceIndex.containsGroup(parentId)) {
                        queueSubGroup(parentId, idGroup);
                    }
                }
                case SKOSProperty.MEMBER -> addGroupMember(idGroup, targetUri);
                default -> {
                    // relation sans effet sur les collections
                }
            }
        }
    }

    private void addGroupMember(String idGroup, String targetUri) {
        var target = resourceIndex.find(targetUri);
        if (target.isPresent()) {
            switch (target.get().kind()) {
                case CONCEPT -> pendingGroupConcepts.add(new GroupLink(idGroup, target.get().id()));
                case GROUP -> queueSubGroup(idGroup, target.get().id());
                default -> log.warn("Membre ignoré dans la collection {} : {}", idGroup, targetUri);
            }
            return;
        }
        String groupId = resolveGroupId(targetUri);
        if (resourceIndex.containsGroup(groupId)) {
            queueSubGroup(idGroup, groupId);
            return;
        }
        log.warn("Membre de la collection {} absent du fichier : {}", idGroup, targetUri);
        pendingGroupConcepts.add(new GroupLink(idGroup, getOriginalId(targetUri)));
    }

    private String resolveGroupId(String uri) {
        return resourceIndex.find(uri)
                .filter(ref -> ref.kind() == SkosResourceIndex.Kind.GROUP)
                .map(SkosResourceIndex.Ref::id)
                .orElseGet(() -> SkosResourceIndex.normalizeGroupId(getIdFromUri(uri)));
    }

    private void queueSubGroup(String parentId, String childId) {
        if (!parentId.equals(childId)) {
            pendingSubGroups.add(new GroupLink(parentId, childId));
        }
    }

    private void addGroupLabels(SKOSResource group, String idGroup, String idTheso) {
        for (SKOSLabel label : group.getLabelsList()) {
            ConceptGroupLabel conceptGroupLabel = new ConceptGroupLabel();
            conceptGroupLabel.setIdgroup(idGroup);
            conceptGroupLabel.setIdthesaurus(idTheso);
            conceptGroupLabel.setLang(label.getLanguage());
            conceptGroupLabel.setLexicalValue(label.getLabel());
            addGroupTraduction(conceptGroupLabel, idUser);
        }
    }

    private void addGroupNotesFromResource(SKOSResource group, String idGroup, String idTheso) {
        for (SKOSDocumentation documentation : group.getDocumentationsList()) {
            addGroupNote(idGroup, documentation.getLanguage(), idTheso, documentation.getText(),
                    toNoteTypeCode(documentation.getProperty()), documentation.getSource(),
                    documentation.getCreated(), documentation.getModified());
        }
    }

    private String toNoteTypeCode(int prop) {
        return getString("", prop);
    }

    private String getString(String noteTypeCode, int prop) {
        switch (prop) {
            case SKOSProperty.DEFINITION:
                return NOTE_DEFINITION;
            case SKOSProperty.SCOPE_NOTE:
                return NOTE_SCOPE;
            case SKOSProperty.EXAMPLE:
                return NOTE_EXAMPLE;
            case SKOSProperty.HISTORY_NOTE:
                return NOTE_HISTORY;
            case SKOSProperty.EDITORIAL_NOTE:
                return NOTE_EDITORIAL;
            case SKOSProperty.CHANGE_NOTE:
                return NOTE_CHANGE;
            case SKOSProperty.NOTE:
                return NOTE_GENERIC;
            default:
                return noteTypeCode;
        }
    }

    public void addConceptV2(SKOSResource conceptResource, String idTheso) {
        addConceptV2(conceptResource, idTheso, null);
    }

    public void importConcept(SKOSResource conceptResource, String idTheso, boolean asCandidate) {
        String idConcept = resolveConceptId(conceptResource);
        if (asCandidate && conceptRepository.existsByIdConceptAndIdThesaurus(idConcept, idTheso)) {
            return;
        }
        addConceptV2(conceptResource, idTheso, asCandidate ? "CA" : null);
    }

    public String resolveConceptId(SKOSResource conceptResource) {
        return resourceIndex.idOf(conceptResource, SkosResourceIndex.Kind.CONCEPT);
    }

    /** Identifiant local visé par une URI de relation (même résolution que lors de l'écriture des relations). */
    public String resolveTargetId(String uri) {
        return getOriginalId(uri);
    }

    private void addConceptV2(SKOSResource conceptResource, String idTheso, String forcedStatus) {
        String idConcept = resolveConceptId(conceptResource);
        rememberOriginalUriIfFirst(conceptResource);
        SkosLabelPayload labels = buildSkosLabels(conceptResource, idTheso, idConcept);
        SkosRelationPayload relations = buildSkosRelations(conceptResource, idConcept);
        ParsedDates dates = parseSkosDates(conceptResource.getDateList());
        String gps = buildSkosGps(conceptResource);
        conceptRepository.addNewConcept(
                idTheso,
                idConcept,
                idUser,
                resolveSkosConceptStatus(conceptResource, forcedStatus),
                "concept",
                lastNotation(conceptResource),
                "ark".equalsIgnoreCase(selectedIdentifier) ? getIdArkFromUri(conceptResource.getUri()) : "",
                relations.isTopConcept(),
                IDENTIFIER_HANDLE.equalsIgnoreCase(selectedIdentifier) ? getIdHandleFromUri(conceptResource.getUri()) : "",
                "doi".equalsIgnoreCase(selectedIdentifier) ? getIdDoiFromUri(conceptResource.getUri()) : "",
                labels.prefTerm(),
                relations.relations(),
                null,
                buildSkosNotes(conceptResource, idConcept),
                labels.nonPrefTerm(),
                buildSkosAlignments(conceptResource, idTheso, idConcept),
                buildSkosImages(conceptResource),
                buildSkosReplacedBy(conceptResource),
                gps != null,
                gps,
                Dates.toSqlDate(dates.created()),
                Dates.toSqlDate(dates.modified()),
                buildSkosDcterms(conceptResource));
        skosNoteSourceImporter.applySources(idTheso, idConcept, conceptResource.getDocumentationsList());
        addSkosReplaces(conceptResource, idTheso, idConcept);
        addExternalResources(idTheso, idConcept, conceptResource.getDcRelations());
    }

    private String resolveSkosConceptStatus(SKOSResource conceptResource, String forcedStatus) {
        if (StringUtils.isNotEmpty(forcedStatus)) {
            return forcedStatus;
        }
        return conceptResource.getStatus() == SKOSProperty.DEPRECATED ? "dep" : "";
    }

    private void rememberOriginalUriIfFirst(SKOSResource conceptResource) {
        if (!isFirst) {
            return;
        }
        isFirst = false;
        if (creatingThesaurus && "ark".equalsIgnoreCase(selectedIdentifier)
                && conceptResource.getUri().contains(ARK_MARKER)) {
            setOriginalArkUri(conceptResource.getUri());
            return;
        }
        String uri = conceptResource.getUri().substring(0, conceptResource.getUri().lastIndexOf("/"));
        if (uri == null || uri.isEmpty()) {
            uri = conceptResource.getUri();
        }
        setOriginalUri(uri);
    }

    private String buildSkosImages(SKOSResource conceptResource) {
        if (CollectionUtils.isEmpty(conceptResource.getNodeImages())) {
            return null;
        }
        StringBuilder imagesBuilder = new StringBuilder();
        for (NodeImage nodeImage : conceptResource.getNodeImages()) {
            if (StringUtils.isNotEmpty(nodeImage.getUri())) {
                imagesBuilder.append(SEPERATEUR).append(imageCaptionPart(nodeImage.getImageName()))
                        .append(SOUS_SEPERATEUR).append(imageCaptionPart(nodeImage.getCopyRight()))
                        .append(SOUS_SEPERATEUR).append(nodeImage.getUri())
                        .append(SOUS_SEPERATEUR).append(imageCaptionPart(nodeImage.getCreator()));
            }
        }
        return imagesBuilder.isEmpty() ? null : imagesBuilder.substring(SEPERATEUR.length());
    }

    private String buildSkosAlignments(SKOSResource conceptResource, String idTheso, String idConcept) {
        if (CollectionUtils.isEmpty(conceptResource.getMatchList())) {
            return null;
        }
        StringBuilder alignementsBuilder = new StringBuilder();
        for (SKOSMatch match : conceptResource.getMatchList()) {
            int idType = switch (match.getProperty()) {
                case SKOSProperty.CLOSE_MATCH -> 2;
                case SKOSProperty.EXACT_MATCH -> 1;
                case SKOSProperty.BROAD_MATCH -> 3;
                case SKOSProperty.NARROWER_MATCH -> 5;
                case SKOSProperty.RELATED_MATCH -> 4;
                default -> -1;
            };
            alignementsBuilder.append(SEPERATEUR).append(idUser).append(SOUS_SEPERATEUR).append("")
                    .append(SOUS_SEPERATEUR).append("")
                    .append(SOUS_SEPERATEUR).append(match.getValue()).append(SOUS_SEPERATEUR).append(idType)
                    .append(SOUS_SEPERATEUR).append(idTheso).append(SOUS_SEPERATEUR).append(idConcept);
        }
        return alignementsBuilder.isEmpty() ? null : alignementsBuilder.substring(SEPERATEUR.length());
    }

    private SkosLabelPayload buildSkosLabels(SKOSResource conceptResource, String idTheso, String idConcept) {
        if (CollectionUtils.isEmpty(conceptResource.getLabelsList())) {
            return new SkosLabelPayload(null, null);
        }
        StringBuilder nonPrefTermBuilder = new StringBuilder();
        StringBuilder prefTermBuilder = new StringBuilder();
        for (SKOSLabel label : conceptResource.getLabelsList()) {
            appendSkosLabel(label, idTheso, idConcept, prefTermBuilder, nonPrefTermBuilder);
        }
        return new SkosLabelPayload(
                prefTermBuilder.isEmpty() ? null : prefTermBuilder.substring(SEPERATEUR.length()),
                nonPrefTermBuilder.isEmpty() ? null : nonPrefTermBuilder.substring(SEPERATEUR.length())
        );
    }

    private void appendSkosLabel(SKOSLabel label, String idTheso, String idConcept,
                                 StringBuilder prefTermBuilder, StringBuilder nonPrefTermBuilder) {
        if (label.getProperty() == SKOSProperty.PREF_LABEL) {
            prefTermBuilder.append(SEPERATEUR).append(label.getLabel()).append(SOUS_SEPERATEUR).append(label.getLanguage());
        } else {
            String status = null;
            boolean hiden = false;
            if (label.getProperty() == SKOSProperty.ALT_LABEL) {
                status = "USE";
            } else if (label.getProperty() == SKOSProperty.HIDDEN_LABEL) {
                status = "Hidden";
                hiden = true;
            }
            nonPrefTermBuilder.append(SEPERATEUR).append(idConcept)
                    .append(SOUS_SEPERATEUR).append(label.getLabel())
                    .append(SOUS_SEPERATEUR).append(label.getLanguage())
                    .append(SOUS_SEPERATEUR).append(idTheso)
                    .append(SOUS_SEPERATEUR).append(idUser)
                    .append(SOUS_SEPERATEUR).append(status)
                    .append(SOUS_SEPERATEUR).append(hiden);
        }
        appendNewLang(label.getLanguage());
    }

    private SkosRelationPayload buildSkosRelations(SKOSResource conceptResource, String idConcept) {
        boolean isTopConcept = true;
        String relations = null;
        if (CollectionUtils.isNotEmpty(conceptResource.getRelationsList())) {
            StringBuilder relationsBuilder = new StringBuilder();
            for (SKOSRelation relation : conceptResource.getRelationsList()) {
                String role = roleForRelation(relation.getProperty());
                if (isBroaderRole(role)) {
                    isTopConcept = false;
                }
                if (!role.isEmpty()) {
                    relationsBuilder.append(SEPERATEUR).append(idConcept).append(SOUS_SEPERATEUR).append(role)
                            .append(SOUS_SEPERATEUR).append(getOriginalId(relation.getTargetUri()));
                }
            }
            if (!relationsBuilder.isEmpty()) {
                relations = relationsBuilder.substring(SEPERATEUR.length());
            }
        }
        if (hasTopConcceptList.contains(conceptResource.getUri())) {
            isTopConcept = true;
        }
        return new SkosRelationPayload(relations, isTopConcept);
    }

    private String roleForRelation(int property) {
        return switch (property) {
            case SKOSProperty.NARROWER -> "NT";
            case SKOSProperty.NARROWER_GENERIC -> "NTG";
            case SKOSProperty.NARROWER_PARTITIVE -> "NTP";
            case SKOSProperty.NARROWER_INSTANTIAL -> "NTI";
            case SKOSProperty.BROADER -> "BT";
            case SKOSProperty.BROADER_GENERIC -> "BTG";
            case SKOSProperty.BROADER_INSTANTIAL -> "BTI";
            case SKOSProperty.BROADER_PARTITIVE -> "BTP";
            case SKOSProperty.RELATED -> "RT";
            case SKOSProperty.RELATED_HAS_PART -> "RHP";
            case SKOSProperty.RELATED_PART_OF -> "RPO";
            default -> "";
        };
    }

    private boolean isBroaderRole(String role) {
        return "BT".equals(role) || "BTG".equals(role) || "BTI".equals(role) || "BTP".equals(role);
    }

    private String buildSkosNotes(SKOSResource conceptResource, String idConcept) {
        if (CollectionUtils.isEmpty(conceptResource.getDocumentationsList())) {
            return null;
        }
        StringBuilder notesBuilder = new StringBuilder();
        for (SKOSDocumentation documentation : conceptResource.getDocumentationsList()) {
            String text = notePayloadPart(documentation.getText());
            if (text.isEmpty()) {
                continue;
            }
            notesBuilder.append(SEPERATEUR).append(text)
                    .append(SOUS_SEPERATEUR).append(toNoteTypeCode(documentation.getProperty()))
                    .append(SOUS_SEPERATEUR).append(noteLanguage(documentation.getLanguage()))
                    .append(SOUS_SEPERATEUR).append(idConcept);
        }
        return notesBuilder.isEmpty() ? null : notesBuilder.substring(SEPERATEUR.length());
    }

    private String lastNotation(SKOSResource conceptResource) {
        String notationConcept = "";
        if (CollectionUtils.isNotEmpty(conceptResource.getNotationList())) {
            for (SKOSNotation notation : conceptResource.getNotationList()) {
                notationConcept = notation.getNotation();
            }
        }
        return notationConcept;
    }

    private String buildSkosReplacedBy(SKOSResource conceptResource) {
        if (CollectionUtils.isEmpty(conceptResource.getsKOSReplaces())) {
            return null;
        }
        StringBuilder isReplacedByBuilder = new StringBuilder();
        for (SKOSReplaces replace : conceptResource.getsKOSReplaces()) {
            if (SKOSProperty.IS_REPLACED_BY == replace.getProperty()) {
                isReplacedByBuilder.append(SEPERATEUR).append(getOriginalId(replace.getTargetUri()));
            }
        }
        return isReplacedByBuilder.isEmpty() ? null : isReplacedByBuilder.substring(SEPERATEUR.length());
    }

    private void addSkosReplaces(SKOSResource conceptResource, String idTheso, String idConcept) {
        if (CollectionUtils.isEmpty(conceptResource.getsKOSReplaces())) {
            return;
        }
        for (SKOSReplaces replace : conceptResource.getsKOSReplaces()) {
            if (replace.getProperty() != SKOSProperty.REPLACES) {
                continue;
            }
            String deprecatedId = getOriginalId(replace.getTargetUri());
            if (StringUtils.isBlank(deprecatedId) || "null".equalsIgnoreCase(deprecatedId)) {
                continue;
            }
            conceptReplacedByRepository.insertReplacedByIfAbsent(deprecatedId, idConcept, idTheso, idUser);
        }
    }

    private String buildSkosDcterms(SKOSResource conceptResource) {
        StringBuilder dctermsBuilder = new StringBuilder();
        for (SKOSAgent agent : conceptResource.getAgentList()) {
            appendSkosAgent(dctermsBuilder, agent);
        }
        if (conceptResource.getThesaurus() != null
                && CollectionUtils.isNotEmpty(conceptResource.getThesaurus().getDcElement())) {
            for (DcElement element : conceptResource.getThesaurus().getDcElement()) {
                appendDcElement(dctermsBuilder, element);
            }
        }
        return dctermsBuilder.isEmpty() ? null : dctermsBuilder.toString();
    }

    private void appendDcElement(StringBuilder dctermsBuilder, DcElement element) {
        if (element == null || StringUtils.isBlank(element.getName()) || StringUtils.isBlank(element.getValue())) {
            return;
        }
        String value = element.getValue().trim();
        if ("null".equalsIgnoreCase(value) || "maitre".equalsIgnoreCase(element.getName())) {
            return;
        }
        if (!dctermsBuilder.isEmpty()) {
            dctermsBuilder.append(SEPERATEUR);
        }
        dctermsBuilder.append(element.getName()).append(SOUS_SEPERATEUR)
                .append(value.replace(SEPERATEUR, " ").replace(SOUS_SEPERATEUR, " "))
                .append(SOUS_SEPERATEUR)
                .append(StringUtils.defaultString(element.getLanguage()));
    }

    private void appendSkosAgent(StringBuilder dctermsBuilder, SKOSAgent agent) {
        String value = imageCaptionPart(agent.getAgent());
        if (value.isEmpty()) {
            return;
        }
        String name = agent.getProperty() == SKOSProperty.CREATOR ? "creator"
                : agent.getProperty() == SKOSProperty.CONTRIBUTOR ? "contributor" : "";
        if (name.isEmpty()) {
            return;
        }
        if (!dctermsBuilder.isEmpty()) {
            dctermsBuilder.append(SEPERATEUR);
        }
        dctermsBuilder.append(name).append(SOUS_SEPERATEUR).append(value).append(SOUS_SEPERATEUR).append("fr");
    }

    private String buildSkosGps(SKOSResource conceptResource) {
        if (CollectionUtils.isEmpty(conceptResource.getGpsCoordinates())) {
            return null;
        }
        StringBuilder gpsBuilder = new StringBuilder();
        for (SKOSGPSCoordinates gpsValue : conceptResource.getGpsCoordinates()) {
            gpsBuilder.append(SEPERATEUR).append(gpsValue.getLat()).append(SOUS_SEPERATEUR).append(gpsValue.getLon());
        }
        return gpsBuilder.substring(SEPERATEUR.length());
    }

    private record SkosLabelPayload(String prefTerm, String nonPrefTerm) {
    }

    private record SkosRelationPayload(String relations, boolean isTopConcept) {
    }

    private void addExternalResources(String idTheso, String idConcept, ArrayList<String> externalRelations) {

        for (String externalRelation : externalRelations) {
            if (externalRelation == null || externalRelation.isEmpty()) {
                return;
            }
            if (!fr.cnrs.opentheso.utils.StringUtils.urlValidator(externalRelation)) {
                return;
            }

            externalResourcesRepository.save(ExternalResource.builder().idThesaurus(idTheso).idConcept(idConcept)
                    .externalUri(externalRelation).build());
        }
    }

    public void addFoafImages(List<SKOSResource> foafImages, String idTheso) {

        for (SKOSResource sKOSResource : foafImages) {
            if (sKOSResource.getFoafImage() == null || StringUtils.isBlank(sKOSResource.getUri())) {
                continue;
            }

            String imagesStr = imageCaptionPart(sKOSResource.getFoafImage().getImageName())
                    + SOUS_SEPERATEUR + imageCaptionPart(sKOSResource.getFoafImage().getCopyRight())
                    + SOUS_SEPERATEUR + sKOSResource.getUri()
                    + SOUS_SEPERATEUR + imageCaptionPart(sKOSResource.getFoafImage().getCreator());

            imagesRepository.addExternalImages(idTheso, sKOSResource.getIdentifier(), idUser, imagesStr);
        }
    }

    static String imageCaptionPart(String value) {
        return fr.cnrs.opentheso.utils.SkosText.imageCaptionPart(value);
    }

    /**
     * Les séparateurs {@code ##} et {@code @@} découpent le lot passé à
     * {@code opentheso_add_notes}. Un texte qui les contient était ignoré.
     */
    static String notePayloadPart(String value) {
        return fr.cnrs.opentheso.utils.SkosText.notePayloadPart(value);
    }

    static String noteLanguage(String language) {
        return fr.cnrs.opentheso.utils.SkosText.noteLanguage(language);
    }

    public void addFacetsV2(List<SKOSResource> facetResources, String idTheso) {
        for (SKOSResource facetSKOSResource : facetResources) {
            addOneFacet(facetSKOSResource, idTheso);
        }
    }

    private void addOneFacet(SKOSResource facetSKOSResource, String idTheso) {
        String idFacet = resourceIndex.idOf(facetSKOSResource, SkosResourceIndex.Kind.FACET);
        if (idFacet == null) {
            return;
        }
        if (CollectionUtils.isEmpty(facetSKOSResource.getLabelsList())) {
            return;
        }
        String idConceptParent = findSuperOrdinate(facetSKOSResource);
        if (idConceptParent == null) {
            return;
        }
        conceptFacetRepository.addFacet(idFacet, idUser, idTheso, idConceptParent,
                buildFacetLabels(facetSKOSResource),
                buildFacetMembers(facetSKOSResource),
                buildFacetNotes(facetSKOSResource, idFacet));
        skosNoteSourceImporter.applySources(idTheso, idFacet, facetSKOSResource.getDocumentationsList());
    }

    private String findSuperOrdinate(SKOSResource facetSKOSResource) {
        for (SKOSRelation relation : facetSKOSResource.getRelationsList()) {
            if (relation.getProperty() == SKOSProperty.SUPER_ORDINATE) {
                return getOriginalId(relation.getTargetUri());
            }
        }
        return null;
    }

    private String buildFacetLabels(SKOSResource facetSKOSResource) {
        StringBuilder labels = new StringBuilder();
        for (SKOSLabel sKOSLabel : facetSKOSResource.getLabelsList()) {
            labels.append(SEPERATEUR).append(sKOSLabel.getLabel()).append(SOUS_SEPERATEUR).append(sKOSLabel.getLanguage());
        }
        return labels.isEmpty() ? "" : labels.substring(2);
    }

    private String buildFacetMembers(SKOSResource facetSKOSResource) {
        if (CollectionUtils.isEmpty(facetSKOSResource.getRelationsList())) {
            return null;
        }
        StringBuilder membresBuilder = new StringBuilder();
        for (SKOSRelation member : facetSKOSResource.getRelationsList()) {
            if (member.getProperty() == SKOSProperty.MEMBER) {
                membresBuilder.append(SEPERATEUR).append(getOriginalId(member.getTargetUri()));
            }
        }
        return membresBuilder.isEmpty() ? null : membresBuilder.substring(2);
    }

    private String buildFacetNotes(SKOSResource facetSKOSResource, String idFacet) {
        if (CollectionUtils.isEmpty(facetSKOSResource.getDocumentationsList())) {
            return null;
        }
        StringBuilder notesBuilder = new StringBuilder();
        for (SKOSDocumentation documentation : facetSKOSResource.getDocumentationsList()) {
            String text = notePayloadPart(documentation.getText());
            if (text.isEmpty()) {
                continue;
            }
            notesBuilder.append(SEPERATEUR).append(text)
                    .append(SOUS_SEPERATEUR).append(toNoteTypeCode(documentation.getProperty()))
                    .append(SOUS_SEPERATEUR).append(noteLanguage(documentation.getLanguage()))
                    .append(SOUS_SEPERATEUR).append(idFacet);
        }
        return notesBuilder.isEmpty() ? null : notesBuilder.substring(SEPERATEUR.length());
    }

    private void appendNewLang(String idLang) {
        if (idLang == null || idLang.isEmpty()) {
            return;
        }
        if (idLangsFound.contains(idLang)) {
            return;
        }
        idLangsFound.add(idLang);
    }

    private String getIdFromUri(String uri) {
        String extracted = extractQueryId(uri, "idc=");
        if (extracted == null) {
            extracted = extractQueryId(uri, "idg=");
        }
        if (extracted == null) {
            extracted = extractQueryId(uri, "idf=");
        }
        if (extracted == null) {
            extracted = uri.contains("#")
                    ? uri.substring(uri.indexOf("#") + 1)
                    : uri.substring(uri.lastIndexOf("/") + 1);
        }
        return fr.cnrs.opentheso.utils.StringUtils.normalizeStringForIdentifier(extracted);
    }

    private String extractQueryId(String uri, String key) {
        if (!uri.contains(key)) {
            return null;
        }
        if ("idc=".equals(key) && uri.contains("&")) {
            String str = uri.substring(uri.indexOf(key));
            return str.substring(4, str.indexOf("&"));
        }
        if (uri.contains("&")) {
            return uri.substring(uri.indexOf(key) + key.length(), uri.indexOf("&"));
        }
        return uri.substring(uri.indexOf(key) + key.length());
    }

    private String getOriginalId(String uri) {
        return resourceIndex.find(uri)
                .map(SkosResourceIndex.Ref::id)
                .orElseGet(() -> {
                    String originalId = skosXmlDocument.getEquivalenceUriArkHandle().get(uri);
                    return originalId == null ? getIdFromUri(uri) : originalId;
                });
    }

    private String getIdArkFromUri(String uri) {

        if (uri.contains("ark:/")) {
            return uri.substring(uri.indexOf("ark:/") + 5);
        }
        return "";
    }

    private String getIdHandleFromUri(String uri) {
        // URI de type Handle
        String id = null;
        if (prefixHandle == null) {
            return getIdFromUri(uri);
        }
        if (uri.contains(prefixHandle)) {
            id = uri.substring(uri.indexOf(prefixHandle));
        }
        if (id == null) {
            return getIdFromUri(uri);
        }
        return id;
    }

    private String getIdDoiFromUri(String uri) {
        // URI de type Doi
        String id = null;
        if (prefixDoi == null) {
            return getIdFromUri(uri);
        }
        if (uri.contains(prefixDoi)) {
            id = uri.substring(uri.indexOf(prefixDoi));
        }
        if (id == null) {
            return getIdFromUri(uri);
        }
        return id;
    }

    public void addLangsToThesaurus(String idTheso) {
        String primaryTitle = resolvePrimaryThesaurusTitle(idTheso);

        for (String idLang : idLangsFound) {
            if (thesaurusLabelRepository.findByIdThesaurusAndLang(idTheso, idLang).isEmpty()) {
                Thesaurus thesaurus1 = new Thesaurus();
                thesaurus1.setId_thesaurus(idTheso);
                thesaurus1.setContributor("");
                thesaurus1.setCoverage("");
                thesaurus1.setCreator("");
                thesaurus1.setDescription("");
                thesaurus1.setFormat("");
                thesaurus1.setLanguage(idLang);
                thesaurus1.setPublisher("");
                thesaurus1.setRelation("");
                thesaurus1.setRights("");
                thesaurus1.setSource("");
                thesaurus1.setSubject("");
                thesaurus1.setTitle(primaryTitle);
                thesaurus1.setType("");
                toolboxThesaurusPersistence.addTranslation(thesaurus1);
            }
        }
    }

    private String resolvePrimaryThesaurusTitle(String idTheso) {
        if (StringUtils.isNotBlank(langueSource)) {
            var sourceLabel = thesaurusLabelRepository.findByIdThesaurusAndLang(idTheso, langueSource);
            if (sourceLabel.isPresent() && StringUtils.isNotBlank(sourceLabel.get().getTitle())) {
                return sourceLabel.get().getTitle();
            }
        }
        return thesaurusLabelRepository.findByIdThesaurus(idTheso).stream()
                .map(ThesaurusLabel::getTitle)
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .orElse("theso_" + idTheso);
    }

    public void setRdf4jThesaurus(SKOSXmlDocument rdf4jThesaurus) {
        this.skosXmlDocument = rdf4jThesaurus;
        this.resourceIndex = new SkosResourceIndex(rdf4jThesaurus, this::getIdFromUri);
    }

    private void insertGroup(String idGroup, String idThesaurus, String idArk, String typeCode, String notation,
                             Instant created, Instant modified) {
        Instant now = Dates.nowInstant();
        conceptGroupRepository.save(ConceptGroup.builder()
                .id(conceptGroupRepository.getNextConceptGroupSequence().intValue())
                .idGroup(idGroup.toLowerCase())
                .idArk(StringUtils.defaultString(idArk))
                .idThesaurus(idThesaurus)
                .idTypeCode(typeCode)
                .notation(notation)
                .idHandle("")
                .idDoi("")
                .created(Dates.toUtilDate(created == null ? now : created))
                .modified(Dates.toUtilDate(modified == null ? now : modified))
                .build());
    }

    private void flushPendingSubGroups(String idThesaurus) {
        for (GroupLink link : pendingSubGroups) {
            addSubGroup(link.groupId(), link.memberId(), idThesaurus);
        }
        pendingSubGroups.clear();
    }

    private void flushPendingGroupConcepts(String idThesaurus) {
        if (pendingGroupConcepts.isEmpty()) {
            return;
        }
        List<ConceptGroupConcept> links = new ArrayList<>(pendingGroupConcepts.size());
        for (GroupLink link : pendingGroupConcepts) {
            links.add(ConceptGroupConcept.builder()
                    .idGroup(link.groupId())
                    .idThesaurus(idThesaurus)
                    .idConcept(link.memberId())
                    .build());
        }
        conceptGroupConceptRepository.saveAll(links);
        pendingGroupConcepts.clear();
    }

    private void addSubGroup(String fatherGroupId, String childGroupId, String thesaurusId) {
        relationGroupRepository.save(RelationGroup.builder()
                .idGroup1(fatherGroupId.toLowerCase())
                .idThesaurus(thesaurusId)
                .relation("sub")
                .idGroup2(childGroupId.toLowerCase())
                .build());
    }

    private void addGroupTraduction(ConceptGroupLabel conceptGroupLabel, int userId) {
        conceptGroupLabel.setLexicalValue(fr.cnrs.opentheso.utils.StringUtils.convertString(conceptGroupLabel.getLexicalValue()));
        conceptGroupLabelRepository.save(fr.cnrs.opentheso.entites.ConceptGroupLabel.builder()
                .lexicalValue(conceptGroupLabel.getLexicalValue())
                .lang(conceptGroupLabel.getLang())
                .idThesaurus(conceptGroupLabel.getIdthesaurus())
                .idGroup(conceptGroupLabel.getIdgroup().toLowerCase())
                .created(Dates.nowUtilDate())
                .modified(Dates.nowUtilDate())
                .build());
        conceptGroupLabelHistoriqueRepository.save(ConceptGroupLabelHistorique.builder()
                .lexicalValue(conceptGroupLabel.getLexicalValue())
                .lang(conceptGroupLabel.getLang())
                .idThesaurus(conceptGroupLabel.getIdthesaurus())
                .idGroup(conceptGroupLabel.getIdgroup().toLowerCase())
                .idUser(userId)
                .modified(Dates.nowUtilDate())
                .build());
    }

    private void addGroupNote(String idGroup, String idLang, String idTheso, String text, String noteTypeCode,
                              String noteSource, java.util.Date created, java.util.Date modified) {
        // Import d'un thésaurus neuf : pas de find-before-insert (évite N+1)
        String lexicalValue = StringEscapeUtils.unescapeXml(
                fr.cnrs.opentheso.utils.StringUtils.clearNoteFromP(
                        fr.cnrs.opentheso.utils.StringUtils.clearValue(text)));
        noteRepository.save(Note.builder()
                .noteTypeCode(noteTypeCode)
                .idThesaurus(idTheso)
                .lang(idLang)
                .lexicalValue(lexicalValue)
                .identifier(idGroup)
                .noteSource(StringUtils.defaultString(noteSource))
                .idUser(idUser)
                .created(created != null ? created : Dates.nowUtilDate())
                .modified(modified != null ? modified : created != null ? created : Dates.nowUtilDate())
                .build());
    }

    private ParsedDates parseSkosDates(List<SKOSDate> dates) {
        ensureDateFormatter();
        Instant created = null;
        Instant modified = null;
        if (dates == null) {
            return new ParsedDates(null, null);
        }
        for (SKOSDate date : dates) {
            if (date.getDate() == null || date.getDate().isEmpty()) {
                continue;
            }
            Instant parsed = parseToInstant(date.getDate());
            if (date.getProperty() == SKOSProperty.CREATED) {
                created = parsed;
            }
            if (date.getProperty() == SKOSProperty.MODIFIED) {
                modified = parsed;
            }
        }
        return new ParsedDates(created, modified);
    }

    private void ensureDateFormatter() {
        if (dateFormatter != null) {
            return;
        }
        if (StringUtils.isEmpty(formatDate)) {
            formatDate = "dd-mm-yyyy";
        }
        dateFormatter = DateTimeFormatter.ofPattern(formatDate);
    }

    private Instant parseToInstant(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        Instant parsed = Dates.parseImportDate(value, dateFormatter);
        if (parsed == null) {
            Logger.getLogger(ThesaurusEditionSkosImportEngine.class.getName()).log(Level.WARNING, "Date ignorée à l''import, format non reconnu : {0}", value);
        }
        return parsed;
    }


    /** PostgreSQL attend des {@code date} ; {@link Instant} est converti en type date. */

    private record GroupLink(String groupId, String memberId) {
    }

    private record ParsedDates(Instant created, Instant modified) {
    }
}
