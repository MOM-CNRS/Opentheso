package fr.cnrs.opentheso.user.validation;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.user.exception.InvalidPasswordException;
import org.apache.commons.lang3.StringUtils;

public final class PasswordPolicy {

    private static final String STRENGTH_REGEX = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z\\d]).{8,}$";

    private PasswordPolicy() {
    }

    public static void validate(String password, String confirmation) {
        if (StringUtils.isBlank(password) || StringUtils.isBlank(confirmation)) {
            throw new InvalidPasswordException(I18n.tr("java.svc.motPasseEstObligatoire"));
        }
        if (!password.equals(confirmation)) {
            throw new InvalidPasswordException(I18n.tr("java.svc.motPasseNonIdentique"));
        }
        if (!password.matches(STRENGTH_REGEX)) {
            throw new InvalidPasswordException(
                    I18n.tr("java.svc.motPasseDoitContenirAuMoins")
            );
        }
    }
}
