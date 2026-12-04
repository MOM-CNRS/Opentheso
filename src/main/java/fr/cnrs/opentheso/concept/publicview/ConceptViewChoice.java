package fr.cnrs.opentheso.concept.publicview;

import jakarta.enterprise.context.SessionScoped;
import jakarta.inject.Named;

import java.io.Serializable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Vue de fiche choisie pendant la visite, par thésaurus (« public » ou « pro »). */
@SessionScoped
@Named("conceptViewChoice")
public class ConceptViewChoice implements Serializable {

    private final Map<String, String> choices = new HashMap<>();
    /** Thésaurus ouverts depuis l'accueil grand public : la fiche publique s'impose, bascule permise ou non. */
    private final Set<String> fromPublicHome = new HashSet<>();

    public synchronized String get(String thesaurusId) {
        return thesaurusId == null ? null : choices.get(thesaurusId);
    }

    public synchronized void set(String thesaurusId, String mode) {
        if (thesaurusId == null || thesaurusId.isBlank()) {
            return;
        }
        String normalized = ConceptViewModeResolver.normalize(mode);
        if (normalized == null) {
            choices.remove(thesaurusId);
        } else {
            choices.put(thesaurusId, normalized);
        }
    }

    public synchronized void markFromPublicHome(String key) {
        if (key != null) {
            fromPublicHome.add(key);
        }
    }

    public synchronized boolean isFromPublicHome(String key) {
        return key != null && fromPublicHome.contains(key);
    }

    /** Un choix explicite de vue (bouton ou adresse) remplace celui imposé par l'accueil public. */
    public synchronized void clearFromPublicHome(String key) {
        if (key != null) {
            fromPublicHome.remove(key);
        }
    }
}
