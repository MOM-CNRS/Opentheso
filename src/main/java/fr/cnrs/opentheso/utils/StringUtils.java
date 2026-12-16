package fr.cnrs.opentheso.utils;

import org.apache.commons.validator.routines.UrlValidator;
import java.text.Normalizer;


public class StringUtils {

    public static String clearNoteFromP(String rawNote) {
        if (rawNote == null) {
            return null;
        }
        if (rawNote.startsWith("<p>")) {
            rawNote = rawNote.substring(3); // Retire les 3 premiers caractères
        }
        if (rawNote.endsWith("</p>")) {
            rawNote = rawNote.substring(0, rawNote.length() - 4); // Retire les 4 derniers caractères
        }
        rawNote = rawNote.replaceAll("<p></p>", "");
        return rawNote;
    }

    public static String clearValue(String rawNote) {
        if (rawNote == null) {
            return null;
        }
        // enlève les code ascii non visibles
        return rawNote.replace((char) 27, ' ');
    }


    /**
     * Permet de vérifier si une URL est valide
     * @param url
     * @return
     */
    public static boolean urlValidator(String url)
    {
        // Configurer des schémas acceptés (http et https)
        String[] schemes = {"http", "https"};
        try {
            // Configurer un UrlValidator permissif
            UrlValidator defaultValidator = new UrlValidator(schemes, UrlValidator.ALLOW_LOCAL_URLS);
            return defaultValidator.isValid(url);
        } catch (Exception e) {
            System.out.println("erruer : " + e.getMessage());
        }
        return false;
    }


    /**
     * Permet de supprimer les accents d'un String
     * @param s
     * @return
     */
    public static String unaccentLowerString(String s)
    {
        if(s == null) return s;
        s = Normalizer.normalize(s, Normalizer.Form.NFD);
        s = s.replaceAll("[\\p{InCombiningDiacriticalMarks}]", "");
        return s.toLowerCase();
    }

    /**
     * Cette fonction permet de caster les cotes pour les faire passer par le
     * jdbc pour échanger avec les bases de données PostgreSQL exp : l'équipe ->
     * l''équipe
     *
     * @param ligne
     * @return String une phrase avec des cotes en plus
     */
    public static String addQuotes(String ligne) {
        String ligne_prete = "";
        String ligne_temp;
        int index;

        while (true) {
            index = ligne.indexOf("'");
            if (index == -1) {
                return (ligne_prete + ligne);
            }
            ligne_temp = ligne.substring(0, index + 1);
            ligne_prete = ligne_prete + ligne_temp.concat("'");
            ligne = ligne.substring(index + 1, ligne.length());
        }
    }

    /**
     * Valeur saisie avant enregistrement : seuls les espaces de début et de fin sont retirés.
     * Le texte est gardé tel quel (apostrophes ’ ʼ ', antislash…) : les requêtes sont paramétrées,
     * rien n'est à échapper. Les comparaisons rendent les apostrophes équivalentes côté SQL.
     *
     * @param s The string to convert.
     * @return la valeur sans espaces autour, ou null.
     */
    public static String convertString(String s) {
        if (s == null) {
            return null;
        }
        return s.trim();
    }

    /**
     * Texte tapé dans une recherche : apostrophe ’ ramenée à ' et antislash doublé, car la valeur entre dans une
     * expression régulière SQL ({@code ~*}) où un antislash seul la rendrait invalide. À ne pas utiliser pour
     * enregistrer une donnée (voir {@link #convertString(String)}).
     */
    public static String searchQuery(String s) {
        if (s == null) {
            return null;
        }
        return s.replace("’", "'").replace("\\", "\\\\").trim();
    }

    /**
     * Fonction qui permet de normaliser les textes pour les documents XML
     *
     * @param s
     * @return
     */
    public static String normalizeStringForXml(String s) {
        if (s == null) {
            return null;
        }
        // normalisation of words for XML
        s = s.replaceAll("&", "&amp;");
     //   s = s.replaceAll("\"", " ");
     //   s = s.replace("\"", " ");
        s = s.replaceAll("\n", " ");
        s = s.replaceAll("\t", " ");
        return s.trim();
    }

    /**
     * Fonction qui permet de normaliser les textes pour les documents XML
     *
     * @param s
     * @return
     */
    public static String normalizeStringForIdentifier(String s) {
        if (s == null) {
            return null;
        }
        // normalisation of words for identifier
        // exp : ?idg=MT_10&idt=2
        // devient : idgMT_10idt2

        s = s.replaceAll("\\?", "");
        s = s.replaceAll("=", "");
        s = s.replaceAll("&", "");

        return s;
    }
    
}
