package fr.cnrs.opentheso.concept.alignment.model;

import lombok.Data;

import java.io.Serializable;

/**
 * Une ligne proposée par l'enrichissement Wikidata (traduction, définition, image ou GPS).
 * <ul>
 *   <li>{@code NEW} : rien en local → case à cocher ({@link #selected}) ;</li>
 *   <li>{@code DIFF} : une valeur locale existe → choix explicite ({@link #action}, {@code KEEP} par défaut).</li>
 * </ul>
 */
@Data
public class WikidataEnrichItem implements Serializable {

    public static final String NEW = "NEW";
    public static final String DIFF = "DIFF";

    public static final String KEEP = "KEEP";
    public static final String REPLACE = "REPLACE";
    public static final String SYNONYM = "SYNONYM";
    public static final String APPEND = "APPEND";

    private String kind;
    private String lang;
    private String langLabel;
    private String localValue;
    private String remoteValue;
    private String status = NEW;
    private boolean selected = true;
    private String action = KEEP;

    /* Images */
    private String fileName;
    private String thumbUrl;
    private String pageUrl;
    private String creator;
    private String license;
    private String licenseUrl;

    /* GPS */
    private Double latitude;
    private Double longitude;

    public boolean isDiff() {
        return DIFF.equals(status);
    }

    /** L'utilisateur a demandé une écriture pour cette ligne. */
    public boolean isRequested() {
        return isDiff() ? !KEEP.equals(action) : selected;
    }

    /** Mention de copyright enregistrée avec l'image. */
    public String getCopyright() {
        StringBuilder sb = new StringBuilder();
        if (creator != null && !creator.isBlank()) {
            sb.append("© ").append(creator.trim());
        }
        if (license != null && !license.isBlank()) {
            if (!sb.isEmpty()) {
                sb.append(" — ");
            }
            sb.append(license.trim());
        }
        if (!sb.isEmpty()) {
            sb.append(" — ");
        }
        return sb.append("Wikimedia Commons").toString();
    }
}
