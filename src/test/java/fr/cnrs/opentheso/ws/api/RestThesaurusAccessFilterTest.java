package fr.cnrs.opentheso.ws.api;

import fr.cnrs.opentheso.repositories.ConceptGroupRepository;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.repositories.ThesaurusRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** th5 est privé ; l'ARK 26678/priv et la collection 26678/gpriv lui appartiennent. Appels sans clé API. */
class RestThesaurusAccessFilterTest {

    private RestThesaurusAccessFilter filter;

    @BeforeEach
    void setUp() {
        var visibility = mock(RestThesaurusVisibility.class);
        when(visibility.explain(any(), anyString())).thenReturn(RestThesaurusAccess.ALLOWED);
        when(visibility.explain(any(), org.mockito.ArgumentMatchers.eq("th5"))).thenReturn(RestThesaurusAccess.PRIVATE);
        var concepts = mock(ConceptRepository.class);
        var groups = mock(ConceptGroupRepository.class);
        var thesauri = mock(ThesaurusRepository.class);
        when(thesauri.findIdThesaurusByArkId(any())).thenReturn(Optional.empty());
        when(concepts.findByIdHandle(any())).thenReturn(Optional.empty());
        when(concepts.findIdThesaurusListByArkId("26678/priv")).thenReturn("th5");
        when(groups.findThesaurusIdByArkId("26678/gpriv")).thenReturn("th5");
        filter = new RestThesaurusAccessFilter(visibility, new ThesaurusApiTargetResolver(concepts, groups, thesauri));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/all/theso?id=th5",
            "/api/jsonlist/theso?id=th5",
            "/api/th5.10",
            "/api/26678/priv.json",
            "/api/preflabel.fr/26678/priv.json",
            "/api/ark/allchilds?ark=26678/priv",
            "/api/searchwidgetbyark?q=26678/priv",
            "/api/search?theso=th60&q=ark:/26678/priv",
            "/openapi/v1/concept/ark:/26678/priv",
            "/openapi/v1/concept/ark/fullpath/search?q=26678/priv",
            "/openapi/v1/path/th5/10",
            "/openapi/v2/public/concepts/ark/26678/priv/export",
            "/openapi/v2/public/concepts/ark/fullpath?arkIds=26678/priv",
            "/openapi/v2/public/reconciliation/preview/th5/1",
            "/api/group/26678/gpriv.json",
            "/openapi/v1/group/ark:/26678/gpriv",
            "/openapi/v2/public/groups/ark/26678/gpriv"
    })
    void privateThesaurusIsRefusedWhateverTheAddress(String url) throws Exception {
        assertEquals(403, call(url).getStatus(), url);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/all/theso?id=th60",
            "/api/26678/autre.json",
            "/openapi/v1/graph/getData?idThesoConcept=th60,4",
            "/api/ark:/26678/priv",
            "/api/info/list?theso=all"
    })
    void publicThesaurusAndUnknownArkStayOpen(String url) throws Exception {
        assertEquals(200, call(url).getStatus(), url);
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
