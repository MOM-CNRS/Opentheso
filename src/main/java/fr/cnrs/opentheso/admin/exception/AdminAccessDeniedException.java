package fr.cnrs.opentheso.admin.exception;

import fr.cnrs.opentheso.shared.ui.I18n;
public class AdminAccessDeniedException extends RuntimeException {

    public AdminAccessDeniedException() {
        super(I18n.tr("java.svc.accesReserveAuxSuperAdministrateurs"));
    }
}
