package fr.cnrs.opentheso.project.exception;

import fr.cnrs.opentheso.shared.ui.I18n;
public class ProjectNotFoundException extends RuntimeException {

    public ProjectNotFoundException(int projectId) {
        super(I18n.tr("java.svc.projetIntrouvableId", projectId));
    }
}
