package fr.cnrs.opentheso.concept.publicview.ui;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.model.ConceptRelation;
import fr.cnrs.opentheso.concept.model.FacetDetailOverview;
import fr.cnrs.opentheso.concept.publicview.ConceptPublicFiche;
import fr.cnrs.opentheso.concept.publicview.ConceptPublicFicheBuilder;
import fr.cnrs.opentheso.concept.publicview.ConceptViewChoice;
import fr.cnrs.opentheso.concept.publicview.ConceptViewModeResolver;
import fr.cnrs.opentheso.concept.ui.ThesaurusViewBean;
import fr.cnrs.opentheso.concept.write.ui.WriteUiMessages;
import fr.cnrs.opentheso.setting.model.ThesaurusPreferences;
import fr.cnrs.opentheso.setting.service.ThesaurusPreferenceService;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.suggestion.service.InstanceFeatureService;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;

/**
 * Fiche concept grand public : choix de la vue (public / pro) et contenu affiché.
 * La vue par défaut et la bascule se règlent par thésaurus (Préférences › Publication au public).
 */
@Slf4j
@ViewScoped
@Named("conceptPublicViewBean")
@RequiredArgsConstructor
public class ConceptPublicViewBean implements Serializable {

    /** Termes plus précis montrés avant « Afficher tout ». */
    static final int NARROWER_PREVIEW = 5;

    /** Membres d'une facette montrés avant « Afficher tout ». */
    static final int MEMBER_PREVIEW = 30;

    /** Paramètre d'URL : {@code ?vue=public} ou {@code ?vue=pro}. */
    public static final String VIEW_PARAM = "vue";

    /** {@code ?src=accueil} : fiche ouverte depuis l'accueil grand public. */
    static final String SOURCE_PARAM = "src";
    static final String PUBLIC_HOME_SOURCE = "accueil";

    private final transient ThesaurusViewBean thesaurusViewBean;
    private final transient ThesaurusContext thesaurusContext;
    private final transient ThesaurusPreferenceService thesaurusPreferenceService;
    private final transient ConceptPublicFicheBuilder ficheBuilder;
    private final transient ConceptViewChoice viewChoice;
    private final transient UserSession userSession;
    private final transient LocaleBean localeBean;
    private final transient InstanceFeatureService instanceFeatureService;

    private String prefsThesaurusId;
    private transient ThesaurusPreferences preferences;

    private String ficheKey;
    private ConceptPublicFiche fiche;
    private boolean showAllNarrowers;

    private String facetKey;
    private ConceptPublicFiche facetFiche;
    private boolean showAllMembers;

    /** La fiche publique remplace-t-elle la fiche pro pour le concept affiché ? */
    public boolean isPublicMode() {
        String thesaurusId = thesaurusId();
        if (StringUtils.isBlank(thesaurusId)) {
            return false;
        }
        rememberRequestedView(thesaurusId);
        ThesaurusPreferences prefs = preferences(thesaurusId);
        String key = choiceKey(thesaurusId);
        return ConceptViewModeResolver.isPublic(isConnected(),
                prefs == null ? null : prefs.publicViewModeOrDefault(),
                prefs == null || prefs.allowViewSwitch() || viewChoice.isFromPublicHome(key),
                viewChoice.get(key));
    }

    /**
     * Au chargement de la page de consultation : {@code ?vue=…} (et {@code src=accueil}) est retenu
     * même quand l'adresse ouvre l'accueil du thésaurus et non une fiche.
     */
    public void applyRequestedView() {
        String thesaurusId = thesaurusId();
        if (StringUtils.isNotBlank(thesaurusId)) {
            rememberRequestedView(thesaurusId);
        }
    }

    /** Pour la page : applique {@link #applyRequestedView()} au rendu et renvoie toujours {@code false}. */
    public boolean isRequestedViewApplied() {
        applyRequestedView();
        return false;
    }

    /** Le lien vers l'autre vue est-il proposé à cet utilisateur ? */
    public boolean isSwitchAvailable() {
        String thesaurusId = thesaurusId();
        if (StringUtils.isBlank(thesaurusId)) {
            return false;
        }
        ThesaurusPreferences prefs = preferences(thesaurusId);
        return ConceptViewModeResolver.canSwitch(isConnected(), prefs == null || prefs.allowViewSwitch());
    }

    /**
     * Utilisateur connecté : la fiche pro est la règle, quel que soit le réglage du thésaurus ;
     * il peut passer à la fiche publique (prévisualisation).
     */
    public boolean isConnected() {
        return userSession.getCurrentUserId() != null;
    }

    public void showPublic() {
        viewChoice.set(choiceKey(thesaurusId()), ThesaurusPreferences.VIEW_PUBLIC);
    }

    public void showPro() {
        String key = choiceKey(thesaurusId());
        viewChoice.clearFromPublicHome(key);
        viewChoice.set(key, ThesaurusPreferences.VIEW_PRO);
    }

