package fr.cnrs.opentheso.setting.model;

import java.util.List;
import java.io.Serializable;

public record ThesaurusPreferences(
        String thesaurusId,
        String sourceLang,
        Integer identifierType,
        String cheminSite,
        String idNaan,
        String preferredName,
        String originalUri,
        ExportUriType exportUriType,
        IdentifierServerType identifierServerType,
        boolean useHandle,
        String userHandle,
        String passHandle,
        String pathKeyHandle,
        String pathCertHandle,
        String urlApiHandle,
        String prefixIdHandle,
        String privatePrefixHandle,
        String uriArk,
        boolean useArk,
        String serverArk,
        String prefixArk,
        String userArk,
        String passArk,
        boolean generateHandle,
        boolean autoExpandTree,
        boolean sortByNotation,
        boolean treeCache,
        boolean useArkLocal,
        String naanArkLocal,
        String prefixArkLocal,
        Integer sizeIdArkLocal,
        boolean breadcrumb,
        boolean useConceptTree,
        boolean displayUserName,
        boolean suggestion,
        boolean useCustomRelation,
        boolean uppercaseForArk,
        boolean showHistoryNote,
        boolean showEditorialNote,
        boolean useHandleWithCertificat,
        String adminHandle,
        Integer indexHandle,
        boolean useDeeplTranslation,
        String deeplApiKey,
        boolean webservices,
        boolean kohaLink,
        boolean useOpenArk,
        String serverOpenArk,
        String naanOpenArk,
        String prefixOpenArk,
        String apiKeyOpenArk,
        boolean showCandidatesToGuests,
        boolean synchronisation,
        boolean portail,
        boolean languageCodes,
        List<ThesaurusLanguage> languages,
        String publicViewMode,
        boolean allowViewSwitch
) implements Serializable {

    public static final String VIEW_PUBLIC = "public";
    public static final String VIEW_PRO = "pro";

    /** Signature historique : fiche pro par défaut, bascule autorisée. */
    public ThesaurusPreferences(String thesaurusId, String sourceLang, Integer identifierType, String cheminSite,
            String idNaan, String preferredName, String originalUri, ExportUriType exportUriType,
            IdentifierServerType identifierServerType, boolean useHandle, String userHandle, String passHandle,
            String pathKeyHandle, String pathCertHandle, String urlApiHandle, String prefixIdHandle,
            String privatePrefixHandle, String uriArk, boolean useArk, String serverArk, String prefixArk,
            String userArk, String passArk, boolean generateHandle, boolean autoExpandTree, boolean sortByNotation,
            boolean treeCache, boolean useArkLocal, String naanArkLocal, String prefixArkLocal, Integer sizeIdArkLocal,
            boolean breadcrumb, boolean useConceptTree, boolean displayUserName, boolean suggestion,
            boolean useCustomRelation, boolean uppercaseForArk, boolean showHistoryNote, boolean showEditorialNote,
            boolean useHandleWithCertificat, String adminHandle, Integer indexHandle, boolean useDeeplTranslation,
            String deeplApiKey, boolean webservices, boolean kohaLink, boolean useOpenArk, String serverOpenArk,
            String naanOpenArk, String prefixOpenArk, String apiKeyOpenArk, boolean showCandidatesToGuests,
            boolean synchronisation, boolean portail, boolean languageCodes, List<ThesaurusLanguage> languages) {
        this(thesaurusId, sourceLang, identifierType, cheminSite, idNaan, preferredName, originalUri, exportUriType,
                identifierServerType, useHandle, userHandle, passHandle, pathKeyHandle, pathCertHandle, urlApiHandle,
                prefixIdHandle, privatePrefixHandle, uriArk, useArk, serverArk, prefixArk, userArk, passArk,
                generateHandle, autoExpandTree, sortByNotation, treeCache, useArkLocal, naanArkLocal, prefixArkLocal,
                sizeIdArkLocal, breadcrumb, useConceptTree, displayUserName, suggestion, useCustomRelation,
                uppercaseForArk, showHistoryNote, showEditorialNote, useHandleWithCertificat, adminHandle, indexHandle,
                useDeeplTranslation, deeplApiKey, webservices, kohaLink, useOpenArk, serverOpenArk, naanOpenArk,
                prefixOpenArk, apiKeyOpenArk, showCandidatesToGuests, synchronisation, portail, languageCodes,
                languages, VIEW_PRO, true);
    }

    /** Mode normalisé : « public » ou « pro » (toute autre valeur vaut « pro »). */
    public String publicViewModeOrDefault() {
        return VIEW_PUBLIC.equalsIgnoreCase(publicViewMode == null ? "" : publicViewMode.trim()) ? VIEW_PUBLIC : VIEW_PRO;
    }

    /**
     * Une note de ce type peut-elle être montrée à un visiteur non connecté ?
     * Les notes historique et éditoriale suivent les préférences « Afficher la note historique »
     * et « Afficher la note éditoriale » ; sans préférences, elles restent masquées.
     * Les membres connectés voient toutes les notes : c'est à l'appelant de ne pas filtrer pour eux.
     */
    public static boolean noteVisibleToVisitor(ThesaurusPreferences preferences, String typeCode) {
        return switch (typeCode == null ? "" : typeCode.trim()) {
            case "historyNote" -> preferences != null && preferences.showHistoryNote();
            case "editorialNote" -> preferences != null && preferences.showEditorialNote();
            default -> true;
        };
    }
}
