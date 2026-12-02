/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package fr.cnrs.opentheso.ws.openapi.helper;

import org.apache.commons.lang3.StringUtils;
import org.springframework.http.MediaType;

/**
 *
 * @author Julien LINGET
 */
public class HeaderHelper {
    
    /**
     * Retire l'option ;charset= de la chaine de caractère contentType
     * @param contentType Type de donnée passé en header HTTP avec la précision du charset
     * @return Le type de donnée en minuscule sans la précision du charset
     */
    public static String removeCharset(String contentType) {
        if(StringUtils.isEmpty(contentType)) return null;
        
        contentType = contentType.toLowerCase();
        int indexCharset = contentType.indexOf(";charset=");
        if (indexCharset == -1) {
            return contentType;
        }
        return contentType.substring(0, indexCharset);
    }

    /** Formats RDF que l'API v1 sait produire, dans l'ordre de préférence. */
    private static final java.util.List<String> RDF_FORMATS = java.util.List.of(
            "application/json", "application/ld+json", "application/rdf+xml", "text/turtle");

    /**
     * Format de réponse à partir de l'en-tête Accept : le premier format reconnu, par ordre de qualité ;
     * JSON par défaut (en-tête absent, « *&#47;* », navigateur…). Ne renvoie jamais de joker ni null,
     * contrairement à l'en-tête brut, qui ne peut pas servir de type de réponse.
     */
    public static String negotiate(String acceptHeader) {
        if (StringUtils.isBlank(acceptHeader)) {
            return "application/json";
        }
        try {
            java.util.List<MediaType> asked = new java.util.ArrayList<>(MediaType.parseMediaTypes(acceptHeader));
            asked.sort(java.util.Comparator.comparingDouble(MediaType::getQualityValue).reversed());
            for (MediaType type : asked) {
                String value = (type.getType() + "/" + type.getSubtype()).toLowerCase();
                if (RDF_FORMATS.contains(value)) {
                    return value;
                }
            }
        } catch (Exception malformed) {
            // en-tête illisible : format par défaut
        }
        return "application/json";
    }

    public static MediaType getMediaType(String acceptHeader) {
        MediaType mediaType;
        try{
            mediaType = MediaType.parseMediaType(acceptHeader);
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_JSON;
        }
        if(acceptHeader.equalsIgnoreCase("*/*")) {
            mediaType = MediaType.APPLICATION_JSON;
        }
        return mediaType;
    }

}
