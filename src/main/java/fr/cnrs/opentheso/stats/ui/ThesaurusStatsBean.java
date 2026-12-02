package fr.cnrs.opentheso.stats.ui;

import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.stats.policy.ThesaurusStatsAccessPolicy;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Named;
import lombok.RequiredArgsConstructor;

import java.io.Serializable;

/** Affichage des blocs Qualité / Audience sur la page Statistiques du thésaurus courant. */
@RequestScoped
@Named("thesaurusStatsBean")
@RequiredArgsConstructor
public class ThesaurusStatsBean implements Serializable {

    private final transient UserSession userSession;
    private final transient ThesaurusContext thesaurusContext;
    private final transient ThesaurusStatsAccessPolicy accessPolicy;

    private Boolean qualityVisible;
    private Boolean usageVisible;

    public String getThesaurusId() {
        String id = thesaurusContext.resolveThesaurusId();
        return id == null ? "" : id;
    }

    public boolean isQualityVisible() {
        if (qualityVisible == null) {
            qualityVisible = loggedIn() && accessPolicy.canViewQuality(userSession.getCurrentUserId(), getThesaurusId());
        }
        return qualityVisible;
    }

    public boolean isUsageVisible() {
        if (usageVisible == null) {
            usageVisible = loggedIn() && accessPolicy.canViewUsage(userSession.getCurrentUserId(), getThesaurusId());
        }
        return usageVisible;
    }

    public boolean isDetailVisible() {
        return isQualityVisible() || isUsageVisible();
    }

    private boolean loggedIn() {
        return userSession != null && userSession.isLoggedIn();
    }
}
