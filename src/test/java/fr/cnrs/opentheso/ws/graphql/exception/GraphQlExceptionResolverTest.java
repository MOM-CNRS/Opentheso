package fr.cnrs.opentheso.ws.graphql.exception;

import fr.cnrs.opentheso.ws.openapi.exception.ApiKeyInvalidException;
import fr.cnrs.opentheso.ws.openapi.exception.UserCantWriteOnThesaurusException;
import fr.cnrs.opentheso.ws.openapi.helper.ApiKeyState;
import graphql.GraphQLError;
import graphql.Scalars;
import graphql.execution.ExecutionStepInfo;
import graphql.execution.MergedField;
import graphql.execution.ResultPath;
import graphql.language.Field;
import graphql.schema.DataFetchingEnvironment;
import graphql.schema.DataFetchingEnvironmentImpl;
import org.junit.jupiter.api.Test;
import org.springframework.graphql.execution.ErrorType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Vérifie que les exceptions réellement levées par les contrôleurs GraphQL
 * (celles du package {@code ws.openapi.exception}) sont traduites en erreurs GraphQL UNAUTHORIZED.
 */
class GraphQlExceptionResolverTest {

    private final GraphQlExceptionResolver resolver = new GraphQlExceptionResolver();

    private static DataFetchingEnvironment env() {
        return DataFetchingEnvironmentImpl.newDataFetchingEnvironment()
                .executionStepInfo(ExecutionStepInfo.newExecutionStepInfo()
                        .type(Scalars.GraphQLString)
                        .path(ResultPath.rootPath())
                        .build())
                .mergedField(MergedField.newMergedField(Field.newField("addConcept").build()).build())
                .build();
    }

    @Test
    void invalidApiKey_isMappedToUnauthorized() {
        GraphQLError error = resolver.resolveToSingleError(new ApiKeyInvalidException(ApiKeyState.INVALID), env());

        assertNotNull(error);
        assertEquals(ErrorType.UNAUTHORIZED, error.getErrorType());
        assertEquals("Clé API invalide ou expirée", error.getMessage());
    }

    @Test
    void userWithoutWriteAccess_isMappedToUnauthorizedWithDefaultMessage() {
        GraphQLError error = resolver.resolveToSingleError(new UserCantWriteOnThesaurusException(), env());

        assertNotNull(error);
        assertEquals(ErrorType.UNAUTHORIZED, error.getErrorType());
        assertEquals("Cet utilisateur ne peut pas modifier ce thésaurus.", error.getMessage());
    }

    @Test
    void otherExceptions_areLeftToDefaultHandling() {
        assertNull(resolver.resolveToSingleError(new IllegalStateException("boom"), env()));
    }
}
