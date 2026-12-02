package fr.cnrs.opentheso.concept.write.ui;

import fr.cnrs.opentheso.utils.StringUtils;
import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.model.ConceptExternalResourceItem;
import fr.cnrs.opentheso.concept.model.ConceptGpsPoint;
import fr.cnrs.opentheso.concept.model.ConceptImageItem;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.ui.ThesaurusViewBean;
import fr.cnrs.opentheso.concept.write.model.MutationOutcome;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddConceptImageCommand;
import fr.cnrs.opentheso.concept.write.model.command.AddExternalResourceCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteConceptImageCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteExternalResourceCommand;
import fr.cnrs.opentheso.concept.write.model.command.ReplaceGpsCoordinatesCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateConceptImageCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateExternalResourceCommand;
import fr.cnrs.opentheso.concept.write.policy.ConceptWritePolicy;
import fr.cnrs.opentheso.concept.write.service.ConceptMediaMutationService;
import fr.cnrs.opentheso.shared.ui.UserSession;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Édition inline par champ du bloc Ressources externes (liens, images, GPS).
 */
@Getter
@Setter
@ViewScoped
@Named("conceptResourceBlockEditorBean")
@RequiredArgsConstructor
public class ConceptResourceBlockEditorBean implements Serializable {

    static final String CARD_LINKS = "resLiens";
    static final String CARD_IMAGES = "resImages";
    static final String CARD_GPS = "resGps";
    static final String CARD_BLOCK = "ressources";

    private final transient ThesaurusViewBean thesaurusViewBean;
    private final transient ConceptMediaMutationService conceptMediaMutationService;
    private final transient ConceptWritePolicy conceptWritePolicy;
    private final transient UserSession userSession;
    private final transient ConceptSelectionContext conceptSelectionContext;

    @Getter(AccessLevel.NONE)
    private boolean editing;
    private String editingConceptId;
    private String editingSection;
    private List<ExternalResourceEditRow> resourceRows = new ArrayList<>();
    private List<ImageEditRow> imageRows = new ArrayList<>();
    private List<GpsEditRow> gpsRows = new ArrayList<>();
    private String clickLatitude;
    private String clickLongitude;
    private String errorMessage;
    private String flashMessage;
    private String flashToken;
    private String linksPayload = "";
    private String imagesPayload = "";
    private String gpsPayload = "";

    public boolean isEditable() {
        return thesaurusViewBean.getSelectedConcept() != null
                && conceptWritePolicy.canMutateMedia(
                        userSession, thesaurusViewBean.isSelectedConceptDeprecated());
    }

    public boolean isEditing() {
        if (editing && !matchesCurrentConcept()) {
            resetForm(false);
        }
        return editing && isResourceCard(thesaurusViewBean.getFicheEditCard());
    }

    /** Section en cours d'édition : une seule (crayon de la ligne), ou les trois (crayon du bloc). */
    public boolean isEditingLinks() {
        return isEditing() && editsSection(CARD_LINKS);
    }

    public boolean isEditingImages() {
        return isEditing() && editsSection(CARD_IMAGES);
    }

    public boolean isEditingGps() {
        return isEditing() && editsSection(CARD_GPS);
    }

    private boolean editsSection(String section) {
        return CARD_BLOCK.equals(editingSection) || section.equals(editingSection);
    }

    public boolean isCanClosePolygon() {
        if (!isEditingGps() || gpsRows.size() < 3) {
            return false;
        }
        GpsEditRow first = gpsRows.get(0);
        GpsEditRow last = gpsRows.get(gpsRows.size() - 1);
        return !samePoint(first, last);
    }

    public String getConfirmTitleKey() {
        if (isEditingImages()) {
            return "concept.resource.images.confirmTitle";
        }
        if (isEditingGps()) {
            return "concept.resource.gps.confirmTitle";
        }
        return "concept.resource.links.confirmTitle";
    }

