package fr.cnrs.opentheso.concept.write.ui;

import fr.cnrs.opentheso.shared.ui.I18n;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.model.ConceptRelation;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.ui.ThesaurusViewBean;
import fr.cnrs.opentheso.concept.write.model.MutationOutcome;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddSynonymCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteSynonymCommand;
import fr.cnrs.opentheso.concept.write.model.command.RenamePreferredLabelCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateSynonymCommand;
import fr.cnrs.opentheso.concept.write.policy.ConceptWritePolicy;
import fr.cnrs.opentheso.concept.write.service.ConceptLexicalMutationService;
import fr.cnrs.opentheso.concept.write.service.ConceptLifecycleMutationService;
import fr.cnrs.opentheso.facet.write.model.command.AddFacetMemberCommand;
import fr.cnrs.opentheso.facet.write.model.command.RemoveFacetMemberCommand;
import fr.cnrs.opentheso.facet.write.service.FacetMutationService;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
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
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Édition inline du bloc Libellé et des facettes du bloc Branche, sans dialogue.
 */
@Getter
@Setter
@ViewScoped
@Named("conceptLabelBlockEditorBean")
@RequiredArgsConstructor
public class ConceptLabelBlockEditorBean implements Serializable {

    private final transient ThesaurusViewBean thesaurusViewBean;
    private final transient ConceptLifecycleMutationService conceptLifecycleMutationService;
    private final transient ConceptLexicalMutationService conceptLexicalMutationService;
    private final transient FacetMutationService facetMutationService;
    private final transient ConceptWritePolicy conceptWritePolicy;
    private final transient UserSession userSession;
    private final transient ThesaurusContext thesaurusContext;
    private final transient ConceptSelectionContext conceptSelectionContext;

    public static final String FIELD_PREF = "pref";
    public static final String FIELD_ALTS = "alts";
    public static final String FIELD_HIDDEN = "hidden";

    static final String FICHE_CARD = "contexte";
    static final String BRANCH_CARD = "branche";

    @Getter(AccessLevel.NONE)
    private boolean editing;
    private String editingConceptId;
    private String editingLang;
    private String preferredLabel;
    /**
     * Champ ouvert dans le bloc Libellés : {@link #FIELD_PREF}, {@link #FIELD_ALTS} ou {@link #FIELD_HIDDEN}.
     * Vide quand tout le bloc est ouvert (facettes, ancien mode). Les champs non ouverts gardent leurs valeurs
     * actuelles : l'enregistrement ne change donc que le champ édité.
     */
    @Setter(AccessLevel.NONE)
    private String editingField = "";
    private List<String> altLabels = new ArrayList<>();
    private List<String> hiddenLabels = new ArrayList<>();
    /**
     * Formes alternatives ou cachées modifiées sur place (ancienne valeur → nouvelle valeur) : à l'enregistrement,
     * le terme existant est mis à jour au lieu d'être supprimé puis recréé.
     */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private LinkedHashMap<String, String> labelRenames = new LinkedHashMap<>();
    private List<FacetEditRow> selectedFacets = new ArrayList<>();
    private boolean duplicateWarning;
    private String errorMessage;
    private String flashMessage;
    private String flashToken;

    public boolean isEditable() {
        return thesaurusViewBean.getSelectedConcept() != null
                && conceptWritePolicy.canMutateLexicalContent(
                        userSession, thesaurusViewBean.isSelectedConceptDeprecated());
    }

    public boolean isEditing() {
        releaseStaleEdit();
        return editing && FICHE_CARD.equals(thesaurusViewBean.getFicheEditCard());
    }

    /** Facettes du bloc Branche : ouvertes avec le libellé, ou seules depuis ce bloc. */
    public boolean isBranchEditing() {
        releaseStaleEdit();
        String card = thesaurusViewBean.getFicheEditCard();
        return editing && (FICHE_CARD.equals(card) || BRANCH_CARD.equals(card)
                || ConceptCollectionBlockEditorBean.FICHE_CARD.equals(card));
    }

    public void startBranchEditing() {
        startEditing();
        if (editing) {
            thesaurusViewBean.setFicheEditCard(BRANCH_CARD);
        }
    }

    /** Ouvre un seul champ du bloc Libellés (préférentiel, alternatifs ou cachés). */
    public void startEditingField(String field) {
        if (!FIELD_PREF.equals(field) && !FIELD_ALTS.equals(field) && !FIELD_HIDDEN.equals(field)) {
            return;
        }
        startEditing();
        if (editing) {
            editingField = field;
        }
    }

