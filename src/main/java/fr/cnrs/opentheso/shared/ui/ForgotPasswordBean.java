package fr.cnrs.opentheso.shared.ui;

import fr.cnrs.opentheso.user.service.AccountPasswordResetService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;

import java.io.Serializable;

@Getter
@Setter
@RequestScoped
@Named("forgotPasswordBean")
@RequiredArgsConstructor
public class ForgotPasswordBean implements Serializable {

    private final transient AccountPasswordResetService accountPasswordResetService;

    private String sendTo;
    private String message;
    private String error;

    public void sendMail() {
        error = null;
        message = null;
        if (StringUtils.isBlank(sendTo)) {
            error = I18n.tr("java.ui.veuillezSaisirAdresseMail");
            return;
        }
        boolean sent = accountPasswordResetService.requestPasswordReset(sendTo.trim(), false);
        if (!sent) {
            error = I18n.tr("java.ui.envoiMailEchoueReessayezPlusTard");
            return;
        }
        message = I18n.tr("java.ui.siCompteExistePourCetteAdresse");
    }
}
