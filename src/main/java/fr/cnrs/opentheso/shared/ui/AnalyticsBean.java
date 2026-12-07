package fr.cnrs.opentheso.shared.ui;

import fr.cnrs.opentheso.shared.service.AnalyticsCodeService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Named;
import lombok.RequiredArgsConstructor;

import java.io.Serializable;

/** Code de suivi des visites, ajouté en bas des pages par {@code includes/analytics.xhtml}. */
@RequestScoped
@Named("analyticsBean")
@RequiredArgsConstructor
public class AnalyticsBean implements Serializable {

    private final transient AnalyticsCodeService analyticsCodeService;

    public String getCode() {
        return analyticsCodeService.current();
    }
}
