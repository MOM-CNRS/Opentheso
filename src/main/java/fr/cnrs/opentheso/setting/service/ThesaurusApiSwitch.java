package fr.cnrs.opentheso.setting.service;

import fr.cnrs.opentheso.repositories.PreferencesRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Préférence « Service Web (API REST) » d'un thésaurus. Sans préférence enregistrée, l'API reste ouverte.
 */
@Service
@RequiredArgsConstructor
public class ThesaurusApiSwitch {

    private final PreferencesRepository preferencesRepository;

    public boolean isDisabled(String thesaurusId) {
        return thesaurusId != null && anyDisabled(Set.of(thesaurusId));
    }

    public boolean anyDisabled(Collection<String> thesaurusIds) {
        if (thesaurusIds.isEmpty()) {
            return false;
        }
        Set<String> disabled = disabledIds();
        return thesaurusIds.stream().map(ThesaurusApiSwitch::normalize).anyMatch(disabled::contains);
    }

    public Set<String> disabledIds() {
        return preferencesRepository.findIdsWithApiDisabled().stream()
                .map(ThesaurusApiSwitch::normalize)
                .collect(Collectors.toSet());
    }

    public static String normalize(String thesaurusId) {
        return StringUtils.trimToEmpty(thesaurusId).toLowerCase(Locale.ROOT);
    }
}
