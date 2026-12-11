package fr.cnrs.opentheso.publichome.ui;

import fr.cnrs.opentheso.shared.model.ThesaurusDomains;
import fr.cnrs.opentheso.concept.model.ThesaurusPickerRow;
import fr.cnrs.opentheso.concept.search.service.InstanceConceptSearchService;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.suggestion.service.InstanceFeatureService;
import jakarta.faces.context.ExternalContext;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.io.Serializable;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Accueil grand public (réglage de l'instance) : recherche dans tous les thésaurus publics.
 * La redirection des visiteurs depuis l'accueil professionnel est faite par {@link PublicHomeRedirectFilter}.
 */
@Slf4j
@ViewScoped
@Named("publicHomeBean")
@RequiredArgsConstructor
public class PublicHomeBean implements Serializable {

    /** Langues de l'interface (fichiers site_xx.properties). */
    static final List<String> UI_LANGUAGES = List.of("fr", "en", "de", "es", "ar");

    private final transient InstanceFeatureService instanceFeatureService;
    private final transient InstanceConceptSearchService instanceConceptSearchService;
    private final transient UserSession userSession;
    private final transient LocaleBean localeBean;

    private transient List<ThesaurusPickerRow> thesauri;

    public boolean isEnabled() {
        return instanceFeatureService.current().publicHomeEnabled();
    }

    /** Les résultats ouvrent la fiche grand public. */
    public boolean isOpensPublicFiche() {
        return instanceFeatureService.current().publicHomeOpensPublicFiche();
    }

    public boolean isConnected() {
        return userSession.isLoggedIn();
    }

    /** Langue de l'interface, en minuscules (langue des libellés par défaut). */
    public String getUiLang() {
        return StringUtils.defaultIfBlank(localeBean.getIdLangue(), "fr").toLowerCase(Locale.ROOT);
    }

    /** Thésaurus publics, par nom. */
    public List<ThesaurusPickerRow> getThesauri() {
        if (thesauri == null) {
            try {
                thesauri = instanceConceptSearchService.publicThesauri(getUiLang()).stream()
                        .sorted(Comparator.comparing(row -> StringUtils.defaultString(row.name()), String.CASE_INSENSITIVE_ORDER))
                        .toList();
            } catch (RuntimeException e) {
                log.warn("Liste des thésaurus publics indisponible : {}", e.getMessage());
                thesauri = List.of();
            }
        }
        return thesauri;
    }

    /**
     * Domaines proposés par le filtre ; « Histoire » et « histoire » ne font qu'un.
     * Liste vide, donc filtre masqué, tant que moins de la moitié des thésaurus publics ont un domaine :
     * choisir un domaine cacherait sinon la plupart des thésaurus.
     */
    public List<String> getDomains() {
        long withDomain = getThesauri().stream().filter(row -> StringUtils.isNotBlank(row.domain())).count();
        if (withDomain * 2 < getThesauri().size()) {
            return List.of();
        }
        return domainLabels().values().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private Map<String, String> domainLabels() {
        Map<String, String> labels = new LinkedHashMap<>();
        for (ThesaurusPickerRow row : getThesauri()) {
            String domain = ThesaurusDomains.clean(row.domain());
            if (!domain.isEmpty()) {
                labels.putIfAbsent(domain.toLowerCase(Locale.ROOT), domain);
            }
        }
        return labels;
    }

    /** Langues présentes dans les thésaurus publics, pour le filtre de langue. */
    public List<String> getLanguages() {
        return getThesauri().stream()
                .flatMap(row -> row.languages() == null ? java.util.stream.Stream.<String>empty() : row.languages().stream())
                .filter(StringUtils::isNotBlank)
                .map(code -> code.trim().toLowerCase(Locale.ROOT))
                .distinct()
                .sorted()
                .toList();
    }

    /** Domaine d'un thésaurus, écrit comme dans la liste des domaines, pour le filtre côté navigateur. */
    public String domainKey(ThesaurusPickerRow row) {
        String domain = ThesaurusDomains.clean(row == null ? null : row.domain());
        return domainLabels().getOrDefault(domain.toLowerCase(Locale.ROOT), "");
    }

    public List<String> getUiLanguages() {
        return UI_LANGUAGES;
    }

    /** Nom d'une langue dans cette langue (« English », « Deutsch »), pour le sélecteur d'interface. */
    public String nativeName(String code) {
        Locale locale = Locale.forLanguageTag(StringUtils.defaultString(code));
        String name = locale.getDisplayLanguage(locale);
        return StringUtils.isBlank(name) ? code : name.substring(0, 1).toUpperCase(locale) + name.substring(1);
    }

    /** Nombre mis en forme dans la langue de l'interface (« 50 542 »). */
    public String formatCount(long value) {
        return java.text.NumberFormat.getIntegerInstance(Locale.forLanguageTag(getUiLang())).format(value);
    }

    /** Codes des langues d'un thésaurus, en capitales (« FR EN DE »). */
    public String languagesLabel(ThesaurusPickerRow row) {
        if (row == null || row.languages() == null) {
            return "";
        }
        return row.languages().stream()
                .filter(StringUtils::isNotBlank)
                .map(code -> code.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .reduce((a, b) -> a + " " + b)
                .orElse("");
    }

    public String languageName(String code) {
        Locale locale = Locale.forLanguageTag(StringUtils.defaultString(code));
        Locale ui = Locale.forLanguageTag(getUiLang());
        String name = locale.getDisplayLanguage(ui);
        return StringUtils.isBlank(name) || name.equalsIgnoreCase(code) ? code
                : name.substring(0, 1).toUpperCase(ui) + name.substring(1);
    }

    /** Accueil public désactivé : retour à l'accueil professionnel. Ouvert : le choix « public » est retenu. */
    public void checkEnabled() {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context == null) {
            return;
        }
        if (!isEnabled()) {
            redirect(context, "/thesauri");
            return;
        }
        // Retour de connexion (LoginBean recharge la page avec ?_r=…) : on se connecte pour travailler → accueil pro
        if (isConnected() && context.getExternalContext().getRequestParameterMap().containsKey("_r")) {
            redirect(context, "/thesauri");
            return;
        }
        // ?ui=en : langue de l'interface choisie dans l'en-tête (retenue pour la session)
        String ui = context.getExternalContext().getRequestParameterMap().get("ui");
        if (StringUtils.isNotBlank(ui) && UI_LANGUAGES.contains(ui.trim().toLowerCase(Locale.ROOT))) {
            localeBean.changeLangue(ui.trim().toLowerCase(Locale.ROOT));
        }
        // L'accueil public a été ouvert : « / » y reconduit à nouveau le visiteur
        context.getExternalContext().getSessionMap().put(PublicHomeRedirectFilter.SESSION_CHOICE, PublicHomeRedirectFilter.PUBLIC);
    }

    private static void redirect(FacesContext context, String path) {
        ExternalContext external = context.getExternalContext();
        try {
            external.redirect(external.getRequestContextPath() + path);
            context.responseComplete();
        } catch (IOException e) {
            log.warn("Redirection vers {} impossible : {}", path, e.getMessage());
        }
    }
}
