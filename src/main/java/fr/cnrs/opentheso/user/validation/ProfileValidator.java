package fr.cnrs.opentheso.user.validation;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.user.exception.InvalidProfileDataException;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.validator.routines.EmailValidator;

public final class ProfileValidator {

    private static final EmailValidator EMAIL_VALIDATOR = EmailValidator.getInstance();

    private ProfileValidator() {
    }

    public static String requireUsername(String username) {
        String value = StringUtils.trimToNull(username);
        if (value == null) {
            throw new InvalidProfileDataException(I18n.tr("java.svc.pseudoEstObligatoire"));
        }
        return value;
    }

    public static String requireEmail(String email) {
        String value = StringUtils.trimToNull(email);
        if (value == null) {
            throw new InvalidProfileDataException(I18n.tr("java.svc.emailEstObligatoire"));
        }
        if (!EMAIL_VALIDATOR.isValid(value)) {
            throw new InvalidProfileDataException(I18n.tr("java.svc.adresseEmailNEstPasValide"));
        }
        return value;
    }
}
