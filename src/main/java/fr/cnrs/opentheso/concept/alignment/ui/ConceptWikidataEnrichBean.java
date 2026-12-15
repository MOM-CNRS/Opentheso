package fr.cnrs.opentheso.concept.alignment.ui;

import fr.cnrs.opentheso.concept.alignment.model.WikidataEnrichItem;
import fr.cnrs.opentheso.concept.alignment.model.WikidataEnrichment;
import fr.cnrs.opentheso.concept.alignment.service.WikidataClient;
import fr.cnrs.opentheso.concept.alignment.service.WikidataEnrichmentService;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.ui.ThesaurusViewBean;
import fr.cnrs.opentheso.concept.write.policy.ConceptWritePolicy;
import fr.cnrs.opentheso.concept.write.ui.DialogRunState;
import fr.cnrs.opentheso.concept.write.ui.WriteUiMessages;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.shared.ui.UserSession;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.io.Serializable;
import java.util.List;

/**
 * Dialogue « Enrichir depuis Wikidata » : traductions, définitions, images et GPS
 * proposés à partir d'un alignement Wikidata, comparés à l'existant, appliqués au choix.
 */
@Slf4j
@Getter
@Setter
@ViewScoped
@Named("conceptWikidataEnrichBean")
@RequiredArgsConstructor
public class ConceptWikidataEnrichBean implements Serializable {

    private final transient WikidataEnrichmentService enrichmentService;
    private final transient ThesaurusViewBean thesaurusViewBean;
    private final transient ConceptSelectionContext conceptSelectionContext;
    private final transient ThesaurusContext thesaurusContext;
    private final transient ConceptWritePolicy conceptWritePolicy;
    private final transient UserSession userSession;
    private final transient LocaleBean localeBean;

    private final DialogRunState run = new DialogRunState();

    private String alignmentUri = "";
    private String conceptId = "";
    private String conceptLabel = "";
    private String error = "";
    private boolean loaded;
    private WikidataEnrichment enrichment = new WikidataEnrichment();
    private WikidataEnrichmentService.ApplyResult result;

    public String getRunState() {
        return run.getState();
    }

    public void setRunState(String state) {
        run.setState(state);
    }

    public String getFlashMessage() {
        return run.getFlashMessage();
    }

    public void setFlashMessage(String flashMessage) {
        run.setFlashMessage(flashMessage);
    }

    public String getFlashToken() {
        return run.getFlashToken();
    }

    public void setFlashToken(String flashToken) {
        run.setFlashToken(flashToken);
    }

    public boolean isAvailable() {
        return conceptSelectionContext.hasSelection()
                && conceptWritePolicy.canMutateConcept(userSession)
                && conceptWritePolicy.canMutateAlignments(userSession, thesaurusViewBean.isSelectedConceptDeprecated());
    }

    /** Action « Enrichir depuis Wikidata » du panneau de sélection (contrôle refait par l'API). */
    public boolean isBatchAvailable() {
        return conceptWritePolicy.canMutateLexicalContent(userSession, false);
    }

    /** Pour EL : l'alignement pointe-t-il vers une entité Wikidata ? */
    public boolean isWikidata(String uri) {
        return WikidataClient.isWikidataUri(uri);
    }

    public boolean isReady() {
        return loaded && !run.isDone() && !enrichment.isEmpty();
    }

    /** Nombre de lignes cochées par défaut (mis à jour ensuite côté navigateur). */
    public int getSelectedCount() {
        return (int) enrichment.getAll().stream().filter(WikidataEnrichItem::isRequested).count();
    }

    public void prepare(String uri) {
        alignmentUri = StringUtils.defaultString(uri).trim();
        conceptId = "";
        conceptLabel = "";
        error = "";
        loaded = false;
        result = null;
        enrichment = new WikidataEnrichment();
        run.reset();
        if (!isAvailable()) {
            error = WriteUiMessages.unauthorized(localeBean);
            return;
        }
        conceptId = StringUtils.defaultString(conceptSelectionContext.getConceptId());
        conceptLabel = conceptSelectionContext.getSummary() != null
                ? StringUtils.defaultString(conceptSelectionContext.getSummary().preferredLabel())
                : "";
        try {
            enrichment = enrichmentService.prepare(thesaurusContext.resolveThesaurusId(), conceptId,
                    thesaurusContext.resolveWorkLanguage(), alignmentUri);
            loaded = true;
            if (enrichment.isEmpty()) {
                error = msg("concept.wdNothing", "Rien de nouveau à récupérer : le concept est déjà à jour.");
            }
        } catch (Exception e) {
            log.warn("Enrichissement Wikidata indisponible pour {} : {}", alignmentUri, e.getMessage());
            error = msg("concept.wdUnavailable", "Wikidata ne répond pas ou l'entité est introuvable.");
        }
    }

    public void apply() {
        error = "";
        if (!isAvailable() || StringUtils.isBlank(conceptId)
                || !conceptId.equals(conceptSelectionContext.getConceptId())) {
            run.fail(WriteUiMessages.unauthorized(localeBean));
            error = run.getErrorMessage();
            return;
        }
        Integer userId = userSession.getCurrentUserId();
        if (userId == null) {
            run.fail(WriteUiMessages.unauthorized(localeBean));
            error = run.getErrorMessage();
            return;
        }
        if (getSelectedCount() == 0) {
            run.fail(msg("concept.wdNoneSelected", "Aucun élément sélectionné"));
            error = run.getErrorMessage();
            return;
        }
        try {
            result = enrichmentService.apply(thesaurusContext.resolveThesaurusId(), conceptId, enrichment,
                    userId, userSession.getCurrentUsername());
            if (!result.warnings().isEmpty()) {
                error = String.join(" · ", result.warnings());
            }
            run.succeed(msg("concept.wdApplied", "{0} élément(s) récupéré(s) depuis Wikidata", result.total()));
        } catch (Exception e) {
            log.warn("Enrichissement Wikidata en échec pour {}", conceptId, e);
            run.fail(msg("concept.wdFailed", "L'enrichissement a échoué"));
            error = run.getErrorMessage();
        }
    }

    /** La fiche est rechargée par {@code ConceptFicheMenuBean#afterWikidataEnrich}. */
    public void finishAfterClose() {
        run.reset();
        result = null;
    }

    public List<WikidataEnrichItem> getLabels() {
        return enrichment.getLabels();
    }

    public List<WikidataEnrichItem> getDefinitions() {
        return enrichment.getDefinitions();
    }

    public List<WikidataEnrichItem> getImages() {
        return enrichment.getImages();
    }

    public List<WikidataEnrichItem> getGps() {
        return enrichment.getGps();
    }

    private String msg(String key, String fallback) {
        return WriteUiMessages.msg(localeBean, key, fallback);
    }

    private String msg(String key, String fallback, Object... args) {
        return WriteUiMessages.msg(localeBean, key, fallback, args);
    }
}
