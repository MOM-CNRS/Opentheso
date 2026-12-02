package fr.cnrs.opentheso.ws.api;

import fr.cnrs.opentheso.entites.Concept;
import fr.cnrs.opentheso.repositories.ConceptGroupRepository;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.repositories.ThesaurusRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Thésaurus réellement lus par un appel de l'API publique, ARK et Handle compris.
 * Mêmes recherches que les services d'export : le thésaurus contrôlé est celui qui répondrait.
 */
@Component
@RequiredArgsConstructor
public class ThesaurusApiTargetResolver {

    private final ConceptRepository conceptRepository;
    private final ConceptGroupRepository conceptGroupRepository;
    private final ThesaurusRepository thesaurusRepository;

    public Set<String> thesaurusIds(HttpServletRequest request) {
        return resolve(ThesaurusApiTargets.of(PublicApiGateFilter.applicationPath(request), request::getParameterValues));
    }

    Set<String> resolve(ThesaurusApiTargets targets) {
        Set<String> ids = new LinkedHashSet<>(targets.thesaurusIds());
        for (String ark : targets.conceptArks()) {
            ids.add(conceptRepository.findIdThesaurusListByArkId(ark));
            ids.add(thesaurusRepository.findIdThesaurusByArkId(ark).orElse(null));
        }
        for (String ark : targets.groupArks()) {
            ids.add(conceptGroupRepository.findThesaurusIdByArkId(ark));
        }
        for (String handle : targets.handles()) {
            ids.add(conceptRepository.findByIdHandle(handle).map(Concept::getIdThesaurus).orElse(null));
        }
        ids.removeIf(StringUtils::isBlank);
        return ids;
    }
}
