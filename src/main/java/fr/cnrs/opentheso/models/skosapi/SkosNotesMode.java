package fr.cnrs.opentheso.models.skosapi;

/**
 * Forme des notes pour le fil en cours : posée par l'API ({@code ApiPlainNotesFilter}), lue par les écrivains SKOS.
 * Hors API (écran d'export, travaux en tâche de fond), rien n'est posé : c'est l'option du document qui décide.
 */
public final class SkosNotesMode {

    private static final ThreadLocal<Boolean> PLAIN = new ThreadLocal<>();

    private SkosNotesMode() {
    }

    public static void setPlain(boolean plain) {
        PLAIN.set(plain);
    }

    public static void clear() {
        PLAIN.remove();
    }

    /** Vrai si l'appel en cours demande des notes en texte simple. */
    public static boolean isPlain() {
        return Boolean.TRUE.equals(PLAIN.get());
    }

    /** Notes en texte simple pour ce document : option du document, ou demande de l'appel API en cours. */
    public static boolean plainFor(SKOSXmlDocument document) {
        return isPlain() || (document != null && document.isPlainNotes());
    }
}
