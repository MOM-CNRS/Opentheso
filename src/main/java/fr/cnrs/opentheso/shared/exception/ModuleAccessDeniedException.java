package fr.cnrs.opentheso.shared.exception;

import fr.cnrs.opentheso.shared.ui.I18n;
public class ModuleAccessDeniedException extends RuntimeException {

    public ModuleAccessDeniedException(String module) {
        super(I18n.tr("java.svc.accesRefuseAuModule", module));
    }
}
