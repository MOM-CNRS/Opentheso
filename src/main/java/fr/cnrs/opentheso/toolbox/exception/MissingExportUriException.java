package fr.cnrs.opentheso.toolbox.exception;

/**
 * Export impossible : l'URL du site ou l'URI d'exportation n'est pas renseignée
 * dans les préférences du thésaurus (bloc « Général »).
 */
public class MissingExportUriException extends IllegalStateException {

    public MissingExportUriException(String message) {
        super(message);
    }
}
