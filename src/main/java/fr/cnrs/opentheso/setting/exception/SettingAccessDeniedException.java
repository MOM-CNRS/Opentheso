package fr.cnrs.opentheso.setting.exception;

import fr.cnrs.opentheso.shared.ui.I18n;
public class SettingAccessDeniedException extends RuntimeException {

    public SettingAccessDeniedException() {
        super(I18n.tr("java.svc.accesRefuseAuxParametresThesaurus"));
    }
}
