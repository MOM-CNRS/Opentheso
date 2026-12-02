package fr.cnrs.opentheso.ws.graphql;

import fr.cnrs.opentheso.repositories.PreferencesRepository;
import fr.cnrs.opentheso.setting.service.ThesaurusApiSwitch;
import fr.cnrs.opentheso.ws.api.RestThesaurusAccess;
import fr.cnrs.opentheso.ws.api.RestThesaurusVisibility;
import graphql.ExecutionInput;
import graphql.ExecutionResult;
import graphql.GraphQL;
import graphql.schema.idl.RuntimeWiring;
import graphql.schema.idl.SchemaGenerator;
import graphql.schema.idl.SchemaParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ThesaurusApiInstrumentationTest {

    private final AtomicInteger calls = new AtomicInteger();
    private GraphQL graphQl;
    private RestThesaurusVisibility visibility;

    @BeforeEach
    void setUp() {
        var preferences = mock(PreferencesRepository.class);
        when(preferences.findIdsWithApiDisabled()).thenReturn(List.of("th17"));
        var wiring = RuntimeWiring.newRuntimeWiring()
                .type("Query", type -> type
                        .dataFetcher("concept", environment -> "ok" + calls.incrementAndGet())
                        .dataFetcher("publicConcept", environment -> "ok" + calls.incrementAndGet())
                        .dataFetcher("ping", environment -> "pong"))
                .type("Mutation", type -> type
                        .dataFetcher("rename", environment -> "ok" + calls.incrementAndGet()))
                .build();
        var schema = new SchemaGenerator().makeExecutableSchema(new SchemaParser().parse("""
                type Query { concept(idTheso: String!): String  publicConcept(thesaurusId: String!): String  ping: String }
                type Mutation { rename(idThesaurus: String!): String! }
                """), wiring);
        visibility = mock(RestThesaurusVisibility.class);
        when(visibility.explain(any(), any())).thenReturn(RestThesaurusAccess.ALLOWED);
        graphQl = GraphQL.newGraphQL(schema)
                .instrumentation(new ThesaurusApiInstrumentation(new ThesaurusApiSwitch(preferences), visibility))
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{ concept(idTheso: \"th17\") }",
            "{ concept(idTheso: \" TH17 \") }",
            "{ a: publicConcept(thesaurusId: \"th17\") }",
            "query($id: String = \"th17\") { concept(idTheso: $id) }",
            "mutation { rename(idThesaurus: \"th17\") }"
    })
    void refusesTheDisabledThesaurus(String query) {
        ExecutionResult result = graphQl.execute(query);

        assertEquals(0, calls.get());
        assertEquals(ThesaurusApiInstrumentation.MESSAGE, result.getErrors().get(0).getMessage());
    }

    @Test
    void refusesTheDisabledThesaurusGivenAsVariable() {
        ExecutionResult result = graphQl.execute(ExecutionInput.newExecutionInput("query($id: String!) { concept(idTheso: $id) }")
                .variables(Map.of("id", "th17")).build());

        assertEquals(0, calls.get());
        assertEquals(1, result.getErrors().size());
    }

    @Test
    void privateThesaurusFollowsTheApiKey() {
        when(visibility.userIdFromApiKey(null)).thenReturn(null);
        when(visibility.userIdFromApiKey("cle")).thenReturn(11);
        when(visibility.explain(null, "th5")).thenReturn(RestThesaurusAccess.PRIVATE);
        when(visibility.explain(11, "th5")).thenReturn(RestThesaurusAccess.ALLOWED);

        ExecutionResult anonymous = graphQl.execute("{ concept(idTheso: \"th5\") }");
        assertEquals(RestThesaurusAccess.PRIVATE.message(), anonymous.getErrors().get(0).getMessage());
        assertEquals(0, calls.get());

        ExecutionResult member = graphQl.execute(ExecutionInput.newExecutionInput("{ concept(idTheso: \"th5\") }")
                .graphQLContext(Map.of("X-API-KEY", "cle")).build());
        assertTrue(member.getErrors().isEmpty());
        assertEquals("ok1", ((Map<String, Object>) member.getData()).get("concept"));
    }

    @Test
    void keepsOtherThesauriOpenInTheSameRequest() {
        ExecutionResult result = graphQl.execute(
                "{ on: concept(idTheso: \"th60\") off: concept(idTheso: \"th17\") ping }");

        Map<String, Object> data = result.getData();
        assertEquals("ok1", data.get("on"));
        assertEquals("pong", data.get("ping"));
        assertTrue(data.containsKey("off") && data.get("off") == null);
        assertEquals(1, result.getErrors().size());
    }
}
