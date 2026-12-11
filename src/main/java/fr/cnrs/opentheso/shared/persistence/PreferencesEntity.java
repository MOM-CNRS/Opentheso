package fr.cnrs.opentheso.shared.persistence;

import fr.cnrs.opentheso.shared.uri.BaseUrls;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Entity(name = "V2Preferences")
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "preferences")
public class PreferencesEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer idPref;

    private String idThesaurus;
    private String sourceLang;
    private Integer identifierType;
    private String cheminSite;
    private String idNaan;

    private boolean useHandle;
    private String userHandle;
    private String passHandle;
    private String pathKeyHandle;
    private String pathCertHandle;
    private String urlApiHandle;

    @Column(name = "prefixHandle")
    private String prefixIdHandle;
    private String privatePrefixHandle;

    @Column(name = "preferredname")
    private String preferredName;

    private String originalUri;
    private boolean originalUriIsArk;
    private boolean originalUriIsHandle;


    private boolean generateHandle;
    private boolean autoExpandTree;
    private boolean sortByNotation;
    private boolean treeCache;
    private boolean originalUriIsDoi;

    private boolean useArkLocal;
    private String naanArkLocal;
    private String prefixArkLocal;

    @Column(name = "sizeidArkLocal")
    private Integer sizeIdArkLocal;

    private boolean breadcrumb;

    @Column(name = "useconcepttree")
    private boolean useConceptTree;

    private boolean displayUserName;
    private boolean suggestion;
    private boolean useCustomRelation;
    private boolean uppercaseForArk;

    @Column(name = "showHistorynote")
    private boolean showHistoryNote;

    @Column(name = "showEditorialnote")
    private boolean showEditorialNote;

    private boolean useHandleWithCertificat;
    private String adminHandle;
    private Integer indexHandle;

    private boolean useDeeplTranslation;
    private String deeplApiKey;

    private boolean webservices;

    @Column(name = "koha_link")
    private boolean kohaLink;

    @Column(name = "use_openark")
    private boolean useOpenArk;

    @Column(name = "server_openark")
    private String serverOpenArk;

    @Column(name = "naan_openark")
    private String naanOpenArk;

    @Column(name = "prefix_openark")
    private String prefixOpenArk;

    @Column(name = "api_key_openark")
    private String apiKeyOpenArk;

    @Column(name = "is_master")
    private boolean master;

    @Column(name = "master_server_url")
    private String masterServerUrl;

    @Column(name = "master_thesaurus_id")
    private String masterThesaurusId;

    @Column(name = "master_api_key")
    private String masterApiKey;

    @Column(name = "last_sync_at")
    private java.time.LocalDateTime lastSyncAt;

    @Column(name = "show_candidates_to_guests")
    private boolean showCandidatesToGuests;

    @Column(name = "synchronisation")
    private boolean synchronisation;

    @Column(name = "portail")
    private boolean portail;

    @Column(name = "language_codes")
    private boolean languageCodes;

    /** Fiche affichée aux visiteurs : « public » (grand public) ou « pro » (fiche complète). */
    @Column(name = "public_view_mode")
    private String publicViewMode;

    /** Les visiteurs peuvent passer d’une vue à l’autre. */
    @Column(name = "allow_view_switch")
    private Boolean allowViewSwitch;

    @Column(name = "portal_url")
    private String portalUrl;

    @Column(name = "portal_api_key")
    private String portalApiKey;

    @Column(name = "portal_acronym")
    private String portalAcronym;

    @Column(name = "portal_username")
    private String portalUsername;

    @Column(name = "portal_contact_name")
    private String portalContactName;

    @Column(name = "portal_contact_email")
    private String portalContactEmail;

    @Column(name = "portal_last_sync_at")
    private java.time.LocalDateTime portalLastSyncAt;

    /** Toujours un seul « / » final : voir {@link BaseUrls}. */
    public String getCheminSite() {
        return BaseUrls.siteUrl(cheminSite);
    }

    public void setCheminSite(String cheminSite) {
        this.cheminSite = BaseUrls.siteUrl(cheminSite);
    }

    /** Jamais de « / » final : voir {@link BaseUrls}. */
    public String getOriginalUri() {
        return BaseUrls.withoutTrailingSlash(originalUri);
    }

    public void setOriginalUri(String originalUri) {
        this.originalUri = BaseUrls.withoutTrailingSlash(originalUri);
    }
}
