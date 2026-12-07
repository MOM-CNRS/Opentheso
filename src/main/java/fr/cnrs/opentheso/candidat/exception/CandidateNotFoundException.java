package fr.cnrs.opentheso.candidat.exception;

import fr.cnrs.opentheso.shared.ui.I18n;
public class CandidateNotFoundException extends RuntimeException {

    public CandidateNotFoundException(String conceptId) {
        super(I18n.tr("java.svc.candidatIntrouvable", conceptId));
    }
}
