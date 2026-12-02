package fr.cnrs.opentheso.ws.api;

import fr.cnrs.opentheso.entites.Concept;
import fr.cnrs.opentheso.repositories.ConceptGroupRepository;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.repositories.PreferencesRepository;
import fr.cnrs.opentheso.repositories.ThesaurusRepository;
import fr.cnrs.opentheso.setting.service.ThesaurusApiSwitch;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** th17 est désactivé ; l'ARK 26678/off, la collection 26678/goff et le Handle 20.500/off lui appartiennent. */
class ThesaurusApiSwitchFilterTest {

    private ThesaurusApiSwitchFilter filter;

    @BeforeEach
    void setUp() {
        var preferences = mock(PreferencesRepository.class);
        var concepts = mock(ConceptRepository.class);
        var groups = mock(ConceptGroupRepository.class);
        var thesauri = mock(ThesaurusRepository.class);
        when(preferences.findIdsWithApiDisabled()).thenReturn(List.of("th17"));
        when(thesauri.findIdThesaurusByArkId(any())).thenReturn(Optional.empty());
        when(concepts.findByIdHandle(any())).thenReturn(Optional.empty());
        when(concepts.findIdThesaurusListByArkId("26678/off")).thenReturn("th17");
        when(concepts.findIdThesaurusListByArkId("26678/on")).thenReturn("th60");
        when(groups.findThesaurusIdByArkId("26678/goff")).thenReturn("th17");
        var concept = Mockito.mock(Concept.class);
        when(concept.getIdThesaurus()).thenReturn("th17");
        when(concepts.findByIdHandle("20.500.1/off")).thenReturn(Optional.of(concept));
        filter = new ThesaurusApiSwitchFilter(new ThesaurusApiSwitch(preferences),
                new ThesaurusApiTargetResolver(concepts, groups, thesauri));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/openapi/v1/thesaurus/th17",
            "/openapi/v1/thesaurus/TH17/topconcept",
            "/openapi/v1/thesaurus/%74h17",
            "/openapi/v1/thesaurus/th17;x=1",
            "/openapi/v1/concept/th17/10",
            "/openapi/v1/concept/th17/search?q=a",
            "/openapi/v1/concept/search/th17/a",
            "/openapi/v1/group/th17",
            "/openapi/v1/path/th17/10",
            "/openapi/v1/graph/getData?idThesoConcept=th17,4",
            "/openapi/v2/public/graph/data?idThesoConcept=th17:4",
            "/openapi/v2/public/thesauri/th17/export",
            "/openapi/v2/public/reconciliation/th17/fr/manifest",
            "/openapi/v2/public/reconciliation/preview/th17/4",
            "/api/v2/th17/fr/reconcile",
            "/api/v2/preview/th17/4",
            "/api/v2/thesaurus/th17/concepts",
            "/api/th17.10.rdf",
            "/api/th17.10",
            "/api/th17.10.labels",
            "/api/all/theso?id=th17",
            "/api/jsonlist/theso?id=th17",
            "/api/search?theso=th17&q=a",
            "/api/search?theso=th60&q=ark:/26678/off",
            "/api/group?theso=th17&id=1",
            "/api/26678/off.rdf",
            "/api/preflabel.fr/26678/off.json",
            "/api/ark/allchilds?ark=26678/off",
            "/api/searchwidgetbyark?q=26678/on,26678/off",
            "/openapi/v1/concept/ark:/26678/off",
            "/openapi/v1/concept/ark:/26678/off/childs",
            "/openapi/v1/concept/ark/fullpath/search?q=26678/off",
            "/openapi/v2/public/concepts/ark/26678/off/export",
            "/openapi/v2/public/concepts/ark/fullpath?arkIds=26678/off",
            "/api/group/26678/goff",
            "/api/group/26678/goff.json",
            "/openapi/v1/group/ark:/26678/goff",
            "/openapi/v2/public/groups/ark/26678/goff",
            "/api/20.500.1/off.ttl",
            "/openapi/v1/concept/handle/a/b?handle=20.500.1&idHandle=off",
            "/openapi/v2/public/concepts/handle/20.500.1/off/export"
    })
    void refusesEveryAddressOfTheDisabledThesaurus(String url) throws Exception {
        var response = call(url);

        assertEquals(403, response.getStatus(), url);
        assertTrue(response.getHeader("Cache-Control").contains("no-store"), url);
        assertTrue(response.getContentAsString().contains("L'API est désactivée pour ce thésaurus"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/openapi/v1/thesaurus/th60",
            "/openapi/v1/thesaurus/th170",
            "/openapi/v1/thesaurus",
            "/openapi/v1/ping",
            "/api/th60.10.rdf",
            "/api/26678/on.rdf",
            "/api/info/list?theso=all",
            "/api/ark:/26678/off",
            "/openapi/v1/redirect/th17/10",
            "/openapi/v2/public/redirect/th17",
            "/api/theso/pactols",
            "/api/concept/th17.10",
            "/openapi/v2/thesauri/th17/settings/preferences",
            "/api/concepts/search?theso=th17",
            "/api/graph-neighborhood?idTheso=th17",
            "/api/v2/thesaurus-import/progress",
            "/thesaurus/consultation.xhtml?idt=th17"
    })
    void leavesOtherThesauriRedirectsAndInterfaceOpen(String url) throws Exception {
        assertEquals(200, call(url).getStatus(), url);
    }

    @Test
    void corsPreflightIsNotBlocked() throws Exception {
        var request = new MockHttpServletRequest("OPTIONS", "/openapi/v1/thesaurus/th17");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        assertEquals(200, response.getStatus());
    }

    private MockHttpServletResponse call(String url) throws Exception {
        String[] parts = url.split("\\?", 2);
        var request = new MockHttpServletRequest("GET", parts[0]);
        if (parts.length > 1) {
            for (String pair : parts[1].split("&")) {
                String[] keyValue = pair.split("=", 2);
                request.addParameter(keyValue[0], keyValue[1]);
            }
        }
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
