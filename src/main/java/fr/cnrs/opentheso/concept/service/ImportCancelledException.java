package fr.cnrs.opentheso.concept.service;

import fr.cnrs.opentheso.shared.ui.I18n;
/**
 * L'utilisateur a demandé l'arrêt d'un import encore en cours.
 * Les lots déjà écrits doivent être retirés par l'appelant.
 */
public class ImportCancelledException extends RuntimeException {

    public ImportCancelledException() {
        super(I18n.tr("java.svc.importAnnule"));
    }
}
