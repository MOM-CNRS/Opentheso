package fr.cnrs.opentheso.concept.write.ui;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.model.ConceptAlignment;
import fr.cnrs.opentheso.concept.model.ConceptAlignmentGroup;
import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.ui.ThesaurusViewBean;
import fr.cnrs.opentheso.concept.write.model.ConceptWriteAlignmentType;
import fr.cnrs.opentheso.concept.write.model.MutationOutcome;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddManualAlignmentCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteAlignmentCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateAlignmentCommand;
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
import org.apache.commons.lang3.math.NumberUtils;
import org.apache.commons.lang3.Strings;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Édition inline du bloc Alignement (maquette : URI + type + source).
 */
@Getter
@Setter
@ViewScoped
@Named("conceptAlignmentBlockEditorBean")
@RequiredArgsConstructor
public class ConceptAlignmentBlockEditorBean implements Serializable {

    static final String FICHE_CARD = "alignementEdit";

    private final transient ThesaurusViewBean thesaurusViewBean;
    private final transient ConceptAlignmentMutationService conceptAlignmentMutationService;
    private final transient ConceptWritePolicy conceptWritePolicy;
    private final transient UserSession userSession;
    private final transient ConceptSelectionContext conceptSelectionContext;

    @Getter(AccessLevel.NONE)
    private boolean editing;
    private String editingConceptId;
    private List<AlignmentBlockEditRow> rows = new ArrayList<>();
    private List<ConceptWriteAlignmentType> alignmentTypes = new ArrayList<>();
    private String errorMessage;
    private String flashMessage;
    private String flashToken;
    /** Ligne mise en avant à l'ouverture (nouvel alignement ou alignement à modifier) ; -1 si aucune. */
    private int focusIndex = -1;

    public boolean isEditable() {
        return thesaurusViewBean.getSelectedConcept() != null
                && conceptWritePolicy.canMutateAlignments(
                        userSession, thesaurusViewBean.isSelectedConceptDeprecated());
    }

    public boolean isEditing() {
        if (editing && !matchesCurrentConcept()) {
            resetForm(false);
        }
        return editing && FICHE_CARD.equals(thesaurusViewBean.getFicheEditCard());
    }