    public String getConfirmMessageKey() {
        if (isEditingImages()) {
            return "concept.resource.images.confirm";
        }
        if (isEditingGps()) {
            return "concept.resource.gps.confirm";
        }
        return "concept.resource.links.confirm";
    }

    public void startEditing() {
        beginEditing(CARD_BLOCK);
    }

    public void startEditingLinks() {
        beginEditing(CARD_LINKS);
    }

    public void startEditingImages() {
        beginEditing(CARD_IMAGES);
    }

    public void startEditingGps() {
        beginEditing(CARD_GPS);
    }

    public void cancel() {
        resetForm(false);
    }

    public void addResourceRow() {
        if (!isEditingLinks()) {
            return;
        }
        resourceRows.add(new ExternalResourceEditRow("", ""));
    }

    public void removeResourceRow(int index) {
        if (!isEditingLinks() || index < 0 || index >= resourceRows.size()) {
            return;
        }
        resourceRows.remove(index);
    }

    public void addImageRow() {
        if (!isEditingImages()) {
            return;
        }
        imageRows.add(new ImageEditRow(0, "", "", "", ""));
    }

    public void removeImageRow(int index) {
        if (!isEditingImages() || index < 0 || index >= imageRows.size()) {
            return;
        }
        imageRows.remove(index);
    }

    public void addGpsRow() {
        if (!isEditingGps()) {
            return;
        }
        gpsRows.add(new GpsEditRow());
    }

    public void addGpsAtClick() {
        if (!isEditingGps()) {
            return;
        }
        String lat = normalizeCoord(clickLatitude);
        String lng = normalizeCoord(clickLongitude);
        if (!isCoord(lat) || !isCoord(lng)) {
            return;
        }
        gpsRows.add(new GpsEditRow(lat, lng));
        clickLatitude = "";
        clickLongitude = "";
    }

    public void removeGpsRow(int index) {
        if (!isEditingGps() || index < 0 || index >= gpsRows.size()) {
            return;
        }
        gpsRows.remove(index);
    }

    public void closePolygon() {
        if (!isCanClosePolygon()) {
            return;
        }
        GpsEditRow first = gpsRows.get(0);
        gpsRows.add(new GpsEditRow(
                org.apache.commons.lang3.StringUtils.trimToEmpty(first.getLatitude()),
                org.apache.commons.lang3.StringUtils.trimToEmpty(first.getLongitude())));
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
        String thesaurusId = thesaurusViewBean.getId();
        String conceptId = current.getSummary().getConceptId();
        String contributor = org.apache.commons.lang3.StringUtils.defaultString(userSession.getCurrentUsername());
        applyPayloads();
        // Seule la section ouverte est enregistrée : les autres ne sont pas affichées, donc pas modifiées
        if (isEditingLinks() && !persistLinks(current, thesaurusId, conceptId, userId, contributor)) {
            return;
        }
        if (isEditingImages() && !persistImages(current, thesaurusId, conceptId, userId, contributor)) {
            return;
        }
        if (isEditingGps() && !persistGps(current, thesaurusId, conceptId, userId, contributor)) {
            return;
        }
        finishSuccess();
    }

