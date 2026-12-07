package fr.cnrs.opentheso.concept.alignment.ui;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.write.ui.WriteUiMessages;
import fr.cnrs.opentheso.models.alignment.AlignementSource;
import fr.cnrs.opentheso.concept.alignment.model.AlignmentProposition;
import fr.cnrs.opentheso.concept.alignment.model.AlignmentSourceItem;
import fr.cnrs.opentheso.concept.alignment.service.ConceptAlignmentAdminService;
import fr.cnrs.opentheso.concept.alignment.support.SearchTermVariants;
import fr.cnrs.opentheso.concept.model.ConceptAlignment;
import fr.cnrs.opentheso.concept.model.ConceptAlignmentGroup;
import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.model.ConceptNote;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.ui.ThesaurusViewBean;
import fr.cnrs.opentheso.concept.write.model.ConceptWriteAlignmentType;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.DeleteAlignmentCommand;
import fr.cnrs.opentheso.concept.write.policy.ConceptWritePolicy;
import fr.cnrs.opentheso.concept.write.service.ConceptAlignmentMutationService;
import fr.cnrs.opentheso.shared.ui.UserSession;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Recherche automatique d'alignements sur la fiche concept (équivalent V1
 * {@code SetAlignmentSourceBean#initAlignementAutomatique} pour le concept courant).
 */
@Getter
@Setter
@ViewScoped
@Named("conceptAlignmentAutoSearchBean")
@RequiredArgsConstructor
public class ConceptAlignmentAutoSearchBean implements Serializable {

    static final String FICHE_CARD = "alignement";

    private final transient ThesaurusViewBean thesaurusViewBean;
    private final transient ConceptAlignmentAdminService conceptAlignmentAdminService;
    private final transient ConceptAlignmentMutationService conceptAlignmentMutationService;
    private final transient ConceptWritePolicy conceptWritePolicy;
    private final transient UserSession userSession;
    private final transient ConceptSelectionContext conceptSelectionContext;

    @Getter(AccessLevel.NONE)
    private boolean open;
    private String editingConceptId;
    private List<AlignmentSourceItem> sources = new ArrayList<>();
    private int selectedSourceId;
    private String selectedSourceName;
    private List<AlignmentProposition> propositions = new ArrayList<>();
    private List<ConceptWriteAlignmentType> alignmentTypes = new ArrayList<>();
    private String errorMessage;
    private String statusMessage;
    private String flashMessage;
    private String flashToken;
    private String alignmentToDeleteId;
    private String mode = MODE_SEARCH;
    private String propositionToReplaceIndex;
    /** Terme envoyé à la source (modifiable ; par défaut le libellé préféré). */
    private String searchTerm = "";

    static final String MODE_SEARCH = "search";
    static final String MODE_COMPARE = "compare";

    public boolean isAvailable() {
        return thesaurusViewBean.getSelectedConcept() != null
                && conceptWritePolicy.canMutateAlignments(
                        userSession, thesaurusViewBean.isSelectedConceptDeprecated());
    }

    public boolean isOpen() {
        if (open && !matchesCurrentConcept()) {
            reset(false);
        }
        return open && FICHE_CARD.equals(thesaurusViewBean.getFicheEditCard());
    }

    public boolean isSourceSelected() {
        return selectedSourceId > 0;
    }

    public boolean isComparing() {
        return MODE_COMPARE.equals(mode);
    }

    public void startSearching() {
        startFlow(MODE_SEARCH);
    }

    public void startComparing() {
        startFlow(MODE_COMPARE);
    }

    private void startFlow(String nextMode) {
        if (!isAvailable()) {
            return;
        }
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getSummary() == null) {
            return;
        }
        editingConceptId = detail.getSummary().getConceptId();
        List<ConceptWriteAlignmentType> types = conceptAlignmentMutationService.listAlignmentTypes();
        alignmentTypes = types == null
                ? List.of()
                : types.stream()
                        .sorted(java.util.Comparator.comparingInt(ConceptWriteAlignmentType::getId))
                        .toList();
        sources = toItems(conceptAlignmentAdminService.listActiveSources(thesaurusViewBean.getId()));
        selectedSourceId = 0;
        selectedSourceName = "";
        propositions = new ArrayList<>();
        errorMessage = "";
        statusMessage = "";
        flashMessage = "";
        flashToken = "";
        propositionToReplaceIndex = "";
        searchTerm = StringUtils.defaultString(detail.getSummary().getPreferredLabel());
        mode = nextMode;
        open = true;
        thesaurusViewBean.setFicheEditCard(FICHE_CARD);
        conceptSelectionContext.update(thesaurusViewBean.getId(), detail);
        if (sources.isEmpty()) {
            errorMessage = I18n.tr("java.ui.aucuneSourceAlignementNEstActivee");
            return;
        }
        if (sources.size() == 1) {
            selectSource(sources.get(0).getSourceId());
        }
    }

    public void cancel() {
        reset(false);
    }

    /** Relance la recherche sur la source courante avec le terme saisi. */
    public void searchAgain() {
        if (!isOpen()) {
            return;
        }
        if (selectedSourceId <= 0) {
            errorMessage = I18n.tr("java.ui.veuillezSelectionnerSource");
            statusMessage = "";
            return;
        }
        selectSource(selectedSourceId, true);
    }

    /** Recherche avec une variante proposée (ex. singulier). */
    public void useVariant(String variant) {
        if (StringUtils.isBlank(variant)) {
            return;
        }
        searchTerm = variant.trim();
        searchAgain();
    }

    /** Variantes du libellé préféré (singulier, sans qualificatif), plus le libellé d'origine si modifié. */
    public List<String> getSearchVariants() {
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getSummary() == null) {
            return List.of();
        }
        String label = StringUtils.defaultString(detail.getSummary().getPreferredLabel());
        List<String> variants = new ArrayList<>();
        if (StringUtils.isNotBlank(label) && !Strings.CI.equals(label.trim(), StringUtils.trim(searchTerm))) {
            variants.add(label.trim());
        }
        for (String v : SearchTermVariants.of(label, detail.getSummary().getLang())) {
            if (!Strings.CI.equals(v, StringUtils.trim(searchTerm)) && !variants.contains(v)) {
                variants.add(v);
            }
        }
        return variants;
    }

    public void selectSource(int sourceId) {
        selectSource(sourceId, true);
    }

    private void selectSource(int sourceId, boolean announce) {
        if (!isOpen()) {
            return;
        }
        AlignementSource source = conceptAlignmentAdminService.findActiveSource(
                thesaurusViewBean.getId(), sourceId);
        if (source == null) {
            errorMessage = I18n.tr("java.ui.veuillezSelectionnerSource");
            return;
        }
        selectedSourceId = source.getId();
        selectedSourceName = StringUtils.defaultString(source.getSource());
        errorMessage = "";
        statusMessage = "";
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getSummary() == null) {
            errorMessage = I18n.tr("java.ui.conceptNPasLibelleInterroger");
            propositions = new ArrayList<>();
            return;
        }
        String label = StringUtils.defaultString(detail.getSummary().getPreferredLabel());
        if (StringUtils.isBlank(label)) {
            errorMessage = I18n.tr("java.ui.conceptNPasLibelleInterroger");
            propositions = new ArrayList<>();
            return;
        }
        if (isComparing()) {
            List<ConceptAlignment> existing = conceptAlignmentAdminService.alignmentsTowardSource(
                    currentAlignments(), source);
            if (existing.isEmpty()) {
                errorMessage = I18n.tr("java.ui.aucunAlignementExistantVersCetteSource");
                propositions = new ArrayList<>();
                return;
            }
            propositions = new ArrayList<>(conceptAlignmentAdminService.searchComparisonsForConcept(
                    thesaurusViewBean.getId(),
                    detail.getSummary().getLang(),
                    editingConceptId,
                    label,
                    localDefinition(detail),
                    existing,
                    source
            ));
        } else {
            String term = StringUtils.defaultIfBlank(StringUtils.normalizeSpace(searchTerm), label);
            searchTerm = term;
            propositions = new ArrayList<>(conceptAlignmentAdminService.searchPropositionsForConcept(
                    thesaurusViewBean.getId(),
                    detail.getSummary().getLang(),
                    editingConceptId,
                    term,
                    source
            ));
            markExisting();
        }
        markSearchDone(announce);
    }

    private void markSearchDone(boolean announce) {
        int count = propositions.size();
        String source = StringUtils.defaultString(selectedSourceName);
        String head;
        if (isComparing()) {
            head = count == 0
                    ? I18n.tr("java.ui.comparaisonTermineeAucunResultat")
                    : I18n.tr("java.ui.comparaisonTermineeResultatS", count);
        } else {
            head = count == 0
                    ? I18n.tr("java.ui.rechercheTermineeAucunResultat")
                    : I18n.tr("java.ui.rechercheTermineeResultatS", count);
        }
        statusMessage = StringUtils.isBlank(source) ? head : head + " · " + source;
        if (announce) {
            flashMessage = statusMessage;
            flashToken = String.valueOf(System.currentTimeMillis());
        }
        if (count == 0 && StringUtils.isBlank(errorMessage)) {
            errorMessage = I18n.tr("java.ui.aucunAlignementTrouve");
        }
    }

    public void addProposition(int index) {
        if (!isAvailable() || !isOpen() || index < 0 || index >= propositions.size()) {
            return;
        }
        Integer userId = userSession.getCurrentUserId();
        if (userId == null) {
            errorMessage = WriteUiMessages.UNAUTHORIZED_FALLBACK;
            return;
        }
        AlignmentProposition proposition = propositions.get(index);
        if (proposition.isAlreadyAligned()) {
            return;
        }
        boolean ok = conceptAlignmentAdminService.acceptProposition(
                thesaurusViewBean.getId(),
                proposition,
                userId,
                StringUtils.defaultString(userSession.getCurrentUsername())
        );
        if (!ok) {
            errorMessage = I18n.tr("java.ui.ajoutAlignementEchoue");
            return;
        }
        errorMessage = "";
        flashMessage = I18n.tr("java.ui.alignementAjoute");
        flashToken = String.valueOf(System.currentTimeMillis());
        thesaurusViewBean.reloadSelectedConcept();
        conceptSelectionContext.update(thesaurusViewBean.getId(), thesaurusViewBean.getSelectedConcept());
        markExisting();
    }

    public void replaceProposition() {
        if (!isAvailable() || !isOpen() || !isComparing()) {
            return;
        }
        Integer userId = userSession.getCurrentUserId();
        if (userId == null) {
            errorMessage = WriteUiMessages.UNAUTHORIZED_FALLBACK;
            return;
        }
        int index = parseAlignmentId(propositionToReplaceIndex);
        propositionToReplaceIndex = "";
        if (index < 0 || index >= propositions.size()) {
            return;
        }
        AlignmentProposition proposition = propositions.get(index);
        if (proposition.isAlreadyAligned()) {
            return;
        }
        boolean ok = conceptAlignmentAdminService.replaceAlignmentFromProposition(
                thesaurusViewBean.getId(),
                proposition,
                userId,
                StringUtils.defaultString(userSession.getCurrentUsername())
        );
        if (!ok) {
            errorMessage = I18n.tr("java.ui.remplacementAlignementEchoue");
            return;
        }
        errorMessage = "";
        flashMessage = I18n.tr("java.ui.alignementRemplace");
        flashToken = String.valueOf(System.currentTimeMillis());
        thesaurusViewBean.reloadSelectedConcept();
        conceptSelectionContext.update(thesaurusViewBean.getId(), thesaurusViewBean.getSelectedConcept());
        selectSource(selectedSourceId, false);
        flashMessage = I18n.tr("java.ui.alignementRemplace");
        flashToken = String.valueOf(System.currentTimeMillis());
    }

    public void deleteAlignment() {
        if (!isAvailable()) {
            return;
        }
        Integer userId = userSession.getCurrentUserId();
        if (userId == null) {
            return;
        }
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getSummary() == null) {
            return;
        }
        int alignmentId = parseAlignmentId(alignmentToDeleteId);
        alignmentToDeleteId = "";
        if (alignmentId <= 0) {
            return;
        }
        MutationResult result = conceptAlignmentMutationService.deleteAlignment(
                new DeleteAlignmentCommand(
                        thesaurusViewBean.getId(),
                        detail.getSummary().getConceptId(),
                        alignmentId,
                        userId,
                        StringUtils.defaultString(userSession.getCurrentUsername())
                )
        );
        if (result == null || !result.success()) {
            flashMessage = result != null ? result.message() : I18n.tr("java.ui.suppressionAlignementEchoue");
            flashToken = String.valueOf(System.currentTimeMillis());
            return;
        }
        flashMessage = I18n.tr("java.ui.alignementSupprime");
        flashToken = String.valueOf(System.currentTimeMillis());
        thesaurusViewBean.reloadSelectedConcept();
        conceptSelectionContext.update(thesaurusViewBean.getId(), thesaurusViewBean.getSelectedConcept());
        markExisting();
    }

    public void selectPropositionType(int index, int typeId) {
        if (!isOpen() || index < 0 || index >= propositions.size() || typeId <= 0) {
            return;
        }
        propositions.get(index).setAlignmentTypeId(typeId);
    }

    public boolean isSelectedSource(int sourceId) {
        return selectedSourceId == sourceId;
    }

    public String sourceKind(AlignmentSourceItem item) {
        if (item == null) {
            return "";
        }
        if (StringUtils.isNotBlank(item.getDescription())) {
            return item.getDescription();
        }
        return StringUtils.defaultString(item.getSourceType()).replace('_', ' ');
    }

    public String getSearchLabel() {
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getSummary() == null) {
            return "";
        }
        return StringUtils.defaultString(detail.getSummary().getPreferredLabel());
    }

    public String propositionTypeKey(AlignmentProposition proposition) {
        int typeId = proposition == null ? 1 : proposition.getAlignmentTypeId();
        return typeKey(typeId);
    }

    public String typeKey(int typeId) {
        return switch (typeId) {
            case 2 -> "closeMatch";
            case 3 -> "broadMatch";
            case 4 -> "relatedMatch";
            case 5 -> "narrowMatch";
            default -> "exactMatch";
        };
    }

    public String typeMessageKey(String typeKey) {
        String key = StringUtils.defaultString(typeKey).trim();
        if (key.startsWith("skos:")) {
            key = key.substring(5);
        }
        return switch (key.toLowerCase()) {
            case "closematch", "close" -> "concept.alignment.type.close";
            case "broadmatch", "broad" -> "concept.alignment.type.broad";
            case "relatedmatch", "related" -> "concept.alignment.type.related";
            case "narrowmatch", "narrow" -> "concept.alignment.type.narrow";
            default -> "concept.alignment.type.exact";
        };
    }

    public String typeMessageKey(int typeId) {
        return typeMessageKey(typeKey(typeId));
    }

    private void markExisting() {
        Set<String> uris = existingUris();
        for (AlignmentProposition proposition : propositions) {
            String uri = StringUtils.trimToEmpty(proposition.getTargetUri());
            proposition.setAlreadyAligned(!uri.isEmpty() && uris.contains(uri));
        }
    }

    private Set<String> existingUris() {
        Set<String> uris = new LinkedHashSet<>();
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getAlignmentGroups() == null) {
            return uris;
        }
        for (ConceptAlignmentGroup group : detail.getAlignmentGroups()) {
            if (group == null || group.items() == null) {
                continue;
            }
            for (ConceptAlignment alignment : group.items()) {
                String uri = StringUtils.trimToEmpty(alignment.uri());
                if (!uri.isEmpty()) {
                    uris.add(uri);
                }
            }
        }
        return uris;
    }

    private void reset(boolean keepFlash) {
        open = false;
        if (FICHE_CARD.equals(thesaurusViewBean.getFicheEditCard())) {
            thesaurusViewBean.setFicheEditCard(null);
        }
        editingConceptId = null;
        sources = new ArrayList<>();
        selectedSourceId = 0;
        selectedSourceName = "";
        propositions = new ArrayList<>();
        alignmentTypes = new ArrayList<>();
        errorMessage = "";
        statusMessage = "";
        mode = MODE_SEARCH;
        propositionToReplaceIndex = "";
        searchTerm = "";
        if (!keepFlash) {
            flashMessage = "";
            flashToken = "";
        }
    }

    private boolean matchesCurrentConcept() {
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getSummary() == null) {
            return false;
        }
        return Strings.CS.equals(editingConceptId, detail.getSummary().getConceptId());
    }

    private List<ConceptAlignment> currentAlignments() {
        List<ConceptAlignment> alignments = new ArrayList<>();
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getAlignmentGroups() == null) {
            return alignments;
        }
        for (ConceptAlignmentGroup group : detail.getAlignmentGroups()) {
            if (group == null || group.items() == null) {
                continue;
            }
            alignments.addAll(group.items());
        }
        return alignments;
    }

    private static String localDefinition(ConceptDetail detail) {
        if (detail == null || detail.getNotes() == null || detail.getSummary() == null) {
            return "";
        }
        String lang = StringUtils.defaultString(detail.getSummary().getLang());
        String fallback = "";
        for (var note : detail.getNotes()) {
            String preferred = preferredDefinition(note, lang);
            if (preferred != null) {
                return preferred;
            }
            fallback = firstFallbackDefinition(note, fallback);
        }
        return fallback;
    }

    private static String preferredDefinition(ConceptNote note, String lang) {
        if (!isUsableDefinition(note)) {
            return null;
        }
        return Strings.CI.equals(lang, note.lang()) ? note.value() : null;
    }

    private static String firstFallbackDefinition(ConceptNote note, String fallback) {
        if (!fallback.isEmpty() || !isUsableDefinition(note)) {
            return fallback;
        }
        return note.value();
    }

    private static boolean isUsableDefinition(ConceptNote note) {
        return note != null
                && "definition".equalsIgnoreCase(note.typeCode())
                && StringUtils.isNotBlank(note.value());
    }

    private static int parseAlignmentId(String rawId) {
        if (StringUtils.isBlank(rawId) || !StringUtils.isNumeric(rawId.trim())) {
            return -1;
        }
        return Integer.parseInt(rawId.trim());
    }

    private static List<AlignmentSourceItem> toItems(List<AlignementSource> active) {
        List<AlignmentSourceItem> items = new ArrayList<>();
        if (active == null) {
            return items;
        }
        for (AlignementSource source : active) {
            items.add(new AlignmentSourceItem(
                    source.getId(),
                    source.getSource(),
                    StringUtils.defaultString(source.getDescription()),
                    false,
                    false,
                    StringUtils.defaultString(source.getSource_filter()),
                    StringUtils.defaultString(source.getRequete())
            ));
        }
        return items;
    }
}