    public void startEditing() {
        if (!isEditable()) {
            return;
        }
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getSummary() == null) {
            return;
        }
        editingConceptId = detail.getSummary().getConceptId();
        alignmentTypes = conceptAlignmentMutationService.listAlignmentTypes();
        rows = copyRows(detail);
        if (rows.isEmpty()) {
            rows.add(newRow());
        }
        errorMessage = "";
        flashMessage = "";
        flashToken = "";
        focusIndex = -1;
        editing = true;
        thesaurusViewBean.setFicheEditCard(FICHE_CARD);
        conceptSelectionContext.update(thesaurusViewBean.getId(), detail);
    }

    /** « Ajouter un alignement » : l'éditeur s'ouvre sur une nouvelle ligne vide, placée en dernier. */
    public void startAdding() {
        startEditing();
        if (!editing) {
            return;
        }
        boolean onlyBlank = rows.size() == 1 && !rows.get(0).isExisting();
        if (!onlyBlank) {
            rows.add(newRow());
        }
        focusIndex = rows.size() - 1;
    }

    /** Crayon d'un alignement : l'éditeur s'ouvre sur cet alignement, mis en avant. */
    public void startEditingAlignment(String alignmentId) {
        startEditing();
        if (!editing) {
            return;
        }
        focusIndex = -1;
        int id = NumberUtils.toInt(StringUtils.trimToEmpty(alignmentId), -1);
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).isExisting() && rows.get(i).getAlignmentId() == id) {
                focusIndex = i;
                break;
            }
        }
    }

    public boolean isFocused(int index) {
        return index == focusIndex;
    }

    public void cancel() {
        resetForm(false);
    }

    public void addRow() {
        if (!isEditing()) {
            return;
        }
        rows.add(newRow());
        focusIndex = rows.size() - 1;
    }

    public void setRowType(int index, int typeId) {
        if (!isEditing() || index < 0 || index >= rows.size() || typeId <= 0) {
            return;
        }
        rows.get(index).setTypeId(typeId);
    }

    public void removeRow(int index) {
        if (!isEditing() || index < 0 || index >= rows.size()) {
            return;
        }
        rows.remove(index);
        if (rows.isEmpty()) {
            rows.add(newRow());
        }
        if (focusIndex == index) {
            focusIndex = -1;
        } else if (focusIndex > index) {
            focusIndex--;
        }
    }

    public void save() {
        errorMessage = "";
        if (!isEditable() || !isEditing()) {
            return;
        }
        Integer userId = userSession.getCurrentUserId();
        if (userId == null) {
            errorMessage = WriteUiMessages.UNAUTHORIZED_FALLBACK;
            return;
        }
        ConceptDetail current = thesaurusViewBean.getSelectedConcept();
        if (current == null || current.getSummary() == null) {
            errorMessage = WriteUiMessages.UNAUTHORIZED_FALLBACK;
            return;
        }

        Optional<List<AlignmentBlockEditRow>> kept = collectKeptRows();
        if (kept.isEmpty()) {
            return;
        }

        AlignmentWriteContext ctx = new AlignmentWriteContext(
                thesaurusViewBean.getId(),
                current.getSummary().getConceptId(),
                userId,
                StringUtils.defaultString(userSession.getCurrentUsername()));
        DirtyUpdate dirty = deleteRemovedAlignments(current, ctx, keptAlignmentIds(kept.get()), false);
        if (!dirty.ok) {
            return;
        }
        if (!persistKeptAlignments(kept.get(), ctx, dirty.dirty).ok) {
            return;
        }

        finishSuccess();
    }

    private Optional<List<AlignmentBlockEditRow>> collectKeptRows() {
        List<AlignmentBlockEditRow> kept = new ArrayList<>();
        Set<String> seenUris = new LinkedHashSet<>();
        for (AlignmentBlockEditRow row : rows) {
            if (!acceptKeptRow(row, kept, seenUris)) {
                return Optional.empty();
            }
        }
        return Optional.of(kept);
    }

    private boolean acceptKeptRow(
            AlignmentBlockEditRow row, List<AlignmentBlockEditRow> kept, Set<String> seenUris) {
        if (row == null) {
            return true;
        }
        String uri = StringUtils.trimToEmpty(row.getUri());
        if (uri.isEmpty()) {
            if (row.isExisting()) {
                errorMessage = I18n.tr("java.ui.uriEstObligatoire");
                return false;
            }
            return true;
        }
        if (row.getTypeId() <= 0) {
            errorMessage = I18n.tr("java.ui.typeAlignementEstObligatoire");
            return false;
        }
        if (!seenUris.add(uri.toLowerCase())) {
            errorMessage = I18n.tr("java.ui.chaqueUriNePeutApparaitreQu");
            return false;
        }
        kept.add(row);
        return true;
    }

    private static Set<Integer> keptAlignmentIds(List<AlignmentBlockEditRow> kept) {
        Set<Integer> keptIds = new LinkedHashSet<>();
        for (AlignmentBlockEditRow row : kept) {
            if (row.isExisting() && row.getAlignmentId() > 0) {
                keptIds.add(row.getAlignmentId());
            }
        }
        return keptIds;
    }

    private DirtyUpdate deleteRemovedAlignments(
            ConceptDetail current, AlignmentWriteContext ctx, Set<Integer> keptIds, boolean dirty) {
        for (ConceptAlignment alignment : flatten(current)) {
            DirtyUpdate next = deleteRemovedAlignment(alignment, ctx, keptIds, dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate deleteRemovedAlignment(
            ConceptAlignment alignment, AlignmentWriteContext ctx, Set<Integer> keptIds, boolean dirty) {
        int id = parseAlignmentId(alignment.id());
        if (id <= 0 || keptIds.contains(id)) {
            return DirtyUpdate.of(dirty);
        }
        MutationResult deleted = conceptAlignmentMutationService.deleteAlignment(
                new DeleteAlignmentCommand(ctx.thesaurusId(), ctx.conceptId(), id, ctx.userId(), ctx.contributor()));
        if (!applyResult(deleted, dirty)) {
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private DirtyUpdate persistKeptAlignments(
            List<AlignmentBlockEditRow> kept, AlignmentWriteContext ctx, boolean dirty) {
        for (AlignmentBlockEditRow row : kept) {
            DirtyUpdate next = persistKeptAlignment(row, ctx, dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate persistKeptAlignment(AlignmentBlockEditRow row, AlignmentWriteContext ctx, boolean dirty) {
        MutationResult result;
        if (row.isExisting() && row.getAlignmentId() > 0) {
            result = conceptAlignmentMutationService.updateAlignment(
                    new UpdateAlignmentCommand(
                            ctx.thesaurusId(),
                            ctx.conceptId(),
                            row.getAlignmentId(),
                            row.getTypeId(),
                            row.getUri(),
                            StringUtils.trimToEmpty(row.getSource()),
                            ctx.userId(),
                            ctx.contributor()));
        } else {
            result = conceptAlignmentMutationService.addManualAlignment(
                    new AddManualAlignmentCommand(
                            ctx.thesaurusId(),
                            ctx.conceptId(),
                            row.getTypeId(),
                            row.getUri(),
                            StringUtils.trimToEmpty(row.getSource()),
                            ctx.userId(),
                            ctx.contributor()));
        }
        if (!applyResult(result, dirty)) {
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private AlignmentBlockEditRow newRow() {
        return new AlignmentBlockEditRow(0, defaultTypeId(), "", "", false);
    }

    private int defaultTypeId() {
        return alignmentTypes.stream()
                .filter(type -> type.getId() == 1)
                .map(ConceptWriteAlignmentType::getId)
                .findFirst()
                .orElse(alignmentTypes.isEmpty() ? 1 : alignmentTypes.get(0).getId());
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
        errorMessage = StringUtils.defaultIfBlank(result.message(), I18n.tr("java.ui.enregistrementEchoue"));
        reloadIfDirty(dirty);
        return false;
    }

    private void finishSuccess() {
        editing = false;
        if (FICHE_CARD.equals(thesaurusViewBean.getFicheEditCard())) {
            thesaurusViewBean.setFicheEditCard(null);
        }
        errorMessage = "";
        flashMessage = I18n.tr("java.ui.alignementsEnregistres");
        flashToken = String.valueOf(System.currentTimeMillis());
        thesaurusViewBean.reloadSelectedConcept();
        conceptSelectionContext.update(thesaurusViewBean.getId(), thesaurusViewBean.getSelectedConcept());
    }

    private void reloadIfDirty(boolean dirty) {
        if (dirty) {
            thesaurusViewBean.reloadSelectedConcept();
        }
    }

    private void resetForm(boolean keepFlash) {
        editing = false;
        if (FICHE_CARD.equals(thesaurusViewBean.getFicheEditCard())) {
            thesaurusViewBean.setFicheEditCard(null);
        }
        editingConceptId = null;
        focusIndex = -1;
        rows = new ArrayList<>();
        alignmentTypes = new ArrayList<>();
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
        return Strings.CS.equals(editingConceptId, detail.getSummary().getConceptId());
    }

    private static List<AlignmentBlockEditRow> copyRows(ConceptDetail detail) {
        List<AlignmentBlockEditRow> copied = new ArrayList<>();
        for (ConceptAlignment alignment : flatten(detail)) {
            copied.add(new AlignmentBlockEditRow(
                    parseAlignmentId(alignment.id()),
                    alignment.typeId(),
                    StringUtils.defaultString(alignment.uri()),
                    StringUtils.defaultString(alignment.sourceName()),
                    true
            ));
        }
        return copied;
    }

    private static List<ConceptAlignment> flatten(ConceptDetail detail) {
        List<ConceptAlignment> alignments = new ArrayList<>();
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

    private static int parseAlignmentId(String rawId) {
        if (StringUtils.isBlank(rawId) || !StringUtils.isNumeric(rawId.trim())) {
            return 0;
        }
        return Integer.parseInt(rawId.trim());
    }

    private record AlignmentWriteContext(String thesaurusId, String conceptId, int userId, String contributor) {
    }
}