    public ConceptPublicFiche getFiche() {
        ConceptDetail detail = thesaurusViewBean.getSelectedConcept();
        if (detail == null || detail.getSummary() == null) {
            return null;
        }
        String lang = StringUtils.defaultString(thesaurusViewBean.getSelectedLang());
        String label = StringUtils.defaultString(thesaurusViewBean.getDisplayedPreferredLabel());
        String key = detail.getSummary().getConceptId() + "|" + lang + "|" + label + "|" + System.identityHashCode(detail);
        if (fiche != null && key.equals(ficheKey)) {
            return fiche;
        }
        if (ficheKey == null || !ficheKey.startsWith(detail.getSummary().getConceptId() + "|")) {
            showAllNarrowers = false;
        }
        ThesaurusPreferences prefs = preferences(thesaurusId());
        fiche = ficheBuilder.build(new ConceptPublicFicheBuilder.Request(
                detail,
                lang,
                label,
                thesaurusViewBean.getConceptUri(),
                thesaurusViewBean.getTitle(),
                prefs != null && prefs.showHistoryNote(),
                thesaurusViewBean::languageLabel,
                WriteUiMessages.msg(localeBean, "concept.public.citationPattern",
                        I18n.tr("java.ui.openthesoConsulte")),
                consultedOn()));
        ficheKey = key;
        return fiche;
    }

    public List<ConceptRelation> getVisibleNarrowers() {
        ConceptPublicFiche current = getFiche();
        if (current == null) {
            return List.of();
        }
        List<ConceptRelation> all = current.getNarrowers();
        return showAllNarrowers || all.size() <= NARROWER_PREVIEW ? all : all.subList(0, NARROWER_PREVIEW);
    }

    public int getHiddenNarrowerCount() {
        ConceptPublicFiche current = getFiche();
        if (current == null || showAllNarrowers) {
            return 0;
        }
        return Math.max(0, current.getNarrowers().size() - NARROWER_PREVIEW);
    }

    public void showAllNarrowers() {
        showAllNarrowers = true;
    }

    /** Fiche publique de la facette affichée (nom, notes, concept parent, membres). */
    public ConceptPublicFiche getFacetFiche() {
        FacetDetailOverview facet = thesaurusViewBean.getSelectedFacet();
        if (facet == null) {
            return null;
        }
        String key = facet.facetId() + "|" + facet.lang() + "|" + System.identityHashCode(facet);
        if (facetFiche != null && key.equals(facetKey)) {
            return facetFiche;
        }
        if (facetKey == null || !facetKey.startsWith(facet.facetId() + "|")) {
            showAllMembers = false;
        }
        ThesaurusPreferences prefs = preferences(thesaurusId());
        facetFiche = ficheBuilder.buildFacet(facet, prefs != null && prefs.showHistoryNote(),
                thesaurusViewBean::languageLabel);
        facetKey = key;
        return facetFiche;
    }

    public List<ConceptRelation> getVisibleMembers() {
        ConceptPublicFiche current = getFacetFiche();
        if (current == null) {
            return List.of();
        }
        List<ConceptRelation> all = current.getNarrowers();
        return showAllMembers || all.size() <= MEMBER_PREVIEW ? all : all.subList(0, MEMBER_PREVIEW);
    }

    public int getHiddenMemberCount() {
        ConceptPublicFiche current = getFacetFiche();
        if (current == null || showAllMembers) {
            return 0;
        }
        return Math.max(0, current.getNarrowers().size() - MEMBER_PREVIEW);
    }

    public void showAllMembers() {
        showAllMembers = true;
    }

    private String consultedOn() {
        Locale locale = Locale.forLanguageTag(StringUtils.defaultIfBlank(
                localeBean.getIdLangue(), "fr").toLowerCase(Locale.ROOT));
        return LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale));
    }

    /**
     * Choix gardé par thésaurus et par personne : un choix fait avant de se connecter
     * ne s'applique pas une fois connecté (et inversement).
     */
    private String choiceKey(String thesaurusId) {
        if (StringUtils.isBlank(thesaurusId)) {
            return null;
        }
        Integer userId = userSession.getCurrentUserId();
        return thesaurusId + "|" + (userId == null ? "visiteur" : userId);
    }

    /** Comme la fiche : {@code getId()} s'assure d'abord que le thésaurus de la page est celui de la session. */
    private String thesaurusId() {
        try {
            return thesaurusViewBean.getId();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private ThesaurusPreferences preferences(String thesaurusId) {
        if (StringUtils.isBlank(thesaurusId)) {
            return null;
        }
        if (thesaurusId.equals(prefsThesaurusId)) {
            return preferences;
        }
        prefsThesaurusId = thesaurusId;
        try {
            preferences = thesaurusPreferenceService.loadPreferencesOrNull(thesaurusId,
                    thesaurusContext.resolveWorkLanguage());
        } catch (RuntimeException e) {
            log.debug("Préférences du thésaurus {} indisponibles : {}", thesaurusId, e.getMessage());
            preferences = null;
        }
        return preferences;
    }

    /** {@code ?vue=public|pro} dans l'adresse : retenu pour la visite (si la bascule est permise). */
    private void rememberRequestedView(String thesaurusId) {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context == null) {
            return;
        }
        String requested = ConceptViewModeResolver.normalize(
                context.getExternalContext().getRequestParameterMap().get(VIEW_PARAM));
        String key = choiceKey(thesaurusId);
        if (ThesaurusPreferences.VIEW_PUBLIC.equals(requested) && !isConnected()
                && PUBLIC_HOME_SOURCE.equals(context.getExternalContext().getRequestParameterMap().get(SOURCE_PARAM))
                && instanceFeatureService.current().publicHomeEnabled()
                && instanceFeatureService.current().publicHomeOpensPublicFiche()) {
            // Ouvert depuis l'accueil grand public : fiche publique, même si le thésaurus ne permet pas de basculer
            viewChoice.markFromPublicHome(key);
            viewChoice.set(key, requested);
            return;
        }
        if (requested == null || requested.equals(viewChoice.get(key))) {
            return;
        }
        if (isSwitchAvailable()) {
            viewChoice.set(key, requested);
        }
    }
}