    /** Vrai si ce champ est ouvert (ou tout le bloc). */
    public boolean isFieldEditing(String field) {
        return isEditing() && (editingField.isEmpty() || Strings.CS.equals(editingField, field));
    }

    public void startEditing() {
        if (!isEditable()) {
            return;
        }
        editingField = "";
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getSummary() == null) {
            return;
        }
        editingConceptId = detail.getSummary().getConceptId();
        editingLang = resolveLang(detail);
        preferredLabel = editablePreferredLabel(detail);
        altLabels = copyLabels(detail.getSynonyms());
        hiddenLabels = copyLabels(detail.getHiddenSynonyms());
        labelRenames = new LinkedHashMap<>();
        selectedFacets = copyFacets(detail.getFacets());
        duplicateWarning = false;
        errorMessage = "";
        flashMessage = "";
        flashToken = "";
        editing = true;
        thesaurusViewBean.setFicheEditCard(FICHE_CARD);
        conceptSelectionContext.update(thesaurusViewBean.getId(), detail);
    }

    public void cancel() {
        resetForm(false);
    }

    public String getAltLabelsJson() {
        return toLabelsJson(altLabels);
    }

    public void setAltLabelsJson(String json) {
        parseLabelsJson(json).ifPresent(parsed -> altLabels = new ArrayList<>(parsed));
    }

    public String getHiddenLabelsJson() {
        return toLabelsJson(hiddenLabels);
    }

    public void setHiddenLabelsJson(String json) {
        parseLabelsJson(json).ifPresent(parsed -> hiddenLabels = new ArrayList<>(parsed));
    }

    public String getLabelRenamesJson() {
        return toRenamesJson(labelRenames);
    }

    public void setLabelRenamesJson(String json) {
        labelRenames = parseRenamesJson(json);
    }

    public String getSelectedFacetsJson() {
        return toFacetsJson(selectedFacets);
    }

    public void setSelectedFacetsJson(String json) {
        parseFacetsJson(json).ifPresent(parsed -> selectedFacets = parsed);
    }

    public void save() {
        saveInternal(false);
    }

    /** Enregistre les facettes sans recharger la fiche, le temps d'enregistrer aussi les collections. */
    public boolean saveWithoutClosing() {
        duplicateWarning = false;
        errorMessage = "";
        if (!prepareLabelSave()) {
            return false;
        }
        return persistLabelChanges(false, false);
    }

    public void closeQuietly() {
        editing = false;
    }

    public void saveForced() {
        saveInternal(true);
    }

    private void saveInternal(boolean forced) {
        duplicateWarning = false;
        errorMessage = "";
        if (!prepareLabelSave()) {
            return;
        }
        persistLabelChanges(forced, true);
    }

    private boolean prepareLabelSave() {
        if (!isEditable() || !isBranchEditing()) {
            return false;
        }
        if (userSession.getCurrentUserId() == null) {
            errorMessage = WriteUiMessages.UNAUTHORIZED_FALLBACK;
            return false;
        }
        ConceptDetail current = thesaurusViewBean.getSelectedConcept();
        if (current == null || current.getSummary() == null) {
            errorMessage = WriteUiMessages.UNAUTHORIZED_FALLBACK;
            return false;
        }
        if (StringUtils.trimToEmpty(preferredLabel).isEmpty()) {
            errorMessage = FIELD_ALTS.equals(editingField) || FIELD_HIDDEN.equals(editingField)
                    ? I18n.tr("java.ui.ajoutezAbordLibellePreferentielDansCette")
                    : I18n.tr("java.ui.libelleEstObligatoire");
            return false;
        }
        List<String> alts = orEmpty(altLabels);
        List<String> hidden = orEmpty(hiddenLabels);
        if (hasFoldedDuplicate(alts) || hasFoldedDuplicate(hidden)) {
            errorMessage = I18n.tr("java.ui.cetteFormeEstDejaUtiliseeSur");
            return false;
        }
        if (duplicatesPreferred(preferredLabel, alts) || duplicatesPreferred(preferredLabel, hidden)) {
            errorMessage = I18n.tr("java.ui.cetteFormeEstDejaUtiliseeComme");
            return false;
        }
        if (hasOverlap(alts, hidden)) {
            errorMessage = I18n.tr("java.ui.formeNePeutPasEtreFois");
            return false;
        }
        return true;
    }

    private boolean persistLabelChanges(boolean forced, boolean close) {
        ConceptDetail current = thesaurusViewBean.getSelectedConcept();
        LabelWriteContext ctx = new LabelWriteContext(
                thesaurusViewBean.getId(),
                current.getSummary().getConceptId(),
                resolveLang(current),
                userSession.getCurrentUserId(),
                StringUtils.defaultString(userSession.getCurrentUsername()),
                forced);
        DirtyUpdate dirty = renamePreferredIfNeeded(current, ctx, false);
        if (!dirty.ok) {
            return false;
        }
        dirty = syncSynonyms(current, ctx, dirty.dirty);
        if (!dirty.ok) {
            return false;
        }
        if (!syncFacets(current, ctx, dirty.dirty).ok) {
            return false;
        }
        if (close) {
            finishSuccess();
        }
        return true;
    }

    private DirtyUpdate renamePreferredIfNeeded(ConceptDetail current, LabelWriteContext ctx, boolean dirty) {
        String pref = StringUtils.trimToEmpty(preferredLabel);
        String currentPref = StringUtils.trimToEmpty(current.getSummary().getPreferredLabel());
        if (Strings.CS.equals(pref, currentPref)) {
            return DirtyUpdate.of(dirty);
        }
        MutationResult renamed = conceptLifecycleMutationService.renamePreferredLabel(
                new RenamePreferredLabelCommand(
                        ctx.thesaurusId(),
                        ctx.conceptId(),
                        ctx.lang(),
                        ctx.userId(),
                        ctx.contributor(),
                        pref,
                        "",
                        ctx.forced()));
        if (!applyResult(renamed, dirty)) {
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private DirtyUpdate syncSynonyms(ConceptDetail current, LabelWriteContext ctx, boolean dirty) {
        List<String> oldAlts = new ArrayList<>(orEmpty(current.getSynonyms()));
        List<String> oldHidden = new ArrayList<>(orEmpty(current.getHiddenSynonyms()));
        DirtyUpdate next = applyRenames(ctx, oldAlts, oldHidden, dirty);
        if (!next.ok) {
            return DirtyUpdate.fail();
        }
        dirty = next.dirty;
        SynonymSets sets = SynonymSets.from(
                oldAlts,
                oldHidden,
                orEmpty(altLabels),
                orEmpty(hiddenLabels));
        next = deleteRemovedSynonyms(ctx, sets, dirty);
        if (!next.ok) {
            return DirtyUpdate.fail();
        }
        dirty = next.dirty;
        next = hideExistingAlts(ctx, sets, dirty);
        if (!next.ok) {
            return DirtyUpdate.fail();
        }
        dirty = next.dirty;
        next = unhideExistingHidden(ctx, sets, dirty);
        if (!next.ok) {
            return DirtyUpdate.fail();
        }
        dirty = next.dirty;
        next = addMissingAlts(ctx, sets, dirty);
        if (!next.ok) {
            return DirtyUpdate.fail();
        }
        return addMissingHidden(ctx, sets, next.dirty);
    }

    /**
     * Applique les modifications sur place : l'ancienne forme doit exister et avoir disparu de la saisie,
     * la nouvelle doit y figurer sans exister déjà. Les listes « anciennes » sont mises à jour pour que la
     * synchronisation qui suit ne supprime ni ne recrée ces termes.
     */
    private DirtyUpdate applyRenames(
            LabelWriteContext ctx, List<String> oldAlts, List<String> oldHidden, boolean dirty) {
        if (labelRenames == null || labelRenames.isEmpty()) {
            return DirtyUpdate.of(dirty);
        }
        List<String> newAlts = orEmpty(altLabels);
        List<String> newHidden = orEmpty(hiddenLabels);
        for (Map.Entry<String, String> rename : labelRenames.entrySet()) {
            String from = rename.getKey();
            String to = rename.getValue();
            boolean wasHidden = oldHidden.contains(from);
            boolean existed = wasHidden || oldAlts.contains(from);
            boolean hidden = newHidden.contains(to);
            boolean kept = newAlts.contains(from) || newHidden.contains(from);
            boolean present = hidden || newAlts.contains(to);
            boolean taken = oldAlts.contains(to) || oldHidden.contains(to);
            if (!existed || kept || !present || taken) {
                continue;
            }
            MutationResult updated = conceptLexicalMutationService.updateSynonym(new UpdateSynonymCommand(
                    ctx.thesaurusId(), ctx.conceptId(), ctx.lang(), from, to, hidden,
                    ctx.userId(), ctx.contributor(), ctx.forced()));
            if (!applyResult(updated, dirty)) {
                return DirtyUpdate.fail();
            }
            dirty = true;
            (wasHidden ? oldHidden : oldAlts).remove(from);
            (hidden ? oldHidden : oldAlts).add(to);
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate deleteRemovedSynonyms(LabelWriteContext ctx, SynonymSets sets, boolean dirty) {
        for (String value : sets.oldAll()) {
            DirtyUpdate next = deleteRemovedSynonym(ctx, value, sets.newAll(), dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate deleteRemovedSynonym(LabelWriteContext ctx, String value, Set<String> newAll, boolean dirty) {
        if (newAll.contains(value)) {
            return DirtyUpdate.of(dirty);
        }
        MutationResult deleted = conceptLexicalMutationService.deleteSynonym(new DeleteSynonymCommand(
                ctx.thesaurusId(), ctx.conceptId(), ctx.lang(), value, ctx.userId(), ctx.contributor()));
        if (!applyResult(deleted, dirty)) {
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private DirtyUpdate hideExistingAlts(LabelWriteContext ctx, SynonymSets sets, boolean dirty) {
        for (String value : sets.oldAltSet()) {
            DirtyUpdate next = hideExistingAlt(ctx, value, sets, dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate hideExistingAlt(LabelWriteContext ctx, String value, SynonymSets sets, boolean dirty) {
        if (!sets.newHiddenSet().contains(value) || sets.newAltSet().contains(value)) {
            return DirtyUpdate.of(dirty);
        }
        return applySynonymUpdate(ctx, value, true, dirty);
    }

    private DirtyUpdate unhideExistingHidden(LabelWriteContext ctx, SynonymSets sets, boolean dirty) {
        for (String value : sets.oldHiddenSet()) {
            DirtyUpdate next = unhideExistingHiddenValue(ctx, value, sets, dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate unhideExistingHiddenValue(LabelWriteContext ctx, String value, SynonymSets sets, boolean dirty) {
        if (!sets.newAltSet().contains(value) || sets.newHiddenSet().contains(value)) {
            return DirtyUpdate.of(dirty);
        }
        return applySynonymUpdate(ctx, value, false, dirty);
    }

    private DirtyUpdate applySynonymUpdate(LabelWriteContext ctx, String value, boolean hidden, boolean dirty) {
        MutationResult updated = conceptLexicalMutationService.updateSynonym(new UpdateSynonymCommand(
                ctx.thesaurusId(), ctx.conceptId(), ctx.lang(), value, value, hidden,
                ctx.userId(), ctx.contributor(), ctx.forced()));
        if (!applyResult(updated, dirty)) {
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private DirtyUpdate addMissingAlts(LabelWriteContext ctx, SynonymSets sets, boolean dirty) {
        for (String value : sets.newAlts()) {
            DirtyUpdate next = addMissingSynonym(ctx, value, false, sets.oldAll(), dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate addMissingHidden(LabelWriteContext ctx, SynonymSets sets, boolean dirty) {
        for (String value : sets.newHidden()) {
            DirtyUpdate next = addMissingSynonym(ctx, value, true, sets.oldAll(), dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate addMissingSynonym(
            LabelWriteContext ctx, String value, boolean hidden, Set<String> oldAll, boolean dirty) {
        if (oldAll.contains(value)) {
            return DirtyUpdate.of(dirty);
        }
        MutationResult added = conceptLexicalMutationService.addSynonym(new AddSynonymCommand(
                ctx.thesaurusId(), ctx.conceptId(), ctx.lang(), value, hidden,
                ctx.userId(), ctx.contributor(), ctx.forced()));
        if (!applyResult(added, dirty)) {
            dropRejectedLabel(hidden, value);
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private void dropRejectedLabel(boolean hidden, String value) {
        List<String> target = hidden ? hiddenLabels : altLabels;
        if (target != null) {
            target.remove(value);
        }
    }

    private DirtyUpdate syncFacets(ConceptDetail current, LabelWriteContext ctx, boolean dirty) {
        Set<String> oldFacetIds = current.getFacets() == null
                ? Set.of()
                : current.getFacets().stream()
                        .map(ConceptRelation::getConceptId)
                        .filter(StringUtils::isNotBlank)
                        .collect(Collectors.toCollection(LinkedHashSet::new));
        DirtyUpdate next = removeUnselectedFacets(ctx, oldFacetIds, selectedFacetIds(), dirty);
        if (!next.ok) {
            return DirtyUpdate.fail();
        }
        return addSelectedFacets(ctx, oldFacetIds, next.dirty);
    }

    private DirtyUpdate removeUnselectedFacets(
            LabelWriteContext ctx, Set<String> oldFacetIds, Set<String> newFacetIds, boolean dirty) {
        for (String facetId : oldFacetIds) {
            DirtyUpdate next = removeUnselectedFacet(ctx, facetId, newFacetIds, dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate removeUnselectedFacet(
            LabelWriteContext ctx, String facetId, Set<String> newFacetIds, boolean dirty) {
        if (newFacetIds.contains(facetId)) {
            return DirtyUpdate.of(dirty);
        }
        MutationResult removed = facetMutationService.removeMember(
                new RemoveFacetMemberCommand(ctx.thesaurusId(), facetId, ctx.conceptId(), false));
        if (!applyResult(removed, dirty)) {
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private DirtyUpdate addSelectedFacets(LabelWriteContext ctx, Set<String> oldFacetIds, boolean dirty) {
        for (FacetEditRow row : selectedFacets) {
            DirtyUpdate next = addSelectedFacet(ctx, row, oldFacetIds, dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate addSelectedFacet(LabelWriteContext ctx, FacetEditRow row, Set<String> oldFacetIds, boolean dirty) {
        if (row == null || StringUtils.isBlank(row.getId()) || oldFacetIds.contains(row.getId())) {
            return DirtyUpdate.of(dirty);
        }
        MutationResult added = facetMutationService.addMember(
                new AddFacetMemberCommand(ctx.thesaurusId(), row.getId(), ctx.conceptId(), false));
        if (!applyResult(added, dirty)) {
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private boolean applyResult(MutationResult result, boolean dirty) {
        if (result == null) {
            errorMessage = I18n.tr("java.ui.enregistrementEchoue");
            reloadIfDirty(dirty);
            return false;
        }
        if (result.outcome() == MutationOutcome.OK) {
            return true;
        }
        if (result.outcome() == MutationOutcome.DUPLICATE_LABEL) {
            duplicateWarning = true;
            errorMessage = StringUtils.defaultIfBlank(
                    result.message(), I18n.tr("java.ui.ceLibelleExisteDejaEnregistrerQuand"));
            reloadIfDirty(dirty);
            return false;
        }
        errorMessage = StringUtils.defaultIfBlank(result.message(), I18n.tr("java.ui.enregistrementEchoue"));
        reloadIfDirty(dirty);
        return false;
    }

    private void finishSuccess() {
        boolean branchOnly = BRANCH_CARD.equals(thesaurusViewBean.getFicheEditCard());
        editing = false;
        editingField = "";
        clearOwnedEditCard();
        duplicateWarning = false;
        errorMessage = "";
        flashMessage = branchOnly ? I18n.tr("java.ui.brancheEnregistree") : I18n.tr("java.ui.libelleEnregistre");
        flashToken = String.valueOf(System.currentTimeMillis());
        thesaurusViewBean.reloadSelectedConcept();
        conceptSelectionContext.update(thesaurusViewBean.getId(), thesaurusViewBean.getSelectedConcept());
        if (branchOnly) {
            ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
            if (detail != null && detail.getSummary() != null) {
                thesaurusViewBean.reloadTreeRevealing(detail.getSummary().getConceptId());
            }
        }
    }

    private void reloadIfDirty(boolean dirty) {
        if (dirty) {
            thesaurusViewBean.reloadSelectedConcept();
        }
    }

    private static String editablePreferredLabel(ConceptDetail detail) {
        String label = StringUtils.defaultString(detail.getSummary().getPreferredLabel()).trim();
        String conceptId = StringUtils.defaultString(detail.getSummary().getConceptId()).trim();
        if (StringUtils.isNotBlank(conceptId) && label.equals("(" + conceptId + ")")) {
            return "";
        }
        return label;
    }

    private void releaseStaleEdit() {
        if (editing && !matchesCurrentConcept()) {
            resetForm(false);
        }
    }

    private void clearOwnedEditCard() {
        String card = thesaurusViewBean.getFicheEditCard();
        if (FICHE_CARD.equals(card) || BRANCH_CARD.equals(card)) {
            thesaurusViewBean.setFicheEditCard(null);
        }
    }

    private void resetForm(boolean keepFlash) {
        editing = false;
        editingField = "";
        clearOwnedEditCard();
        editingConceptId = null;
        editingLang = null;
        preferredLabel = "";
        altLabels = new ArrayList<>();
        hiddenLabels = new ArrayList<>();
        labelRenames = new LinkedHashMap<>();
        selectedFacets = new ArrayList<>();
        duplicateWarning = false;
        errorMessage = "";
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
        return Strings.CS.equals(editingConceptId, detail.getSummary().getConceptId())
                && Strings.CS.equals(editingLang, resolveLang(detail));
    }

    private String resolveLang(ConceptDetail detail) {
        String lang = detail.getSummary() == null ? null : detail.getSummary().getLang();
        if (StringUtils.isNotBlank(lang)) {
            return lang;
        }
        lang = thesaurusViewBean.getSelectedLang();
        if (StringUtils.isNotBlank(lang)) {
            return lang;
        }
        return thesaurusContext.resolveWorkLanguage();
    }

    private static final ObjectMapper FACET_JSON = new ObjectMapper();

    static String toLabelsJson(List<String> values) {
        List<String> cleaned = orEmpty(values);
        if (cleaned.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < cleaned.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(jsonQuote(cleaned.get(i)));
        }
        return sb.append(']').toString();
    }

    static Optional<List<String>> parseLabelsJson(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return Optional.of(List.of());
        }
        try {
            JsonNode root = FACET_JSON.readTree(trimmed);
            if (!root.isArray()) {
                return Optional.empty();
            }
            LinkedHashSet<String> values = new LinkedHashSet<>();
            for (JsonNode node : root) {
                if (node == null || !node.isTextual()) {
                    continue;
                }
                String value = StringUtils.trimToEmpty(node.asText());
                if (!value.isEmpty()) {
                    values.add(value);
                }
            }
            return Optional.of(List.copyOf(values));
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    static String toRenamesJson(Map<String, String> renames) {
        if (renames == null || renames.isEmpty()) {
            return "{}";
        }
        try {
            return FACET_JSON.writeValueAsString(renames);
        } catch (Exception e) {
            return "{}";
        }
    }

    static LinkedHashMap<String, String> parseRenamesJson(String raw) {
        LinkedHashMap<String, String> renames = new LinkedHashMap<>();
        if (StringUtils.isBlank(raw)) {
            return renames;
        }
        try {
            JsonNode root = FACET_JSON.readTree(raw.trim());
            if (root == null || !root.isObject()) {
                return renames;
            }
            root.fields().forEachRemaining(entry -> {
                String from = StringUtils.trimToEmpty(entry.getKey());
                String to = entry.getValue() != null && entry.getValue().isTextual()
                        ? StringUtils.trimToEmpty(entry.getValue().asText())
                        : "";
                if (!from.isEmpty() && !to.isEmpty() && !Strings.CS.equals(from, to)) {
                    renames.put(from, to);
                }
            });
        } catch (Exception ignored) {
            renames.clear();
        }
        return renames;
    }

    private static List<String> copyLabels(List<String> values) {
        return new ArrayList<>(orEmpty(values));
    }

    static String toFacetsJson(List<FacetEditRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (FacetEditRow row : rows) {
            if (row == null || StringUtils.isBlank(row.getId())) {
                continue;
            }
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append("{\"id\":").append(jsonQuote(row.getId()))
                    .append(",\"label\":").append(jsonQuote(row.getDisplayLabel()));
            if (StringUtils.isNotBlank(row.getRole())) {
                sb.append(",\"role\":").append(jsonQuote(row.getRole()));
            }
            sb.append('}');
        }
        return sb.append(']').toString();
    }

    static Optional<List<FacetEditRow>> parseFacetsJson(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || "[]".equals(trimmed)) {
            return Optional.of(new ArrayList<>());
        }
        try {
            JsonNode root = FACET_JSON.readTree(trimmed);
            if (!root.isArray()) {
                return Optional.empty();
            }
            List<FacetEditRow> rows = new ArrayList<>();
            LinkedHashSet<String> seen = new LinkedHashSet<>();
            for (JsonNode node : root) {
                addParsedFacet(rows, seen, node);
            }
            return Optional.of(rows);
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    private static void addParsedFacet(List<FacetEditRow> rows, Set<String> seen, JsonNode node) {
        if (node == null || !node.isObject()) {
            return;
        }
        String id = node.path("id").asText("");
        if (StringUtils.isBlank(id) || !seen.add(id)) {
            return;
        }
        FacetEditRow row = new FacetEditRow(id, node.path("label").asText(""));
        String role = node.path("role").asText("");
        if (StringUtils.isNotBlank(role)) {
            row.setRole(role);
        }
        rows.add(row);
    }

    private static String jsonQuote(String value) {
        String escaped = StringUtils.defaultString(value)
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
        return "\"" + escaped + "\"";
    }

    private Set<String> selectedFacetIds() {
        return selectedFacets.stream()
                .map(FacetEditRow::getId)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static List<FacetEditRow> copyFacets(List<ConceptRelation> facets) {
        if (facets == null || facets.isEmpty()) {
            return new ArrayList<>();
        }
        List<FacetEditRow> rows = new ArrayList<>();
        for (ConceptRelation facet : facets) {
            if (facet == null || StringUtils.isBlank(facet.getConceptId())) {
                continue;
            }
            rows.add(new FacetEditRow(facet.getConceptId(), facet.getDisplayLabel()));
        }
        return rows;
    }

    static List<String> parseCsv(String raw) {
        if (StringUtils.isBlank(raw)) {
            return List.of();
        }
        LinkedHashSet<String> values = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String trimmed = StringUtils.trimToEmpty(part);
            if (!trimmed.isEmpty()) {
                values.add(trimmed);
            }
        }
        return List.copyOf(values);
    }

    static String joinCsv(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return values.stream()
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.joining(", "));
    }

    private static List<String> orEmpty(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<String> cleaned = new ArrayList<>();
        for (String value : values) {
            String trimmed = StringUtils.trimToEmpty(value);
            if (!trimmed.isEmpty()) {
                cleaned.add(trimmed);
            }
        }
        return cleaned;
    }

    private static boolean hasOverlap(List<String> alts, List<String> hidden) {
        Set<String> altSet = foldedKeys(alts);
        for (String value : hidden) {
            if (altSet.contains(labelKey(value))) {
                return true;
            }
        }
        return false;
    }

    private static boolean duplicatesPreferred(String preferred, List<String> values) {
        String key = labelKey(preferred);
        return !key.isEmpty() && foldedKeys(values).contains(key);
    }

    private static boolean hasFoldedDuplicate(List<String> values) {
        return foldedKeys(values).size() < values.size();
    }

    private static Set<String> foldedKeys(List<String> values) {
        Set<String> keys = new LinkedHashSet<>();
        for (String value : values) {
            String key = labelKey(value);
            if (!key.isEmpty()) {
                keys.add(key);
            }
        }
        return keys;
    }

    private static String labelKey(String value) {
        String folded = Normalizer.normalize(StringUtils.trimToEmpty(value), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return folded.toLowerCase(Locale.ROOT);
    }

    private static Set<String> union(Set<String> left, Set<String> right) {
        LinkedHashSet<String> all = new LinkedHashSet<>(left);
        all.addAll(right);
        return all;
    }

    private record LabelWriteContext(
            String thesaurusId,
            String conceptId,
            String lang,
            int userId,
            String contributor,
            boolean forced
    ) {
    }

    private record SynonymSets(
            List<String> newAlts,
            List<String> newHidden,
            Set<String> oldAltSet,
            Set<String> oldHiddenSet,
            Set<String> newAltSet,
            Set<String> newHiddenSet
    ) {
        static SynonymSets from(
                List<String> oldAlts, List<String> oldHidden, List<String> newAlts, List<String> newHidden) {
            return new SynonymSets(
                    newAlts,
                    newHidden,
                    new LinkedHashSet<>(oldAlts),
                    new LinkedHashSet<>(oldHidden),
                    new LinkedHashSet<>(newAlts),
                    new LinkedHashSet<>(newHidden));
        }

        Set<String> oldAll() {
            return union(oldAltSet, oldHiddenSet);
        }

        Set<String> newAll() {
            return union(newAltSet, newHiddenSet);
        }
    }
}
