package fr.cnrs.opentheso.user.exception;

import fr.cnrs.opentheso.shared.ui.I18n;
public class UserNotFoundException extends RuntimeException {

    public UserNotFoundException(int userId) {
        super(I18n.tr("java.svc.utilisateurIntrouvableId", userId));
    }
}