    private void beginEditing(String card) {
        if (!isEditable()) {
            return;
        }
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getSummary() == null) {
            return;
        }
        editingConceptId = detail.getSummary().getConceptId();
        editingSection = isResourceCard(card) ? card : CARD_BLOCK;
        resourceRows = copyResources(detail);
        imageRows = copyImages(detail);
        gpsRows = copyGps(detail);
        linksPayload = "";
        imagesPayload = "";
        gpsPayload = "";
        clickLatitude = "";
        clickLongitude = "";
        errorMessage = "";
        flashMessage = "";
        flashToken = "";
        editing = true;
        thesaurusViewBean.setFicheEditCard(CARD_BLOCK);
        conceptSelectionContext.update(thesaurusViewBean.getId(), detail);
    }

    private boolean persistGps(
            ConceptDetail current,
            String thesaurusId,
            String conceptId,
            int userId,
            String contributor
    ) {
        String gpsText = serializeGps();
        if (gpsText == null) {
            return false;
        }
        if (org.apache.commons.lang3.Strings.CS.equals(gpsText, formatGps(current.getGpsPoints()))) {
            return true;
        }
        return applyResult(conceptMediaMutationService.replaceGpsCoordinates(
                new ReplaceGpsCoordinatesCommand(thesaurusId, conceptId, userId, contributor, gpsText)), false);
    }

    private boolean persistImages(
            ConceptDetail current,
            String thesaurusId,
            String conceptId,
            int userId,
            String contributor
    ) {
        Optional<List<ImageEditRow>> images = normalizedImages();
        if (images.isEmpty()) {
            return false;
        }
        ResourceWriteContext ctx = new ResourceWriteContext(thesaurusId, conceptId, userId, contributor);
        DirtyUpdate dirty = deleteRemovedImages(current, images.get(), ctx, false);
        if (!dirty.ok) {
            return false;
        }
        return upsertImages(current, images.get(), ctx, dirty.dirty).ok;
    }

    private DirtyUpdate deleteRemovedImages(
            ConceptDetail current, List<ImageEditRow> images, ResourceWriteContext ctx, boolean dirty) {
        Set<Integer> keptImageIds = new LinkedHashSet<>();
        for (ImageEditRow row : images) {
            if (row.getId() > 0) {
                keptImageIds.add(row.getId());
            }
        }
        for (ConceptImageItem old : safeImages(current)) {
            DirtyUpdate next = deleteRemovedImage(old, keptImageIds, ctx, dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate deleteRemovedImage(
            ConceptImageItem old, Set<Integer> keptImageIds, ResourceWriteContext ctx, boolean dirty) {
        if (old.id() <= 0 || keptImageIds.contains(old.id())) {
            return DirtyUpdate.of(dirty);
        }
        MutationResult deleted = conceptMediaMutationService.deleteImage(new DeleteConceptImageCommand(
                ctx.thesaurusId(), ctx.conceptId(), ctx.userId(), ctx.contributor(), old.uri()));
        if (!applyResult(deleted, dirty)) {
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private DirtyUpdate upsertImages(
            ConceptDetail current, List<ImageEditRow> images, ResourceWriteContext ctx, boolean dirty) {
        for (ImageEditRow row : images) {
            DirtyUpdate next = upsertImage(current, row, ctx, dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate upsertImage(
            ConceptDetail current, ImageEditRow row, ResourceWriteContext ctx, boolean dirty) {
        MutationResult result;
        if (row.getId() > 0) {
            ConceptImageItem previous = imageById(current, row.getId());
            if (previous != null && imageUnchanged(previous, row)) {
                return DirtyUpdate.of(dirty);
            }
            result = conceptMediaMutationService.updateImage(new UpdateConceptImageCommand(
                    ctx.thesaurusId(), ctx.conceptId(), ctx.userId(), ctx.contributor(),
                    row.getId(), row.getUri(), row.getName(), row.getCreator(), row.getCopyright()));
        } else {
            result = conceptMediaMutationService.addImage(new AddConceptImageCommand(
                    ctx.thesaurusId(), ctx.conceptId(), ctx.userId(), ctx.contributor(),
                    row.getUri(), row.getName(), row.getCreator(), row.getCopyright()));
        }
        if (!applyResult(result, dirty)) {
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private boolean persistLinks(
            ConceptDetail current,
            String thesaurusId,
            String conceptId,
            int userId,
            String contributor
    ) {
        Optional<List<ExternalResourceEditRow>> resources = normalizedResources();
        if (resources.isEmpty()) {
            return false;
        }
        ResourceWriteContext ctx = new ResourceWriteContext(thesaurusId, conceptId, userId, contributor);
        DirtyUpdate dirty = deleteRemovedLinks(current, resources.get(), ctx, false);
        if (!dirty.ok) {
            return false;
        }
        return upsertLinks(current, resources.get(), ctx, dirty.dirty).ok;
    }

    private DirtyUpdate deleteRemovedLinks(
            ConceptDetail current,
            List<ExternalResourceEditRow> resources,
            ResourceWriteContext ctx,
            boolean dirty
    ) {
        Set<String> keptResourceUris = new LinkedHashSet<>();
        for (ExternalResourceEditRow row : resources) {
            String key = org.apache.commons.lang3.StringUtils.trimToEmpty(row.getOldUri());
            if (!key.isEmpty()) {
                keptResourceUris.add(key);
            }
        }
        for (ConceptExternalResourceItem old : safeResources(current)) {
            DirtyUpdate next = deleteRemovedLink(old, keptResourceUris, ctx, dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate deleteRemovedLink(
            ConceptExternalResourceItem old, Set<String> keptResourceUris, ResourceWriteContext ctx, boolean dirty) {
        String uri = org.apache.commons.lang3.StringUtils.trimToEmpty(old.uri());
        if (uri.isEmpty() || keptResourceUris.contains(uri)) {
            return DirtyUpdate.of(dirty);
        }
        MutationResult deleted = conceptMediaMutationService.deleteExternalResource(
                new DeleteExternalResourceCommand(
                        ctx.thesaurusId(), ctx.conceptId(), ctx.userId(), ctx.contributor(), uri));
        if (!applyResult(deleted, dirty)) {
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private DirtyUpdate upsertLinks(
            ConceptDetail current,
            List<ExternalResourceEditRow> resources,
            ResourceWriteContext ctx,
            boolean dirty
    ) {
        for (ExternalResourceEditRow row : resources) {
            DirtyUpdate next = upsertLink(current, row, ctx, dirty);
            if (!next.ok) {
                return DirtyUpdate.fail();
            }
            dirty = next.dirty;
        }
        return DirtyUpdate.of(dirty);
    }

    private DirtyUpdate upsertLink(
            ConceptDetail current, ExternalResourceEditRow row, ResourceWriteContext ctx, boolean dirty) {
        String oldUri = org.apache.commons.lang3.StringUtils.trimToEmpty(row.getOldUri());
        MutationResult result;
        if (oldUri.isEmpty()) {
            result = conceptMediaMutationService.addExternalResource(new AddExternalResourceCommand(
                    ctx.thesaurusId(), ctx.conceptId(), ctx.userId(), ctx.contributor(),
                    row.getUri(), row.getDescription()));
        } else {
            ConceptExternalResourceItem previous = resourceByUri(current, oldUri);
            if (previous != null && resourceUnchanged(previous, row)) {
                return DirtyUpdate.of(dirty);
            }
            result = conceptMediaMutationService.updateExternalResource(
                    new UpdateExternalResourceCommand(
                            ctx.thesaurusId(), ctx.conceptId(), ctx.userId(), ctx.contributor(),
                            oldUri, row.getUri(), row.getDescription()));
        }
        if (!applyResult(result, dirty)) {
            return DirtyUpdate.fail();
        }
        return DirtyUpdate.of(true);
    }

    private Optional<List<ExternalResourceEditRow>> normalizedResources() {
        List<ExternalResourceEditRow> cleaned = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (ExternalResourceEditRow row : resourceRows) {
            if (!acceptResourceRow(row, cleaned, seen)) {
                return Optional.empty();
            }
        }
        return Optional.of(cleaned);
    }

    private boolean acceptResourceRow(
            ExternalResourceEditRow row, List<ExternalResourceEditRow> cleaned, Set<String> seen) {
        if (row == null) {
            return true;
        }
        String uri = org.apache.commons.lang3.StringUtils.trimToEmpty(row.getUri());
        String description = org.apache.commons.lang3.StringUtils.trimToEmpty(row.getDescription());
        String oldUri = org.apache.commons.lang3.StringUtils.trimToEmpty(row.getOldUri());
        if (uri.isEmpty() && description.isEmpty() && oldUri.isEmpty()) {
            return true;
        }
        if (uri.isEmpty()) {
            errorMessage = "L'URI de la ressource est obligatoire.";
            return false;
        }
        if (!StringUtils.urlValidator(uri)) {
            errorMessage = "L'URL n'est pas valide !";
            return false;
        }
        if (!seen.add(uri)) {
            errorMessage = "Chaque URI de ressource doit être unique.";
            return false;
        }
        ExternalResourceEditRow copy = new ExternalResourceEditRow(oldUri, description);
        copy.setOldUri(oldUri);
        copy.setUri(uri);
        copy.setDescription(description);
        cleaned.add(copy);
        return true;
    }

    private Optional<List<ImageEditRow>> normalizedImages() {
        List<ImageEditRow> cleaned = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (ImageEditRow row : imageRows) {
            if (!acceptImageRow(row, cleaned, seen)) {
                return Optional.empty();
            }
        }
        return Optional.of(cleaned);
    }

    private boolean acceptImageRow(ImageEditRow row, List<ImageEditRow> cleaned, Set<String> seen) {
        if (row == null) {
            return true;
        }
        String uri = org.apache.commons.lang3.StringUtils.trimToEmpty(row.getUri());
        String name = org.apache.commons.lang3.StringUtils.trimToEmpty(row.getName());
        String creator = org.apache.commons.lang3.StringUtils.trimToEmpty(row.getCreator());
        String copyright = org.apache.commons.lang3.StringUtils.trimToEmpty(row.getCopyright());
        if (uri.isEmpty() && name.isEmpty() && creator.isEmpty() && copyright.isEmpty() && row.getId() <= 0) {
            return true;
        }
        if (uri.isEmpty()) {
            errorMessage = "L'URI de l'image est obligatoire.";
            return false;
        }
        if (!seen.add(uri)) {
            errorMessage = "Chaque URI d'image doit être unique.";
            return false;
        }
        ImageEditRow copy = new ImageEditRow(row.getId(), uri, name, creator, copyright);
        copy.setOldUri(org.apache.commons.lang3.StringUtils.trimToEmpty(row.getOldUri()));
        cleaned.add(copy);
        return true;
    }

    private String serializeGps() {
        List<GpsGroupItem> items = new ArrayList<>();
        for (GpsEditRow row : gpsRows) {
            if (row == null) {
                continue;
            }
            String pair = formatGpsPair(row);
            if (pair == null) {
                return null;
            }
            if (!pair.isEmpty()) {
                items.add(new GpsGroupItem(pair, row.getPart(), row.getShape()));
            }
        }
        return groupGps(items);
    }

    private record GpsGroupItem(String pair, int part, String shape) {
    }

    /**
     * Texte envoyé à l'enregistrement : {@code (lat lng, …)} pour une donnée historique sans forme,
     * sinon une partie par groupe, précédée de sa forme : {@code line(lat lng, …) polygon(lat lng, …)}.
     */
    private static String groupGps(List<GpsGroupItem> items) {
        if (items.isEmpty()) {
            return "";
        }
        boolean shaped = items.stream().anyMatch(item -> fr.cnrs.opentheso.shared.geo.GpsShape.normalize(item.shape()) != null);
        if (!shaped) {
            return "(" + String.join(", ", items.stream().map(GpsGroupItem::pair).toList()) + ")";
        }
        java.util.Map<Integer, List<GpsGroupItem>> byPart = new java.util.TreeMap<>();
        for (GpsGroupItem item : items) {
            byPart.computeIfAbsent(item.part(), k -> new ArrayList<>()).add(item);
        }
        List<String> groups = new ArrayList<>();
        for (List<GpsGroupItem> group : byPart.values()) {
            String shape = group.stream()
                    .map(item -> fr.cnrs.opentheso.shared.geo.GpsShape.normalize(item.shape()))
                    .filter(java.util.Objects::nonNull)
                    .findFirst()
                    .orElse(fr.cnrs.opentheso.shared.geo.GpsShape.POINT);
            String keyword = fr.cnrs.opentheso.shared.geo.GpsShape.POINT.equals(shape) ? "points" : shape;
            groups.add(keyword + "(" + String.join(", ", group.stream().map(GpsGroupItem::pair).toList()) + ")");
        }
        return String.join(" ", groups);
    }

    private String formatGpsPair(GpsEditRow row) {
        String lat = normalizeCoord(row.getLatitude());
        String lng = normalizeCoord(row.getLongitude());
        if (lat.isEmpty() && lng.isEmpty()) {
            return "";
        }
        if (lat.isEmpty() || lng.isEmpty()) {
            errorMessage = "Chaque point GPS doit avoir une latitude et une longitude.";
            return null;
        }
        if (!isCoord(lat) || !isCoord(lng)) {
            errorMessage = "Coordonnées GPS invalides.";
            return null;
        }
        double latitude = Double.parseDouble(lat);
        double longitude = Double.parseDouble(lng);
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            errorMessage = "Coordonnées GPS hors limites.";
            return null;
        }
        return lat + " " + lng;
    }

    private boolean applyResult(MutationResult result, boolean dirty) {
        if (result == null) {
            errorMessage = "L'enregistrement a échoué.";
            reloadIfDirty(dirty);
            return false;
        }
        if (result.outcome() == MutationOutcome.OK) {
            return true;
        }
        errorMessage = org.apache.commons.lang3.StringUtils.defaultIfBlank(result.message(), "L'enregistrement a échoué.");
        reloadIfDirty(dirty);
        return false;
    }

    private void finishSuccess() {
        String section = thesaurusViewBean.getFicheEditCard();
        editing = false;
        if (isResourceCard(section)) {
            thesaurusViewBean.setFicheEditCard(null);
        }
        errorMessage = "";
        flashMessage = switch (org.apache.commons.lang3.StringUtils.defaultString(editingSection)) {
            case CARD_LINKS -> "Liens enregistrés";
            case CARD_IMAGES -> "Images enregistrées";
            case CARD_GPS -> "Coordonnées GPS enregistrées";
            default -> "Ressources enregistrées";
        };
        editingSection = null;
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
        if (isResourceCard(thesaurusViewBean.getFicheEditCard())) {
            thesaurusViewBean.setFicheEditCard(null);
        }
        editingConceptId = null;
        editingSection = null;
        resourceRows = new ArrayList<>();
        imageRows = new ArrayList<>();
        gpsRows = new ArrayList<>();
        linksPayload = "";
        imagesPayload = "";
        gpsPayload = "";
        clickLatitude = "";
        clickLongitude = "";
        errorMessage = "";
        if (!keepFlash) {
            flashMessage = "";
            flashToken = "";
        }
    }

    private static boolean isResourceCard(String card) {
        return CARD_BLOCK.equals(card)
                || CARD_LINKS.equals(card)
                || CARD_IMAGES.equals(card)
                || CARD_GPS.equals(card);
    }

    void applyPayloads() {
        // Tabs-only sentinels are blank for StringUtils but mean "empty list" from JS.
        if (payloadPresent(linksPayload)) {
            applyLinksPayload();
        }
        if (payloadPresent(imagesPayload)) {
            applyImagesPayload();
        }
        if (payloadPresent(gpsPayload)) {
            applyGpsPayload();
        }
    }

    static boolean payloadPresent(String payload) {
        return payload != null && !payload.isEmpty();
    }

    static boolean isClearedPayload(String payload) {
        String text = org.apache.commons.lang3.StringUtils.trimToEmpty(payload);
        return "__none__".equals(text)
                || "\t\t".equals(payload)
                || "\t\t\t\t".equals(payload)
                || "\t".equals(payload);
    }

    void applyLinksPayload() {
        resourceRows = new ArrayList<>();
        if (isClearedPayload(linksPayload)) {
            return;
        }
        for (String line : org.apache.commons.lang3.StringUtils.defaultString(linksPayload).split("\\R")) {
            if (org.apache.commons.lang3.StringUtils.isBlank(line) || "\t\t".equals(line)) {
                continue;
            }
            String[] parts = line.split("\\t", -1);
            ExternalResourceEditRow row = new ExternalResourceEditRow();
            row.setOldUri(decodePart(parts, 0));
            row.setUri(decodePart(parts, 1));
            row.setDescription(decodePart(parts, 2));
            resourceRows.add(row);
        }
    }

    void applyImagesPayload() {
        imageRows = new ArrayList<>();
        if (isClearedPayload(imagesPayload)) {
            return;
        }
        for (String line : org.apache.commons.lang3.StringUtils.defaultString(imagesPayload).split("\\R")) {
            if (org.apache.commons.lang3.StringUtils.isBlank(line) || "\t\t\t\t".equals(line)) {
                continue;
            }
            String[] parts = line.split("\\t", -1);
            int id = 0;
            try {
                id = Integer.parseInt(decodePart(parts, 0));
            } catch (NumberFormatException ignored) {
                id = 0;
            }
            imageRows.add(new ImageEditRow(
                    id,
                    decodePart(parts, 1),
                    decodePart(parts, 2),
                    decodePart(parts, 3),
                    decodePart(parts, 4)));
        }
    }

    void applyGpsPayload() {
        gpsRows = new ArrayList<>();
        if (isClearedPayload(gpsPayload)) {
            return;
        }
        for (String line : org.apache.commons.lang3.StringUtils.defaultString(gpsPayload).split("\\R")) {
            if (org.apache.commons.lang3.StringUtils.isBlank(line) || "\t".equals(line)) {
                continue;
            }
            String[] parts = line.split("\\t", -1);
            gpsRows.add(new GpsEditRow(decodePart(parts, 0), decodePart(parts, 1),
                    parsePart(decodePart(parts, 2)), decodePart(parts, 3)));
        }
    }

    private static int parsePart(String raw) {
        String value = org.apache.commons.lang3.StringUtils.trimToEmpty(raw);
        return value.matches("\\d{1,6}") ? Integer.parseInt(value) : 0;
    }

    private static String decodePart(String[] parts, int index) {
        if (parts == null || index < 0 || index >= parts.length) {
            return "";
        }
        try {
            return java.net.URLDecoder.decode(
                    org.apache.commons.lang3.StringUtils.defaultString(parts[index]),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            return org.apache.commons.lang3.StringUtils.defaultString(parts[index]);
        }
    }

    private boolean matchesCurrentConcept() {
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getSummary() == null) {
            return false;
        }
        return org.apache.commons.lang3.Strings.CS.equals(editingConceptId, detail.getSummary().getConceptId());
    }

    private static List<ExternalResourceEditRow> copyResources(ConceptDetail detail) {
        List<ExternalResourceEditRow> copied = new ArrayList<>();
        for (ConceptExternalResourceItem item : safeResources(detail)) {
            copied.add(new ExternalResourceEditRow(
                    org.apache.commons.lang3.StringUtils.defaultString(item.uri()),
                    org.apache.commons.lang3.StringUtils.defaultString(item.description())));
        }
        return copied;
    }

    private static List<ImageEditRow> copyImages(ConceptDetail detail) {
        List<ImageEditRow> copied = new ArrayList<>();
        for (ConceptImageItem image : safeImages(detail)) {
            copied.add(new ImageEditRow(
                    image.id(),
                    org.apache.commons.lang3.StringUtils.defaultString(image.uri()),
                    org.apache.commons.lang3.StringUtils.defaultString(image.imageName()),
                    org.apache.commons.lang3.StringUtils.defaultString(image.creator()),
                    org.apache.commons.lang3.StringUtils.defaultString(image.copyright())));
        }
        return copied;
    }

    private static List<GpsEditRow> copyGps(ConceptDetail detail) {
        List<GpsEditRow> copied = new ArrayList<>();
        if (detail == null || detail.getGpsPoints() == null) {
            return copied;
        }
        for (ConceptGpsPoint point : detail.getGpsPoints()) {
            copied.add(new GpsEditRow(point.latText(), point.lngText(), point.part(), point.getShape()));
        }
        return copied;
    }

    private static List<ConceptImageItem> safeImages(ConceptDetail detail) {
        if (detail == null || detail.getImages() == null) {
            return List.of();
        }
        return detail.getImages();
    }

    private static List<ConceptExternalResourceItem> safeResources(ConceptDetail detail) {
        if (detail == null || detail.getExternalResources() == null) {
            return List.of();
        }
        return detail.getExternalResources();
    }

    private static ConceptImageItem imageById(ConceptDetail detail, int id) {
        for (ConceptImageItem image : safeImages(detail)) {
            if (image.id() == id) {
                return image;
            }
        }
        return null;
    }

    private static ConceptExternalResourceItem resourceByUri(ConceptDetail detail, String uri) {
        for (ConceptExternalResourceItem item : safeResources(detail)) {
            if (org.apache.commons.lang3.Strings.CS.equals(
                    org.apache.commons.lang3.StringUtils.trimToEmpty(item.uri()), uri)) {
                return item;
            }
        }
        return null;
    }

    private static boolean imageUnchanged(ConceptImageItem previous, ImageEditRow row) {
        return org.apache.commons.lang3.Strings.CS.equals(
                org.apache.commons.lang3.StringUtils.trimToEmpty(previous.uri()), row.getUri())
                && org.apache.commons.lang3.Strings.CS.equals(
                        org.apache.commons.lang3.StringUtils.trimToEmpty(previous.imageName()), row.getName())
                && org.apache.commons.lang3.Strings.CS.equals(
                        org.apache.commons.lang3.StringUtils.trimToEmpty(previous.creator()), row.getCreator())
                && org.apache.commons.lang3.Strings.CS.equals(
                        org.apache.commons.lang3.StringUtils.trimToEmpty(previous.copyright()), row.getCopyright());
    }

    private static boolean resourceUnchanged(ConceptExternalResourceItem previous, ExternalResourceEditRow row) {
        return org.apache.commons.lang3.Strings.CS.equals(
                org.apache.commons.lang3.StringUtils.trimToEmpty(previous.uri()), row.getUri())
                && org.apache.commons.lang3.Strings.CS.equals(
                        org.apache.commons.lang3.StringUtils.trimToEmpty(previous.description()),
                        org.apache.commons.lang3.StringUtils.trimToEmpty(row.getDescription()));
    }

    private static boolean samePoint(GpsEditRow left, GpsEditRow right) {
        return org.apache.commons.lang3.Strings.CS.equals(
                normalizeCoord(left.getLatitude()), normalizeCoord(right.getLatitude()))
                && org.apache.commons.lang3.Strings.CS.equals(
                        normalizeCoord(left.getLongitude()), normalizeCoord(right.getLongitude()));
    }

    static String formatGps(List<ConceptGpsPoint> points) {
        if (points == null || points.isEmpty()) {
            return "";
        }
        List<GpsGroupItem> items = new ArrayList<>();
        for (ConceptGpsPoint point : points) {
            items.add(new GpsGroupItem(point.latText() + " " + point.lngText(), point.part(), point.getShape()));
        }
        return groupGps(items);
    }

    static String normalizeCoord(String raw) {
        String text = org.apache.commons.lang3.StringUtils.trimToEmpty(raw).replace(",", ".");
        if (text.matches("-?\\d+")) {
            return text + ".0";
        }
        return text;
    }

    private static boolean isCoord(String value) {
        return value.matches("-?\\d+\\.\\d+");
    }

    private record ResourceWriteContext(String thesaurusId, String conceptId, int userId, String contributor) {
    }
}
