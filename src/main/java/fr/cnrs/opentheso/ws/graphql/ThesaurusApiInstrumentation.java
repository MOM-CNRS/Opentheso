package fr.cnrs.opentheso.ws.graphql;

import fr.cnrs.opentheso.setting.service.ThesaurusApiSwitch;
import fr.cnrs.opentheso.ws.api.RestThesaurusAccess;
import fr.cnrs.opentheso.ws.api.RestThesaurusVisibility;
import graphql.GraphqlErrorBuilder;
import graphql.execution.DataFetcherResult;
import graphql.execution.instrumentation.InstrumentationState;
import graphql.execution.instrumentation.SimplePerformantInstrumentation;
import graphql.execution.instrumentation.parameters.InstrumentationFieldFetchParameters;
import graphql.schema.DataFetcher;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * Refuse une opération GraphQL sur un thésaurus dont la préférence « Service Web » est désactivée,
 * ou que la clé API ne permet pas de voir (même règle que l'API REST : thésaurus privé hors projet).
 * Le contrôle porte sur l'argument qui désigne le thésaurus : une nouvelle opération est couverte d'office.
 */
@Component
@RequiredArgsConstructor
public class ThesaurusApiInstrumentation extends SimplePerformantInstrumentation {

    static final String MESSAGE = "L'API est désactivée pour ce thésaurus.";
    private static final List<String> THESAURUS_ARGUMENTS = List.of("idTheso", "idThesaurus", "thesaurusId");

    private final ThesaurusApiSwitch thesaurusApiSwitch;
    private final RestThesaurusVisibility visibility;

    @Override
    public DataFetcher<?> instrumentDataFetcher(
            DataFetcher<?> dataFetcher, InstrumentationFieldFetchParameters parameters, InstrumentationState state) {
        boolean namesThesaurus = THESAURUS_ARGUMENTS.stream()
                .anyMatch(name -> parameters.getEnvironment().getFieldDefinition().getArgument(name) != null);
        if (!namesThesaurus) {
            return dataFetcher;
        }
        return environment -> {
            List<String> ids = THESAURUS_ARGUMENTS.stream()
                    .map(name -> (Object) environment.getArgument(name))
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .toList();
            if (thesaurusApiSwitch.anyDisabled(ids)) {
                return refused(environment, MESSAGE, ErrorType.FORBIDDEN);
            }
            Object apiKey = environment.getGraphQlContext().get("X-API-KEY");
            Integer userId = visibility.userIdFromApiKey(apiKey == null ? null : apiKey.toString());
            for (String id : ids) {
                RestThesaurusAccess access = visibility.explain(userId, id);
                if (access != RestThesaurusAccess.ALLOWED) {
                    return refused(environment, access.message(),
                            access == RestThesaurusAccess.NOT_FOUND ? ErrorType.NOT_FOUND : ErrorType.FORBIDDEN);
                }
            }
            return dataFetcher.get(environment);
        };
    }

    private static DataFetcherResult<Object> refused(
            graphql.schema.DataFetchingEnvironment environment, String message, ErrorType type) {
        return DataFetcherResult.newResult()
                .error(GraphqlErrorBuilder.newError(environment).message(message).errorType(type).build())
                .build();
    }
}
