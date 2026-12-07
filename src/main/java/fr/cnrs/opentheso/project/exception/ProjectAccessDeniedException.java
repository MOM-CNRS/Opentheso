package fr.cnrs.opentheso.project.exception;

import fr.cnrs.opentheso.shared.ui.I18n;
public class ProjectAccessDeniedException extends RuntimeException {

    public ProjectAccessDeniedException() {
        super(I18n.tr("java.svc.accesRefuseCeProjet"));
    }
}
