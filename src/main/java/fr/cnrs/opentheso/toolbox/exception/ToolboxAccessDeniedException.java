package fr.cnrs.opentheso.toolbox.exception;

import fr.cnrs.opentheso.shared.ui.I18n;
public class ToolboxAccessDeniedException extends RuntimeException {

    public ToolboxAccessDeniedException() {
        super(I18n.tr("java.svc.accesRefuseBoiteOutils"));
    }
}
