package fr.cnrs.opentheso.concept.publicview;

import fr.cnrs.opentheso.setting.model.ThesaurusPreferences;

import java.util.Locale;

/**
 * Choix de la fiche concept affichée : grand public ou professionnelle.
 * <ul>
 *   <li>Un utilisateur connecté voit la fiche pro ; il peut demander à voir la fiche publique.</li>
 *   <li>Un visiteur voit la fiche choisie dans les préférences du thésaurus ;
 *       s'il a demandé l'autre (URL ou bouton) et que la bascule est autorisée, il la voit.</li>
 * </ul>
 */
public final class ConceptViewModeResolver {

    private ConceptViewModeResolver() {
    }

    /** « public », « pro », ou {@code null} pour une valeur absente ou inconnue. */
    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (ThesaurusPreferences.VIEW_PUBLIC.equals(value)) {
            return ThesaurusPreferences.VIEW_PUBLIC;
        }
        if (ThesaurusPreferences.VIEW_PRO.equals(value)) {
            return ThesaurusPreferences.VIEW_PRO;
        }
        return null;
    }

    /** Le lien vers l'autre vue est-il proposé ? */
    public static boolean canSwitch(boolean connected, boolean allowSwitch) {
        return connected || allowSwitch;
    }

    /**
     * @param connected      l'utilisateur est connecté
     * @param thesaurusMode vue par défaut du thésaurus pour les visiteurs
     * @param allowSwitch   les visiteurs peuvent changer de vue
     * @param choice        vue demandée (URL ou choix gardé en session), peut être {@code null}
     */
    public static boolean isPublic(boolean connected, String thesaurusMode, boolean allowSwitch, String choice) {
        String requested = normalize(choice);
        if (connected) {
            return ThesaurusPreferences.VIEW_PUBLIC.equals(requested);
        }
        if (allowSwitch && requested != null) {
            return ThesaurusPreferences.VIEW_PUBLIC.equals(requested);
        }
        return ThesaurusPreferences.VIEW_PUBLIC.equals(normalize(thesaurusMode));
    }
}
