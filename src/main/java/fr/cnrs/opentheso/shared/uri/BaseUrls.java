package fr.cnrs.opentheso.shared.uri;

import org.apache.commons.lang3.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Forme unique des deux adresses de base d'un thésaurus, quelle que soit la saisie
 * ({@code http://hote}, {@code http://hote/}, {@code http://hote//}, espaces autour…).
 * <p>Tous les liens en dépendent : « URL du site local » + {@code "?idc="} et
 * « URI d'exportation » + {@code "/?idc="}. La première finit donc toujours par un seul
 * « / », la seconde jamais.</p>
 */
public final class BaseUrls {

    private BaseUrls() {
    }

    /** URL du site local : un seul « / » final. Une valeur vide reste vide. */
    public static String siteUrl(String value) {
        String base = withoutTrailingSlash(value);
        return StringUtils.isEmpty(base) ? base : base + "/";
    }

    /** URI d'exportation, ou base à laquelle on ajoute « /… » : aucun « / » final. */
    public static String withoutTrailingSlash(String value) {
        return value == null ? null : StringUtils.stripEnd(value.strip(), "/");
    }

    /** Adresse http(s) complète, avec un hôte, et à laquelle on peut ajouter un chemin ou des paramètres. */
    public static boolean isValid(String value) {
        try {
            URI uri = new URI(StringUtils.defaultString(value).strip());
            return StringUtils.equalsAnyIgnoreCase(uri.getScheme(), "http", "https")
                    && StringUtils.isNotBlank(uri.getRawAuthority())
                    && !uri.getRawAuthority().startsWith(":")
                    && !uri.getRawAuthority().contains("@")
                    && uri.getRawQuery() == null
                    && uri.getRawFragment() == null;
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
