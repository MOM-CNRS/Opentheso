package fr.cnrs.opentheso.proposition.exception;

import fr.cnrs.opentheso.shared.ui.I18n;
public class PropositionNotFoundException extends RuntimeException {

    public PropositionNotFoundException(int propositionId) {
        super(I18n.tr("java.svc.propositionIntrouvable", propositionId));
    }
}
